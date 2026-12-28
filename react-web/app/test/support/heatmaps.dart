/// A map grid for tests, five by five around the spawn.
library;

import 'package:react_web/model/heatmap.dart';

HeatmapGrid testGrid({
  int origin = -2,
  int side = 5,
  int cellSize = 1,
  int center = 0,
  HeatmapWorldBorder? border,
  List<HeatmapCell> cells = const <HeatmapCell>[],
}) => HeatmapGrid(
  id: 'chunk-load-gen-cost-map',
  label: 'Chunk load',
  world: 'world',
  centerChunkX: center,
  centerChunkZ: center,
  radius: 2,
  originChunkX: origin,
  originChunkZ: origin,
  width: side,
  height: side,
  cellSizeChunks: cellSize,
  capturedAtMs: 1750000000000,
  spawnChunkX: 0,
  spawnChunkZ: 0,
  worldBorder: border,
  cells: cells,
);
