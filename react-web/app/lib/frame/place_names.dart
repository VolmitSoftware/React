/// What the frame, the title of the page and the search call each place.
library;

import 'package:arcane_ui/arcane_ui.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../routes/place.dart';
import '../state/server_session.dart';

/// The seven places of a server, in the order of the side column.
enum ServerPlaceKind {
  now(SharedText.placeNow, ArcaneIcon.gauge),
  metrics(SharedText.metricsTitle, ArcaneIcon.chartLine),
  map(SharedText.pageMapTitle, ArcaneIcon.map),
  profiler(SharedText.pageProfilerTitle, ArcaneIcon.flame),
  console(SharedText.pageConsoleTitle, ArcaneIcon.terminal),
  plugins(SharedText.pagePluginsTitle, ArcaneIcon.puzzle),
  tuning(SharedText.pageTuningTitle, ArcaneIcon.slidersHorizontal);

  const ServerPlaceKind(this._text, this.icon);

  final SharedText _text;
  final IconData icon;

  /// The first four watch a server, the others work on it.
  bool get operates => index >= console.index;

  /// A proxy has no worlds, does not list its plugins and has no tuning.
  bool get onProxy => this != map && this != plugins && this != tuning;

  String name({bool modded = false}) =>
      reactorText(this == plugins && modded ? SharedText.pageModsTitle : _text);

  ServerPlace of(String serverId) => switch (this) {
    now => NowPlace(serverId),
    metrics => MetricsPlace(serverId),
    map => MapPlace(serverId),
    profiler => ProfilerPlace(serverId),
    console => ConsolePlace(serverId),
    plugins => PluginsPlace(serverId),
    tuning => TuningPlace(serverId),
  };

  static ServerPlaceKind at(ServerPlace place) => switch (place) {
    NowPlace() => now,
    MetricsPlace() => metrics,
    MapPlace() => map,
    ProfilerPlace() || SnapshotsPlace() || SnapshotPlace() => profiler,
    ConsolePlace() => console,
    PluginsPlace() || PacksPlace() => plugins,
    TuningPlace() => tuning,
  };
}

/// "Metrics" and "Mods", also for the parts of a place such as a snapshot.
String placeName(Place place, {ServerSession? server}) => switch (place) {
  final ServerPlace place => ServerPlaceKind.at(
    place,
  ).name(modded: server?.identity.modded ?? false),
  ServersPlace() => reactorText(SharedText.pageFleetServers),
  AlertsPlace() => reactorText(SharedText.commonAlerts),
  StartPlace() || PairPlace() => reactorText(SharedText.pairTitle),
  SettingsPlace() => reactorText(SharedText.settingsTitle),
  UnknownPlace() => reactorText(SharedText.stateNoPage),
};

/// "Metrics, Survival".
String placeOf(String place, ServerSession? server) => server == null
    ? place
    : reactorText(SharedText.placeOf, <String, Object?>{
        'place': place,
        'server': server.label,
      });
