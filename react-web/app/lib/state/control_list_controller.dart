import 'dart:async';

import '../model/control_item.dart';
import '../model/knob.dart';
import '../model/server_revisions.dart';
import '../service/client_interfaces.dart';
import 'edits.dart';
import 'live_controller.dart';
import 'pending_edits.dart';

/// Features or tweaks of one server. Switches write at once; settings are
/// staged with [stageKnob] and sent by [saveEdits], never per keystroke.
class ControlListController extends LiveController implements EditSource {
  final IControlClient _client;
  final bool isTweaks;
  final TuningEdits? _pending;

  List<ControlItem> _server = const <ControlItem>[];
  List<ControlItem>? _view;
  final StagedValues _staged = StagedValues();
  final Map<String, int> _writesInFlight = <String, int>{};

  /// Where the switches stand that the server has not answered for yet.
  final Map<String, bool> _pressed = <String, bool>{};
  final Map<String, Future<Object?>> _switching = <String, Future<Object?>>{};

  ControlListController(
    IControlClient client, {
    required this.isTweaks,
    this._pending,
    super.serverId,
    super.revisions,
    super.refetchDelay,
  }) : _client = client,
       super(kind: isTweaks ? RevisionKind.tweaks : RevisionKind.features);

  /// Items as the user sees them: server values with switches on their way
  /// and staged edits on top.
  List<ControlItem> get items =>
      _view ??= List<ControlItem>.unmodifiable(_server.map(_asSeen));

  @override
  int get editCount => _staged.count;

  /// The edit of one setting, with what the server had and why it could not
  /// be saved.
  StagedEdit? editOf(String id, String key) => _staged.edit(id, key);

  int editsOf(String id) => _staged.of(id).length;

  /// Whether the server has changed a setting of [id] under its edit.
  bool movedIn(String id) =>
      _staged.of(id).values.any((StagedEdit edit) => edit.moved);

  /// What the server has, under the edits.
  Object? serverValue(String id, String key) =>
      _knobValue(_serverItem(id), key);

  ControlItem _asSeen(ControlItem item) {
    final bool? pressed = _pressed[item.id];
    ControlItem result = pressed == null
        ? item
        : item.copyWith(enabled: pressed);
    for (final MapEntry<String, StagedEdit> edit
        in _staged.of(item.id).entries) {
      result = result.withKnobValue(edit.key, edit.value.value);
    }
    return result;
  }

  void _setServer(List<ControlItem> next) {
    _server = List<ControlItem>.unmodifiable(next);
    _view = null;
  }

  void _editsChanged() {
    _view = null;
    _pending?.changed(kind, this);
    notify();
  }

  @override
  Future<void> fetch() async {
    final List<ControlItem> fresh = isTweaks
        ? await _client.tweaks()
        : await _client.features();
    if (disposed) return;
    final Map<String, ControlItem> local = <String, ControlItem>{
      for (final ControlItem item in _server) item.id: item,
    };
    _setServer(<ControlItem>[
      for (final ControlItem item in fresh)
        (_writesInFlight[item.id] ?? 0) > 0 && local.containsKey(item.id)
            ? local[item.id]!
            : item,
    ]);
    if (_staged.isEmpty) return;
    _staged.compare(serverValue);
    _pending?.changed(kind, this);
  }

  ControlItem? _serverItem(String id) {
    for (final ControlItem item in _server) {
      if (item.id == id) return item;
    }
    return null;
  }

  static Object? _knobValue(ControlItem? item, String key) {
    if (item == null) return null;
    for (final Knob knob in item.knobs) {
      if (knob.key == key) return knob.value;
    }
    return null;
  }

  void _replace(String id, ControlItem Function(ControlItem) change) {
    _setServer(<ControlItem>[
      for (final ControlItem item in _server)
        item.id == id ? change(item) : item,
    ]);
  }

  Future<T> _write<T>(String id, Future<T> Function() send) async {
    ensureOpen();
    _writesInFlight.update(id, (int n) => n + 1, ifAbsent: () => 1);
    try {
      return await send();
    } finally {
      final int left = (_writesInFlight[id] ?? 1) - 1;
      if (left <= 0) {
        _writesInFlight.remove(id);
      } else {
        _writesInFlight[id] = left;
      }
    }
  }

  /// Writes at once and shows it before the answer. What the server has comes
  /// back when it refuses. The future ends with the error, if any, once the
  /// switch rests.
  Future<Object?> toggle(String id, bool enabled) async {
    if (_serverItem(id) == null || disposed) return null;
    _pressed[id] = enabled;
    _view = null;
    notify();
    return _switching[id] ??= _switch(id);
  }

  /// One write after the other, so that the last press is the one that stays.
  Future<Object?> _switch(String id) async {
    Object? error;
    bool? sent;
    while (!disposed && _pressed[id] != sent) {
      final bool next = _pressed[id]!;
      sent = next;
      try {
        final ControlItem result = await _write(
          id,
          () => isTweaks
              ? _client.setTweakEnabled(id, next)
              : _client.setFeatureEnabled(id, next),
        );
        _replace(id, (ControlItem _) => result);
        error = null;
      } on Object catch (e) {
        error = e;
      }
    }
    _pressed.remove(id);
    _switching.remove(id)?.ignore();
    _view = null;
    notify();
    return error;
  }

  /// Records a typed value without sending it. The server's own value is no
  /// edit.
  void stageKnob(String id, String key, Object? value) {
    if (_serverItem(id) == null || disposed) return;
    _staged.stage(id, key, value, serverValue(id, key));
    _editsChanged();
  }

  /// Takes the edit of one setting back, so that the server's value shows.
  void unstageKnob(String id, String key) {
    _staged.unstage(id, key);
    _editsChanged();
  }

  @override
  Future<SaveResult> saveEdits() async {
    SaveResult result = SaveResult.nothing;
    for (final String id in _staged.ids) {
      result += await _save(id);
    }
    return result;
  }

  Future<SaveResult> _save(String id) async {
    final Map<String, Object?> sent = _staged.valuesOf(id);
    if (sent.isEmpty || disposed) return SaveResult.nothing;
    try {
      final ControlItem result = await _write(
        id,
        () => isTweaks
            ? _client.setTweakConfig(id, sent)
            : _client.setFeatureConfig(id, sent),
      );
      if (disposed) return SaveResult(saved: sent.length, failed: 0);
      _replace(id, (ControlItem _) => result);
      _staged.saved(id, sent);
      return SaveResult(saved: sent.length, failed: 0);
    } on Object catch (error) {
      _staged.failed(id, sent.keys, error);
      return SaveResult(saved: 0, failed: sent.length, error: error);
    } finally {
      _editsChanged();
    }
  }

  @override
  StagedEdits takeEdits() {
    final StagedEdits taken = _staged.take();
    _editsChanged();
    return taken;
  }

  @override
  void putEdits(StagedEdits taken) {
    if (disposed) return;
    _staged.putBack(taken);
    if (hasValue) _staged.compare(serverValue);
    _editsChanged();
  }
}
