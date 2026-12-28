import 'dart:async';

import '../model/config_tree.dart';
import '../model/knob.dart';
import '../model/server_revisions.dart';
import '../service/client_interfaces.dart';
import 'edits.dart';
import 'live_controller.dart';
import 'pending_edits.dart';

/// The react.toml tree of one server: [edit] stages, [saveEdits] sends all
/// of it in one request. A server-side change under a staged path is flagged
/// by its edit, never overwritten.
class ConfigController extends LiveController implements EditSource {
  final IConfigClient _client;
  final TuningEdits? _pending;

  /// The file is one thing, so all its paths stand under one id.
  static const String _file = 'react.toml';

  ConfigTree _tree = const ConfigTree();
  final StagedValues _staged = StagedValues();

  ConfigController(
    IConfigClient client, {
    this._pending,
    super.serverId,
    super.revisions,
    super.refetchDelay,
  }) : _client = client,
       super(kind: RevisionKind.config);

  /// What the server has, without the edits.
  ConfigTree get tree => _tree;

  @override
  int get editCount => _staged.count;

  StagedEdit? editOf(String path) => _staged.edit(_file, path);

  /// The edit of [path], else what the server has.
  Object? valueOf(String path) {
    final StagedEdit? edit = editOf(path);
    return edit == null ? serverValue(path) : edit.value;
  }

  Object? serverValue(String path) {
    final Knob? node = _tree.node(path);
    return node?.value;
  }

  Object? _now(String _, String path) => serverValue(path);

  void _editsChanged() {
    _pending?.changed(kind, this);
    notify();
  }

  @override
  Future<void> fetch() async {
    final ConfigTree fresh = await _client.config();
    if (disposed) return;
    _take(fresh);
  }

  void _take(ConfigTree fresh) {
    _tree = fresh;
    if (_staged.isEmpty) return;
    _staged.compare(_now);
    _pending?.changed(kind, this);
  }

  /// Records a typed value without sending it. The server's own value is no
  /// edit.
  void edit(String path, Object? value) {
    if (disposed) return;
    _staged.stage(_file, path, value, serverValue(path));
    _editsChanged();
  }

  void unstage(String path) {
    _staged.unstage(_file, path);
    _editsChanged();
  }

  @override
  Future<SaveResult> saveEdits() async {
    final Map<String, Object?> sent = _staged.valuesOf(_file);
    if (sent.isEmpty) return SaveResult.nothing;
    final Object? error = await _send(() => _client.applyConfig(sent), () {
      _staged.saved(_file, sent);
    });
    if (error != null) _staged.failed(_file, sent.keys, error);
    _editsChanged();
    return error == null
        ? SaveResult(saved: sent.length, failed: 0)
        : SaveResult(saved: 0, failed: sent.length, error: error);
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
    if (hasValue) _staged.compare(_now);
    _editsChanged();
  }

  /// Applies a preset. Edits stay staged over the values it brings.
  Future<Object?> applyPreset(String name) =>
      _send(() => _client.applyPreset(name), () {});

  Future<Object?> _send(
    Future<ConfigTree> Function() send,
    void Function() taken,
  ) async {
    try {
      ensureOpen();
      final ConfigTree fresh = await send();
      if (disposed) return null;
      taken();
      _take(fresh);
      return null;
    } on Object catch (e) {
      return e;
    } finally {
      notify();
    }
  }
}
