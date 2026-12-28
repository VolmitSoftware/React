import 'dart:async';
import 'dart:typed_data';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/heatmap.dart';
import '../../model/profiler.dart';
import '../../model/snapshot.dart';
import '../../plot/palette.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../service/react_exceptions.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/snapshot_files.dart';
import '../../ui/gate.dart' show grantSources;
import '../map/map_model.dart' show mapName;
import '../map/map_plane.dart';
import '../map/map_viewport.dart';
import '../map/plane_view.dart' show cellTitle;
import '../profiler/profile_source.dart';
import '../profiler/profiler_model.dart';
import 'snapshot_desk.dart';
import 'snapshot_words.dart';

/// One snapshot, a profile or a heatmap.
final class SnapshotModel extends PlaceModel {
  SnapshotModel(this.console, this.server)
    : desk = SnapshotDesk(console, server);

  /// The dock of a map.
  static const String mapDock = 'map';

  final ReactConsole console;
  final ServerSession server;
  final SnapshotDesk desk;
  final MapPlane plane = MapPlane();

  String? _id;
  ProfileViewKind _view = ProfileViewKind.plugins;
  SnapshotMeta? _meta;
  SnapshotDetail? _detail;
  SavedProfile? _profile;
  Object? _error;
  bool _loading = false;
  bool _drawing = false;

  ISnapshotClient? get _client => server.clientAs<ISnapshotClient>();

  /// What the list says about it. Known without the content for one that is
  /// too large.
  SnapshotMeta? get meta => _meta;
  SnapshotDetail? get detail => _detail;
  SavedProfile? get profile => _profile;
  HeatmapGrid? get grid => _detail?.heatmap;
  Object? get error => _error;

  /// Whether a picture of the map is on its way into a file.
  bool get drawing => _drawing;

  bool get offered => _client != null;

  bool get gone => switch (_error) {
    final Object error => reactErrorKind(error) == ReactErrorKind.notFound,
    null => false,
  };

  bool get tooLarge => _error is ReactRelayResponseTooLarge;

  @override
  List<Watchable> get watches => <Watchable>[
    desk,
    plane,
    ?_profile,
    server.identity,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    _meta?.id,
    _detail != null,
    _view,
    desk.exporting,
    desk.refusal,
    _drawing,
    server.identity.modded,
  );

  @override
  Object? get dockState =>
      (_meta?.id, _profile != null, grid != null, dockTitle);

  String get dockTitle => grid == null
      ? reactorText(CodeText.details)
      : switch (plane.picked) {
          final HeatmapTarget cell => cellTitle(cell),
          null => reactorText(CodeText.mapCell),
        };

  String? get unit => switch (grid) {
    final HeatmapGrid grid =>
      console.live.server(server.serverId)?.snapshot?.byId[grid.id]?.suffix,
    null => null,
  };

  @override
  void open(SnapshotPlace place) {
    _view = place.view;
    _profile?.view = place.view;
    if (place.snapshot != _id) {
      _id = place.snapshot;
      _forget();
      unawaited(load());
    } else {
      notifyListeners();
    }
  }

  @override
  void close() {}

  void _forget() {
    _meta = null;
    _detail = null;
    _error = null;
    _loading = false;
    _profile?.dispose();
    _profile = null;
    plane.take(null);
  }

  Future<void> load() async {
    final ISnapshotClient? client = _client;
    final String? id = _id;
    if (client == null || id == null || _loading) return;
    _loading = true;
    try {
      final SnapshotDetail detail = await client.snapshot(id);
      if (disposed || id != _id) return;
      _error = null;
      _take(detail);
    } on Object catch (error) {
      if (disposed || id != _id) return;
      _error = error;
      if (tooLarge) unawaited(_find(client, id));
    } finally {
      if (id == _id) _loading = false;
    }
    notifyListeners();
  }

  void _take(SnapshotDetail detail) {
    _detail = detail;
    _meta = detail.meta;
    if (detail.profile case final ProfileData profile) {
      _profile = SavedProfile(
        profile,
        identity: server.identity,
        onView: (ProfileViewKind view) {
          console.frame.arrive();
          showView(view);
        },
        onDetails: () => console.frame.showDock(ProfilerModel.dock),
      )..view = _view;
    }
    if (detail.heatmap case final HeatmapGrid grid) {
      plane
        ..show(
          MapViewport.around(grid.world, (
            x: grid.centerChunkX,
            z: grid.centerChunkZ,
          ), grid.radius.toDouble()),
        )
        ..take(grid);
    }
  }

  /// The file of one that is too large to show needs what the list says.
  Future<void> _find(ISnapshotClient client, String id) async {
    try {
      final List<SnapshotMeta> all = await client.snapshots();
      if (disposed || id != _id) return;
      _meta = all.where((SnapshotMeta each) => each.id == id).firstOrNull;
      notifyListeners();
    } on Object {
      // Without the list there is no file to offer.
    }
  }

  void showView(ProfileViewKind view) {
    if (_id case final String id) {
      console.route.change(SnapshotPlace(server.serverId, id, view: view));
    }
  }

  void copyPosition() {
    if (plane.picked case final HeatmapTarget cell) {
      unawaited(console.copy(cell.clipboardText));
    }
  }

  Future<void> delete() async {
    final SnapshotMeta? meta = _meta;
    if (meta == null || !await desk.delete(meta) || disposed) return;
    console.route.back(SnapshotsPlace(server.serverId));
  }

  /// The map as a PNG in the colours of the page.
  Future<void> savePicture(MapPalette palette) async {
    if ((_meta, grid) case (final SnapshotMeta meta, final HeatmapGrid grid)
        when !_drawing) {
      _draw(true);
      Object? failure;
      try {
        final Uint8List? bytes = await console.host.mapPicture(
          grid,
          palette,
          inOneLine(<String>[
            mapName(grid.id, grid.label),
            grid.world,
            takenText(meta.createdAt),
          ]),
        );
        if (bytes != null) {
          await console.saveFile(heatmapPngName(meta), 'image/png', bytes);
          return;
        }
      } on Object catch (error) {
        failure = error;
      } finally {
        _draw(false);
      }
      console.messages.failed(
        'snapshot-picture',
        reactorText(CodeText.snapshotPngFailed),
        error: failure,
        retry: MessageAction(
          reactorText(SharedText.frameTryAgain),
          () => savePicture(palette).ignore(),
        ),
      );
    }
  }

  void _draw(bool drawing) {
    _drawing = drawing;
    if (!disposed) notifyListeners();
  }

  @override
  void dispose() {
    if (disposed) return;
    _profile?.dispose();
    plane.dispose();
    desk.dispose();
    super.dispose();
  }
}
