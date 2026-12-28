import 'dart:async';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/ages.dart';
import '../../model/heatmap.dart';
import '../../model/heatmap_text.dart';
import '../../model/metric_catalog.dart' show metricRow;
import '../../model/player_navigation.dart';
import '../../model/snapshot.dart';
import '../../model/world_settings.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../state/grants.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart';
import '../../state/server_session.dart';
import '../../ui/gate.dart' show grantSources;
import '../snapshots/snapshot_saver.dart';
import 'grid_feed.dart';
import 'map_plane.dart';
import 'map_viewport.dart';

/// What a heatmap is called in the language of the page.
String mapName(String id, String label) => switch (metricRow(id).label) {
  final ReactorText known => reactorText(known),
  null => label,
};

/// The heatmaps of one server. Place, zoom, world and heatmap stay for as
/// long as the page is open.
final class MapModel extends PlaceModel {
  MapModel(this.console, this.server) : saver = SnapshotSaver(console, server) {
    final IHeatmapClient? client = server.clientAs<IHeatmapClient>();
    if (client != null && server.supports<IControlClient>()) {
      maps = Polled<List<HeatmapSummary>>(
        client.heatmaps,
        every: _listsEvery,
        sight: console.host,
      )..addListener(_look);
      feed = GridFeed(client, console.host)..addListener(_take);
    }
    if (server.clientAs<IPlayerClient>() case final IPlayerClient client) {
      players = Polled<List<OnlinePlayerInfo>>(
        client.players,
        every: _playersEvery,
        sight: console.host,
      );
    }
    plane.addListener(_moved);
  }

  static const Duration _listsEvery = Duration(minutes: 5);
  static const Duration _playersEvery = Duration(seconds: 30);

  /// The address changes once the map rests.
  static const Duration _rest = Duration(milliseconds: 250);
  static const double _firstRadius = 8;
  static const String _firstMap = 'entity-pressure-heatmap';

  final ReactConsole console;
  final ServerSession server;
  final MapPlane plane = MapPlane();
  final SnapshotSaver saver;

  /// Both null when the way to this server carries no heatmaps.
  Polled<List<HeatmapSummary>>? maps;
  GridFeed? feed;

  /// Null when this server cannot move players.
  Polled<List<OnlinePlayerInfo>>? players;

  String? _world;
  String? _map;
  String? _player;
  bool _teleports = false;

  /// The view before the server has said where its spawn is.
  MapViewport? _waiting;
  MapViewport? _shown;
  MapPlace? _told;
  Timer? _telling;
  bool _open = false;

  bool get offered => feed != null;

  List<WorldSettings> get worlds => offered
      ? <WorldSettings>[
          for (final WorldSettings world in server.worlds.worlds)
            if (world.key.trim().isNotEmpty) world,
        ]
      : const <WorldSettings>[];

  /// The chosen world, or the first one.
  WorldSettings? get world {
    final List<WorldSettings> worlds = this.worlds;
    for (final WorldSettings world in worlds) {
      if (world.key == _world || world.name == _world) return world;
    }
    return worlds.firstOrNull;
  }

  /// The chosen heatmap, or the one of the entities, which has something to
  /// show on every server. The server lists them by name.
  HeatmapSummary? get map {
    final List<HeatmapSummary> all = maps?.value ?? const <HeatmapSummary>[];
    for (final String? wanted in <String?>[_map, _firstMap]) {
      for (final HeatmapSummary map in all) {
        if (map.id == wanted) return map;
      }
    }
    return all.firstOrNull;
  }

  /// The unit of the scores, such as "ms".
  String? get unit => switch (map) {
    final HeatmapSummary map =>
      console.live.server(server.serverId)?.snapshot?.byId[map.id]?.suffix,
    null => null,
  };

  OnlinePlayerInfo? get player {
    final List<OnlinePlayerInfo> all =
        players?.value ?? const <OnlinePlayerInfo>[];
    for (final OnlinePlayerInfo player in all) {
      if (player.id == _player) return player;
    }
    return all.firstOrNull;
  }

  /// A teleport is on its way.
  bool get teleports => _teleports;

  @override
  List<Watchable> get watches => <Watchable>[
    plane,
    saver,
    ?maps,
    ?feed,
    if (offered) server.worlds,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    offered ? server.worlds.worlds : null,
    maps?.value,
    world?.key,
    map?.id,
    feed?.readAt,
    feed != null && feed!.stale ? feed!.error : null,
    saver.busy,
    saveGrant,
    plane.view != null,
  );

  @override
  Object? get dockState => docks ? dockTitle : null;

  /// Whether there is a map for the dock to speak of, or one may still come.
  bool get docks =>
      feed != null &&
      (feed!.grid != null ||
          server.worlds.error == null &&
              maps!.error == null &&
              feed!.error == null);

  String get dockTitle => switch (plane.picked) {
    final HeatmapTarget cell => heatmapChunkText(
      cell.originChunkX,
      cell.originChunkZ,
      cell.sizeChunks,
    ),
    null => reactorText(CodeText.mapCell),
  };

  /// Why the grid cannot be saved, null when it can.
  String? get saveGrant => switch (grantFor(server, Need.operate)) {
    Allowed() => null,
    Refused(:final String reason) => reason,
  };

  @override
  void open(MapPlace place) {
    if (!_open) _start();
    if (place == _told) return;
    _told = place;
    _world = place.world ?? _world;
    _map = place.map ?? _map;
    if ((place.x, place.z) case (final int x, final int z)) {
      show((x: (x / 16).floor(), z: (z / 16).floor()), radius: place.radius);
    } else if ((place.radius, plane.view) case (
      final int radius,
      final MapViewport view,
    )) {
      plane.show(view.movedTo(radius: radius.toDouble()));
    }
    _look();
    _tell();
  }

  void _start() {
    _open = true;
    if (!offered) return;
    server.worlds.addListener(_look);
    for (final Watchable each in grantSources(console, server)) {
      each.addListener(_askPlayers);
    }
    maps!.start();
    feed!.start();
    _askPlayers();
  }

  @override
  void close() {
    _open = false;
    _telling?.cancel();
    if (!offered) return;
    server.worlds.removeListener(_look);
    for (final Watchable each in grantSources(console, server)) {
      each.removeListener(_askPlayers);
    }
    maps!.stop();
    feed!.stop();
    players?.stop();
  }

  /// Only an admin moves players, so nobody else asks for them.
  void _askPlayers() {
    if (grantFor(server, Need.teleport) is Allowed) {
      players?.start();
    } else {
      players?.stop();
    }
  }

  /// Goes to [chunk] and picks its cell.
  void show(MapSpot chunk, {int? radius}) {
    _waiting = null;
    plane
      ..show(
        MapViewport.around(
          world?.key ?? _world ?? '',
          chunk,
          radius?.toDouble() ?? plane.view?.radius ?? _firstRadius,
        ),
      )
      ..pick(chunk);
  }

  void chooseWorld(String key) {
    _world = key;
    _look();
  }

  void chooseMap(String id) {
    _map = id;
    _look();
    _tell();
    notifyListeners();
  }

  void choosePlayer(String id) {
    _player = id;
    notifyListeners();
  }

  /// Puts what is chosen on the plane.
  void _look() {
    final WorldSettings? world = this.world;
    if (world == null) return;
    final MapViewport? view = plane.view;
    if (view == null) {
      _waiting = MapViewport.around(world.key, (x: 0, z: 0), _firstRadius);
      plane.show(_waiting!);
    } else if (view.world != world.key) {
      plane.show(view.movedTo(world: world.key));
    }
    _ask();
  }

  void _ask() {
    final HeatmapSummary? map = this.map;
    // The size decides how much to ask for.
    if (map == null || world == null || !plane.measured) return;
    if (plane.query(map.id) case final MapQuery query) feed?.want(query);
  }

  void _moved() {
    if (plane.view != _shown) {
      _shown = plane.view;
      _tell();
    }
    _ask();
  }

  void _take() {
    final HeatmapGrid? grid = feed?.grid;
    final MapViewport? waiting = _waiting;
    plane.take(grid);
    if (grid == null || waiting == null) return;
    _waiting = null;
    if (plane.view == waiting) plane.goToSpawn();
    _tell();
  }

  void _tell() {
    _telling?.cancel();
    if (_open && _waiting == null) _telling = Timer(_rest, _write);
  }

  /// The first block of the middle, or the one that the address had while the
  /// map stands on its chunk.
  static int _block(double chunks, int? told) =>
      told != null && (told / 16).floor() == chunks.floor()
      ? told
      : (chunks * 16).floor();

  void _write() {
    final MapViewport? view = plane.view;
    final HeatmapSummary? map = this.map;
    if (!_open || view == null || map == null || world == null) return;
    final MapPlace place = MapPlace(
      server.serverId,
      world: view.world,
      map: map.id,
      x: _block(view.x, _told?.x),
      z: _block(view.z, _told?.z),
      radius: view.radius.round(),
    );
    _told = place;
    console.route.change(place);
  }

  /// "world -120 200", the way a command takes it.
  void copyPosition() {
    if (plane.picked case final HeatmapTarget cell) {
      unawaited(console.copy(cell.clipboardText));
    }
  }

  Future<void> saveSnapshot() async {
    final MapQuery? asked = feed?.wanted;
    if (asked == null) return;
    await saver.save(
      SnapshotRequest.heatmap(
        HeatmapSnapshotQuery(
          id: asked.map,
          world: asked.world,
          centerChunkX: asked.x,
          centerChunkZ: asked.z,
          radius: asked.radius,
        ),
      ),
    );
  }

  Future<void> teleport() async {
    final HeatmapTarget? cell = plane.picked;
    final OnlinePlayerInfo? player = this.player;
    final IPlayerClient? client = server.clientAs<IPlayerClient>();
    if (cell == null || player == null || client == null || _teleports) return;
    final bool agreed = await console.messages.ask(
      Question(
        reactorText(CodeText.teleportTitle, <String, Object?>{
          'player': player.name,
          'place':
              '${world?.name ?? cell.world}, '
              '${cell.centerBlockX} ${cell.centerBlockZ}',
        }),
        action: reactorText(CodeText.heatmapTeleport),
      ),
    );
    if (!agreed || disposed || grantFor(server, Need.teleport) is! Allowed) {
      return;
    }
    _setTeleports(true);
    try {
      final PlayerTeleportResult result = await client.teleportPlayer(
        player.id,
        worldKey: cell.world,
        blockX: cell.centerBlockX,
        blockZ: cell.centerBlockZ,
      );
      console.messages.done(
        'teleport',
        reactorText(CodeText.teleportQueued, <String, Object?>{
          'player': result.playerName,
        }),
      );
      players?.now().ignore();
    } on Object catch (error) {
      console.messages.failed(
        'teleport',
        reactorText(CodeText.teleportFailed, <String, Object?>{
          'player': player.name,
        }),
        error: error,
      );
    } finally {
      if (!disposed) _setTeleports(false);
    }
  }

  void _setTeleports(bool value) {
    _teleports = value;
    notifyListeners();
  }

  /// "14:05:12", when the server took what shows.
  String? get takenAt => switch (feed?.readAt) {
    final DateTime at => clockText(at, seconds: true),
    null => null,
  };

  @override
  void dispose() {
    if (disposed) return;
    if (_open) close();
    feed?.dispose();
    maps?.dispose();
    players?.dispose();
    saver.dispose();
    plane.dispose();
    super.dispose();
  }
}
