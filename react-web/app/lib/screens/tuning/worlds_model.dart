import '../../frame/place_view.dart';
import '../../model/control_item.dart';
import '../../model/world_settings.dart';
import '../../state/edits.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/world_overrides_controller.dart';

/// The limits of the worlds, and what stands in their fields.
final class WorldsModel extends Notifier {
  WorldsModel(this.server);

  static const String limitsFeature = 'per-world-tick-budget';
  static const String slowestSampler = 'top-world-mspt';

  final ServerSession server;

  final Map<(String, WorldLimit), String> _wrong =
      <(String, WorldLimit), String>{};
  int _version = 0;

  /// Another number after each change of what shows.
  int get version => _version;

  WorldOverridesController get worlds => server.worlds;

  /// The feature that these limits belong to. Null while nobody knows, and on
  /// a server that does not list it.
  ControlItem? get feature => server.features.items
      .where((ControlItem item) => item.id == limitsFeature)
      .firstOrNull;

  bool get watched => feature?.enabled ?? true;

  StaleMark? get stale =>
      switch ((worlds.hasValue, worlds.error, worlds.readAt)) {
        (true, final Object error, final DateTime at) => StaleMark(
          readAt: at,
          error: error,
          retry: () => worlds.now().ignore(),
        ),
        _ => null,
      };

  StagedEdit? editOf(WorldSettings world, WorldLimit limit) =>
      worlds.editOf(world.name, limit);

  double serverValue(WorldSettings world, WorldLimit limit) =>
      worlds.serverValue(world.name, limit) ?? limit.of(world);

  /// Why the text in the field is no number.
  String? wrongOf(WorldSettings world, WorldLimit limit) =>
      _wrong[(world.name, limit)];

  void say(WorldSettings world, WorldLimit limit, String? problem) {
    problem == null
        ? _wrong.remove((world.name, limit))
        : _wrong[(world.name, limit)] = problem;
    if (disposed) return;
    _version++;
    notifyListeners();
  }

  void write(WorldSettings world, WorldLimit limit, double value) =>
      worlds.stage(world.name, limit, value);

  void undo(WorldSettings world, WorldLimit limit) =>
      worlds.unstage(world.name, limit);
}
