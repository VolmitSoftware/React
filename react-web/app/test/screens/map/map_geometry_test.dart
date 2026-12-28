/// The arithmetic of the map: what shows, which cell is where, and what is
/// asked for it.
library;

import 'package:react_web/model/heatmap.dart';
import 'package:react_web/screens/map/map_drawing.dart';
import 'package:react_web/screens/map/map_plane.dart';
import 'package:react_web/screens/map/map_viewport.dart';
import 'package:test/test.dart';

import '../../support/heatmaps.dart';

MapViewport view({double x = 0, double z = 0, double radius = 8}) =>
    MapViewport(world: 'world', x: x, z: z, radius: radius);

void main() {
  group('the view', () {
    test('holds a border below zero whole', () {
      final MapViewport fitted = MapViewport.of(
        'world',
        const HeatmapWorldBorder(
          centerBlockX: -256,
          centerBlockZ: -512,
          sizeBlocks: 1024,
        ),
      );
      expect(fitted.center, (x: -17, z: -33));
      expect(fitted.radius, 32);
    });

    test('stays inside of what a server answers for', () {
      final MapViewport far = view(x: 9e6, z: -9e6, radius: 1e9);
      expect((far.x, far.z, far.radius), (1875000, -1875000, 1875000));
      expect(far.isWidest, isTrue);
      expect(view(radius: 1.5).zoomed(4).isClosest, isTrue);
    });

    test('asks for the smallest square that fills the picture', () {
      final MapViewport around = MapViewport.around('world', (x: 3, z: -2), 8);
      expect(around.query('cost'), (
        map: 'cost',
        world: 'world',
        x: 3,
        z: -2,
        radius: 8,
      ));
      expect(around.query('cost', width: 800, height: 400).radius, 17);
      // Part of a chunk at each edge.
      expect(around.movedTo(x: 3.9).query('cost').radius, 9);
    });
  });

  group('the picture', () {
    const MapSight sight = (x: 0, z: 0, pixels: 10);
    const MapField field = MapField(sight, 650, 420);

    test('finds the chunk under a place, not on a ruler', () {
      expect(field.spotAt(field.xOf(-3) + 1, field.yOf(4) + 1), (x: -3, z: 4));
      expect(field.spotAt(10, 200), isNull);
      expect(field.spotAt(200, 5), isNull);
    });

    test('goes with the hand', () {
      final MapSight moved = field.dragged(30, -20);
      expect((moved.x, moved.z), (-3, 2));
    });

    test('grows around the pointer', () {
      final MapSight closer = field.zoomedAt(400, 100, 2);
      final MapField after = MapField(closer, 650, 420);
      expect(closer.pixels, 20);
      expect(after.chunkX(400), closeTo(field.chunkX(400), 1e-9));
      expect(after.chunkZ(100), closeTo(field.chunkZ(100), 1e-9));
    });

    test('never shows less than three chunks', () {
      expect(field.zoomedAt(400, 100, 1000).pixels, closeTo(400 / 3, 1e-9));
    });
  });

  group('cells', () {
    final HeatmapGrid grid = testGrid(origin: -16, side: 4, cellSize: 8);

    test('are found by any chunk in them, also below zero', () {
      final HeatmapTarget cell = cellAround(grid, (x: -1, z: -9))!;
      expect((cell.originChunkX, cell.originChunkZ), (-8, -16));
      expect((cell.centerBlockX, cell.centerBlockZ), (-64, -192));
      expect(cellAround(grid, (x: 16, z: 0)), isNull);
    });

    test('are walked through one by one, and the walk ends at the edge', () {
      MapSpot at = stepInGrid(grid, null, (x: 3, z: 3));
      expect(at, (x: 0, z: 0));
      at = stepInGrid(grid, at, (x: 0, z: 0), columns: 1);
      expect(at, (x: 8, z: 0));
      expect(stepInGrid(grid, at, (x: 0, z: 0), columns: 1), (x: 8, z: 0));
      expect(stepInGrid(grid, at, (x: 0, z: 0), rows: -1), (x: 8, z: -8));
    });

    test('show region files only while those are wide enough', () {
      expect(showsRegions(testGrid(side: 96), 7), isTrue);
      expect(showsRegions(testGrid(side: 97), 7), isFalse);
      expect(showsRegions(testGrid(side: 5, cellSize: 32), 7), isTrue);
      expect(showsRegions(testGrid(side: 5, cellSize: 64), 7), isFalse);
      expect(showsRegions(testGrid(side: 96), .1), isFalse);
    });

    test('ruler numbers keep their distance', () {
      expect(rulerStep(60, 56), 1);
      expect(rulerStep(10, 56), 8);
      expect(rulerStep(.001, 56), 65536);
    });
  });

  group('the plane', () {
    late MapPlane plane;

    setUp(() {
      plane = MapPlane()
        ..measure(650, 420)
        ..show(MapViewport.around('world', (x: 0, z: 0), 8))
        ..take(testGrid(origin: -8, side: 17));
    });

    test('gives up a pick that the new grid does not hold', () {
      plane.pick((x: 7, z: 7));
      expect(plane.picked?.originChunkX, 7);
      plane.take(testGrid(origin: -20, side: 17));
      expect(plane.picked, isNull);
    });

    test('follows a pick that leaves the picture', () {
      plane.pick((x: 0, z: 7));
      final double before = plane.view!.z;
      plane.step(0, 1);
      expect(plane.view!.z, before);
      plane
        ..take(testGrid(origin: -8, side: 30))
        ..step(0, 1);
      expect(plane.view!.z, closeTo(before + 1, 1e-6));
    });

    test('moves by half of what shows', () {
      plane.pan(1, 0);
      expect(plane.view!.x, .5 + 8.5);
      plane.goToSpawn();
      expect(plane.view!.center, (x: 0, z: 0));
      expect(plane.view!.radius, 8);
    });
  });
}
