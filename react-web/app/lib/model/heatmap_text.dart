/// A cell of the map in words.
library;

import '../localization/reactor_text.dart';
import '../localization/text/code_text.dart';
import 'heatmap.dart';
import 'units.dart';

/// "Chunk 3, -2", or the chunk range of a cell that spans several.
String heatmapChunkText(int chunkX, int chunkZ, int size) => size == 1
    ? reactorText(CodeText.heatmapChunkCoordinate, <String, Object?>{
        'x': chunkX,
        'z': chunkZ,
      })
    : reactorText(CodeText.heatmapChunkRange, <String, Object?>{
        'minX': chunkX,
        'maxX': chunkX + size - 1,
        'minZ': chunkZ,
        'maxZ': chunkZ + size - 1,
      });

String heatmapBlockText(int chunkX, int chunkZ, int size) =>
    reactorText(CodeText.heatmapBlockRange, <String, Object?>{
      'minX': chunkX * 16,
      'maxX': (chunkX + size) * 16 - 1,
      'minZ': chunkZ * 16,
      'maxZ': (chunkZ + size) * 16 - 1,
    });

/// The region file that holds the chunk: "r.-1.0.mca".
String regionFile(int chunkX, int chunkZ) =>
    'r.${(chunkX / 32).floor()}.${(chunkZ / 32).floor()}.mca';

/// The region files under a cell. One of up to 32 chunks lies in one file.
String heatmapRegionText(int chunkX, int chunkZ, int size) => size <= 32
    ? regionFile(chunkX, chunkZ)
    : reactorText(CodeText.mapRegionRange, <String, Object?>{
        'from': regionFile(chunkX, chunkZ),
        'to': regionFile(chunkX + size - 1, chunkZ + size - 1),
      });

/// Both ends of the scale with the [unit] of the scores.
(String, String) heatmapScaleText(HeatmapScale scale, String? unit) => (
  withUnit(compactNumber(scale.low), unit),
  withUnit(compactNumber(scale.high), unit),
);
