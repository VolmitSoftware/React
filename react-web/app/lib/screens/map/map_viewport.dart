/// The part of a world that shows, and the moves on it.
library;

import 'dart:math' as math;

import '../../model/heatmap.dart';

/// How far from the middle of a world a server answers for, and the most that
/// one picture holds, in chunks.
const int mapReach = 1875000;

/// A chunk by its coordinates.
typedef MapSpot = ({int x, int z});

/// The part of the world that shows: its middle in chunks and how many pixels
/// one chunk has.
typedef MapSight = ({double x, double z, double pixels});

/// What one request asks for.
typedef MapQuery = ({String map, String world, int x, int z, int radius});

final class MapViewport {
  const MapViewport._({
    required this.world,
    required this.x,
    required this.z,
    required this.radius,
  });

  /// Holds every number inside what a server answers for.
  factory MapViewport({
    required String world,
    required double x,
    required double z,
    required double radius,
  }) => MapViewport._(
    world: world,
    x: x.clamp(-mapReach.toDouble(), mapReach.toDouble()),
    z: z.clamp(-mapReach.toDouble(), mapReach.toDouble()),
    radius: radius.clamp(1, mapReach.toDouble()),
  );

  /// The chunk in the middle, and [radius] chunks on each side of it.
  factory MapViewport.around(String world, MapSpot chunk, double radius) =>
      MapViewport(
        world: world,
        x: chunk.x + .5,
        z: chunk.z + .5,
        radius: radius,
      );

  /// Everything inside [border].
  factory MapViewport.of(String world, HeatmapWorldBorder border) {
    final int west = (border.minimumBlockX / 16).floor();
    final int east = (border.maximumBlockX / 16).ceil() - 1;
    final int north = (border.minimumBlockZ / 16).floor();
    final int south = (border.maximumBlockZ / 16).ceil() - 1;
    final MapSpot middle = (
      x: ((west + east) / 2).floor(),
      z: ((north + south) / 2).floor(),
    );
    return MapViewport.around(
      world,
      middle,
      <int>[
        middle.x - west,
        east - middle.x,
        middle.z - north,
        south - middle.z,
      ].reduce(math.max).toDouble(),
    );
  }

  final String world;

  /// The middle, in chunks and parts of them.
  final double x;
  final double z;

  /// How many whole chunks show on each side of the one in the middle, along
  /// the shorter edge of the picture.
  final double radius;

  MapSpot get center => (x: x.floor(), z: z.floor());

  MapViewport movedTo({String? world, double? x, double? z, double? radius}) =>
      MapViewport(
        world: world ?? this.world,
        x: x ?? this.x,
        z: z ?? this.z,
        radius: radius ?? this.radius,
      );

  /// Half as many chunks for a [factor] of 2.
  MapViewport zoomed(double factor) => movedTo(radius: radius / factor);

  bool get isClosest => radius <= 1;
  bool get isWidest => radius >= mapReach;

  /// How it stands in a picture whose shorter edge has [edge] pixels.
  MapSight sight(double edge) => (x: x, z: z, pixels: edge / (radius * 2 + 1));

  /// Where a hand has put the picture.
  MapViewport seenFrom(MapSight sight, double edge) =>
      movedTo(x: sight.x, z: sight.z, radius: (edge / sight.pixels - 1) / 2);

  /// The smallest square around the chunk in the middle that fills a picture
  /// of this size.
  MapQuery query(String map, {double? width, double? height}) {
    final MapSpot at = center;
    double half = radius + .5;
    if (width != null && height != null) {
      half *= math.max(width, height) / math.min(width, height);
    }
    double reach = 0;
    for (final double side in <double>[
      at.x - (x - half),
      x + half - at.x - 1,
      at.z - (z - half),
      z + half - at.z - 1,
    ]) {
      reach = math.max(reach, side);
    }
    return (
      map: map,
      world: world,
      x: at.x,
      z: at.z,
      // A rounding error is no chunk.
      radius: (reach - 1e-6).ceil().clamp(1, mapReach),
    );
  }

  @override
  bool operator ==(Object other) =>
      other is MapViewport &&
      other.world == world &&
      other.x == x &&
      other.z == z &&
      other.radius == radius;

  @override
  int get hashCode => Object.hash(world, x, z, radius);
}

/// The cell of [grid] that holds the chunk. Null outside of it.
HeatmapTarget? cellAround(HeatmapGrid grid, MapSpot chunk) {
  final int column = ((chunk.x - grid.originChunkX) / grid.cellSizeChunks)
      .floor();
  final int row = ((chunk.z - grid.originChunkZ) / grid.cellSizeChunks).floor();
  if (column < 0 || row < 0 || column >= grid.columns || row >= grid.rows) {
    return null;
  }
  return HeatmapTarget(
    world: grid.world,
    originChunkX: grid.originChunkX + column * grid.cellSizeChunks,
    originChunkZ: grid.originChunkZ + row * grid.cellSizeChunks,
    sizeChunks: grid.cellSizeChunks,
  );
}

/// [picked] moved by whole cells, held inside [grid]. Without a pick in it the
/// first step goes to [middle].
MapSpot stepInGrid(
  HeatmapGrid grid,
  MapSpot? picked,
  MapSpot middle, {
  int columns = 0,
  int rows = 0,
}) {
  int held(int chunk, int origin, int cells) =>
      chunk.clamp(origin, origin + (cells - 1) * grid.cellSizeChunks);
  final HeatmapTarget? from = picked == null ? null : cellAround(grid, picked);
  final MapSpot to = from == null
      ? middle
      : (
          x: from.originChunkX + columns * grid.cellSizeChunks,
          z: from.originChunkZ + rows * grid.cellSizeChunks,
        );
  final MapSpot inside = (
    x: held(to.x, grid.originChunkX, grid.columns),
    z: held(to.z, grid.originChunkZ, grid.rows),
  );
  final HeatmapTarget cell = cellAround(grid, inside)!;
  return (x: cell.originChunkX, z: cell.originChunkZ);
}

/// Whether region files (32 chunks) are wide enough to draw their lines. A
/// quick zoom shows the grid of the closer view for a moment, so its cells do
/// not tell how wide a chunk is now.
bool showsRegions(HeatmapGrid grid, double pixels) =>
    pixels * 32 >= 6 &&
    grid.cellSizeChunks <= 32 &&
    math.max(grid.columns, grid.rows) <= 96;

/// How many chunks two numbers on the rulers are apart, so that they stand at
/// least [room] pixels from each other: 1, 2, 4 and so on, like the cells.
int rulerStep(double pixels, double room) {
  int step = 1;
  while (step * pixels < room && step < mapReach) {
    step *= 2;
  }
  return step;
}
