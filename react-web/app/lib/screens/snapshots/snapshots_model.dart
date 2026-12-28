import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/go_to.dart';
import '../../frame/place_view.dart';
import '../../model/snapshot.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../service/react_exceptions.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart';
import '../../state/server_session.dart';
import '../../ui/gate.dart' show grantSources;
import '../../ui/table_plan.dart' show TableSort;
import 'snapshot_desk.dart';

/// The snapshots that a server keeps.
final class SnapshotsModel extends PlaceModel {
  SnapshotsModel(this.console, this.server)
    : desk = SnapshotDesk(console, server) {
    if (server.clientAs<ISnapshotClient>() case final ISnapshotClient client) {
      list = Polled<(SnapshotKind?, List<SnapshotMeta>)>(
        () async {
          final SnapshotKind? kind = _kind;
          return (kind, await client.snapshots(kind: kind));
        },
        every: const Duration(seconds: 30),
        sight: console.host,
      )..addListener(_told);
    }
  }

  final ReactConsole console;
  final ServerSession server;
  final SnapshotDesk desk;

  /// What the server gave for which kind. Null when the way to it has none.
  Polled<(SnapshotKind?, List<SnapshotMeta>)>? list;

  SnapshotKind? _kind;
  TableSort _sort = const TableSort('taken', descending: true);
  bool _open = false;
  List<SnapshotMeta>? _known;
  SnapshotKind? _knownKind;
  List<SnapshotMeta> _rows = const <SnapshotMeta>[];

  /// The kind that shows, null for all.
  SnapshotKind? get kind => _kind;
  TableSort get sort => _sort;

  set sort(TableSort sort) {
    _sort = sort;
    notifyListeners();
  }

  /// A server from before the snapshots does not know their address.
  bool get offered => switch (list) {
    final Polled<Object?> list =>
      list.hasValue ||
          list.error == null ||
          reactErrorKind(list.error!) != ReactErrorKind.notFound,
    null => false,
  };

  /// What there is of the chosen kind. While the server looks for another
  /// kind, those that are known already show. Null while none are known.
  List<SnapshotMeta>? get rows {
    final (SnapshotKind?, List<SnapshotMeta>)? all = list?.value;
    if (all == null) return null;
    if (!identical(all.$2, _known) || _kind != _knownKind) {
      _known = all.$2;
      _knownKind = _kind;
      _rows = <SnapshotMeta>[
        for (final SnapshotMeta each in all.$2)
          if (_kind == null || each.kind == _kind) each,
      ];
    }
    return _rows.isEmpty && all.$1 != null && all.$1 != _kind ? null : _rows;
  }

  @override
  List<Watchable> get watches => <Watchable>[
    ?list,
    desk,
    server.identity,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    offered,
    rows?.length,
    _kind,
    server.identity.modded,
    list?.stale,
    list?.error,
    console.frame.fit == FrameFit.phone,
  );

  @override
  void open(SnapshotsPlace place) {
    final bool other = place.kind != _kind;
    _kind = place.kind;
    final Polled<Object?>? list = this.list;
    if (list == null) return;
    if (!_open) {
      _open = true;
      list.start();
      // What is there from the last visit can be gone.
      if (list.hasValue) list.now().ignore();
    } else if (other) {
      notifyListeners();
      list.now().ignore();
    }
  }

  @override
  void close() {
    _open = false;
    list?.stop();
  }

  /// An answer that was on its way when the kind changed is about the other
  /// one.
  void _told() {
    final Polled<(SnapshotKind?, List<SnapshotMeta>)>? list = this.list;
    if (list == null || !_open || list.loading || list.error != null) return;
    if (list.value case (final SnapshotKind? kind, _) when kind != _kind) {
      list.now().ignore();
    }
  }

  void chooseKind(SnapshotKind? kind) =>
      console.route.change(SnapshotsPlace(server.serverId, kind: kind));

  SnapshotPlace placeOf(SnapshotMeta meta) =>
      SnapshotPlace(server.serverId, meta.id);

  void show(SnapshotMeta meta) => openPlace(console, placeOf(meta));

  Future<void> delete(SnapshotMeta meta) async {
    if (await desk.delete(meta) && !disposed) await list?.now();
  }

  @override
  void dispose() {
    if (disposed) return;
    list?.dispose();
    desk.dispose();
    super.dispose();
  }
}
