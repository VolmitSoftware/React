import 'dart:async';

import '../model/server_revisions.dart';
import '../model/world_settings.dart';
import '../service/client_interfaces.dart';
import 'edits.dart';
import 'live_controller.dart';
import 'pending_edits.dart';

/// The limits of each world of one server. Typed values are staged with
/// [stage] and sent by [saveEdits], never per keystroke.
class WorldOverridesController extends LiveController implements EditSource {
  final IControlClient _client;
  final TuningEdits? _pending;

  List<WorldSettings> _server = const <WorldSettings>[];
  List<WorldSettings>? _view;
  final StagedValues _staged = StagedValues();
  final Set<String> _writesInFlight = <String>{};

  WorldOverridesController(
    IControlClient client, {
    this._pending,
    super.serverId,
    super.revisions,
    super.refetchDelay,
  }) : _client = client,
       super(kind: RevisionKind.worlds);

  /// Worlds as the user sees them: server values with staged edits on top.
  List<WorldSettings> get worlds => _view ??= List<WorldSettings>.unmodifiable(
    _server.map(
      (WorldSettings world) => world.copyWith(
        budgetMs: _typed(world.name, WorldLimit.budget),
        panicMs: _typed(world.name, WorldLimit.panic),
        releaseMs: _typed(world.name, WorldLimit.release),
      ),
    ),
  );

  double? _typed(String world, WorldLimit limit) =>
      _staged.edit(world, limit.name)?.value as double?;

  /// A world whose limits contradict each other with an edit. The server would
  /// refuse them.
  String? get contradicted => worlds
      .where(
        (WorldSettings world) =>
            world.fault != null && _staged.of(world.name).isNotEmpty,
      )
      .firstOrNull
      ?.name;

  @override
  int get editCount => _staged.count;

  StagedEdit? editOf(String world, WorldLimit limit) =>
      _staged.edit(world, limit.name);

  /// What the server has, under the edits.
  double? serverValue(String world, WorldLimit limit) {
    final WorldSettings? found = _serverWorld(world);
    return found == null ? null : limit.of(found);
  }

  WorldSettings? _serverWorld(String name) {
    for (final WorldSettings world in _server) {
      if (world.name == name) return world;
    }
    return null;
  }

  void _setServer(List<WorldSettings> next) {
    _server = List<WorldSettings>.unmodifiable(next);
    _view = null;
  }

  void _editsChanged() {
    _view = null;
    _pending?.changed(kind, this);
    notify();
  }

  Object? _now(String world, String limit) =>
      serverValue(world, WorldLimit.values.byName(limit));

  @override
  Future<void> fetch() async {
    final List<WorldSettings> fresh = await _client.worlds();
    if (disposed) return;
    _setServer(<WorldSettings>[
      for (final WorldSettings world in fresh)
        _writesInFlight.contains(world.name)
            ? (_serverWorld(world.name) ?? world)
            : world,
    ]);
    if (_staged.isEmpty) return;
    _staged.compare(_now);
    _pending?.changed(kind, this);
  }

  void stage(String world, WorldLimit limit, double value) {
    if (_serverWorld(world) == null || disposed) return;
    _staged.stage(world, limit.name, value, serverValue(world, limit));
    _editsChanged();
  }

  /// Takes the edit of one limit back, so that the server's value shows.
  void unstage(String world, WorldLimit limit) {
    _staged.unstage(world, limit.name);
    _editsChanged();
  }

  @override
  Future<SaveResult> saveEdits() async {
    SaveResult result = SaveResult.nothing;
    for (final String world in _staged.ids) {
      result += await _save(world);
    }
    return result;
  }

  Future<SaveResult> _save(String world) async {
    final Map<String, Object?> sent = _staged.valuesOf(world);
    if (sent.isEmpty || disposed) return SaveResult.nothing;
    _writesInFlight.add(world);
    try {
      final WorldSettings result = await _client.setWorld(
        world,
        budgetMs: sent[WorldLimit.budget.name] as double?,
        panicMs: sent[WorldLimit.panic.name] as double?,
        releaseMs: sent[WorldLimit.release.name] as double?,
      );
      _setServer(<WorldSettings>[
        for (final WorldSettings each in _server)
          each.name == world ? result : each,
      ]);
      _staged.saved(world, sent);
      return SaveResult(saved: sent.length, failed: 0);
    } on Object catch (error) {
      _staged.failed(world, sent.keys, error);
      return SaveResult(saved: 0, failed: sent.length, error: error);
    } finally {
      _writesInFlight.remove(world);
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
    if (hasValue) _staged.compare(_now);
    _editsChanged();
  }
}
