import 'dart:async';

import 'package:clock/clock.dart';
import 'package:fake_async/fake_async.dart';
import 'package:react_web/model/heatmap.dart';
import 'package:react_web/screens/map/grid_feed.dart';
import 'package:react_web/screens/map/map_viewport.dart';
import 'package:react_web/service/client_interfaces.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/polled.dart';
import 'package:test/test.dart';

import '../../support/heatmaps.dart';

final class _Heatmaps implements IHeatmapClient {
  final List<(Duration, int?)> asked = <(Duration, int?)>[];
  late DateTime begun;
  Duration takes = const Duration(milliseconds: 40);
  Object? fails;
  int running = 0;
  int most = 0;

  @override
  Future<List<HeatmapSummary>> heatmaps() async => const <HeatmapSummary>[];

  @override
  Future<HeatmapGrid> heatmap(
    String id, {
    String? world,
    int? centerChunkX,
    int? centerChunkZ,
    int? radius,
  }) async {
    asked.add((clock.now().difference(begun), centerChunkX));
    running++;
    if (running > most) most = running;
    await Future<void>.delayed(takes);
    running--;
    if (fails case final Object fails) throw fails;
    return testGrid(center: centerChunkX!);
  }
}

final class _Sight implements PageSight {
  final StreamController<bool> changes = StreamController<bool>.broadcast(
    sync: true,
  );
  @override
  bool visible = true;

  @override
  Stream<bool> get visibleChanges => changes.stream;

  void show(bool shows) {
    visible = shows;
    changes.add(shows);
  }
}

MapQuery query(int x, {String world = 'world', String map = 'cost'}) =>
    (map: map, world: world, x: x, z: 0, radius: 8);

void main() {
  void run(
    void Function(FakeAsync time, _Heatmaps server, GridFeed feed, _Sight sight)
    body,
  ) => fakeAsync((FakeAsync time) {
    final _Heatmaps server = _Heatmaps()..begun = clock.now();
    final _Sight sight = _Sight();
    final GridFeed feed = GridFeed(server, sight)..start();
    body(time, server, feed, sight);
    feed.dispose();
  });

  test('a drag asks at most every 250 ms, and last for where it ended', () {
    run((FakeAsync time, _Heatmaps server, GridFeed feed, _Sight _) {
      for (int step = 0; step <= 60; step++) {
        feed.want(query(step));
        time.elapse(const Duration(milliseconds: 16));
      }
      time.elapse(const Duration(seconds: 1));
      final List<Duration> times = <Duration>[
        for (final (Duration at, int? _) in server.asked) at,
      ];
      for (int index = 1; index < times.length; index++) {
        expect(
          times[index] - times[index - 1],
          greaterThanOrEqualTo(GridFeed.apart),
        );
      }
      expect(times.length, inInclusiveRange(4, 6));
      expect(server.asked.last.$2, 60);
    });
  });

  test('a slow server never has two questions at once', () {
    run((FakeAsync time, _Heatmaps server, GridFeed feed, _Sight _) {
      server.takes = const Duration(milliseconds: 900);
      for (int step = 0; step < 100; step++) {
        feed.want(query(step));
        time.elapse(const Duration(milliseconds: 30));
      }
      time.elapse(const Duration(seconds: 2));
      expect(server.most, 1);
      expect(feed.grid?.centerChunkX, 99);
    });
  });

  test('asks again every ten seconds, but not while the page is hidden', () {
    run((FakeAsync time, _Heatmaps server, GridFeed feed, _Sight sight) {
      feed.want(query(0));
      time.elapse(const Duration(seconds: 21));
      expect(server.asked, hasLength(3));
      sight.show(false);
      time.elapse(const Duration(minutes: 5));
      expect(server.asked, hasLength(3));
      sight.show(true);
      time.elapse(const Duration(milliseconds: 100));
      expect(server.asked, hasLength(4));
    });
  });

  test('a failure keeps the cells and says that they are old', () {
    run((FakeAsync time, _Heatmaps server, GridFeed feed, _Sight _) {
      feed.want(query(0));
      time.elapse(const Duration(seconds: 1));
      server.fails = const ReactUnavailable();
      time.elapse(const Duration(seconds: 10));
      expect(feed.grid, isNotNull);
      expect(feed.stale, isTrue);
      server.fails = null;
      time.elapse(const Duration(seconds: 11));
      expect(feed.stale, isFalse);
    });
  });

  test('does not ask again where the answer stays no', () {
    run((FakeAsync time, _Heatmaps server, GridFeed feed, _Sight _) {
      server.fails = const ReactForbidden();
      feed.want(query(0));
      time.elapse(const Duration(minutes: 2));
      expect(server.asked, hasLength(1));
      expect(feed.error, isA<ReactForbidden>());
    });
  });

  test('another world drops the cells of the one before', () {
    run((FakeAsync time, _Heatmaps server, GridFeed feed, _Sight _) {
      feed.want(query(0));
      time.elapse(const Duration(seconds: 1));
      feed.want(query(0, world: 'nether'));
      expect(feed.grid, isNull);
      time.elapse(const Duration(seconds: 1));
      expect(feed.grid, isNotNull);
    });
  });

  test('an answer about the world before is not shown', () {
    run((FakeAsync time, _Heatmaps server, GridFeed feed, _Sight _) {
      server.takes = const Duration(seconds: 1);
      feed.want(query(4));
      time.elapse(const Duration(milliseconds: 500));
      feed.want(query(7, world: 'nether'));
      time.elapse(const Duration(milliseconds: 700));
      expect(feed.grid, isNull);
      time.elapse(const Duration(seconds: 1));
      expect(feed.grid?.centerChunkX, 7);
    });
  });
}
