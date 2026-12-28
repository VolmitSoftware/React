import 'dart:math' as math;

import 'sample_metrics.dart' show SampleJson;

/// The body of `heatmaps/<id>` for any part of a world. The hot spots stand
/// still in the world, so a person can move away from them and come back.
SampleJson sampleMap(
  SampleJson map, {
  required int atMs,
  String? world,
  int? centerX,
  int? centerZ,
  int? radius,
}) {
  final List<SampleJson> spots = <SampleJson>[
    for (final Object? spot
        in map['spots'] as List<Object?>? ?? const <Object?>[])
      spot! as SampleJson,
  ];
  int number(SampleJson? json, String key) => (json?[key] as num? ?? 0).toInt();
  final int middleX = centerX ?? number(spots.firstOrNull, 'x');
  final int middleZ = centerZ ?? number(spots.firstOrNull, 'z');
  final int reach = (radius ?? 8).clamp(1, 1875000);
  int cell = 1;
  while (cell < ((reach * 2 + 1) / 33).ceil()) {
    cell *= 2;
  }
  final int originX = ((middleX - reach) / cell).floor() * cell;
  final int originZ = ((middleZ - reach) / cell).floor() * cell;
  final int width = ((middleX + reach - originX + 1) / cell).ceil();
  final int height = ((middleZ + reach - originZ + 1) / cell).ceil();
  final String where = world ?? map['world'] as String? ?? 'minecraft:world';
  final bool busy = where == map['world'];

  double scoreAt(int x, int z) {
    double score = 0;
    for (final SampleJson spot in spots) {
      final double dx = (x + cell / 2 - number(spot, 'x')).toDouble();
      final double dz = (z + cell / 2 - number(spot, 'z')).toDouble();
      final double spread = number(spot, 'spread') + cell / 2;
      final double share = math.exp(
        -(dx * dx + dz * dz) / (2 * spread * spread),
      );
      score = math.max(score, number(spot, 'score') * share);
    }
    return score * (0.78 + _grain(x, z) * 0.22) * (busy ? 1 : 0.35);
  }

  return <String, Object?>{
    'id': map['id'],
    'label': map['label'],
    'world': where,
    'centerChunkX': middleX,
    'centerChunkZ': middleZ,
    'radius': reach,
    'originChunkX': originX,
    'originChunkZ': originZ,
    'width': width,
    'height': height,
    'cellSizeChunks': cell,
    'capturedAtMs': atMs,
    'spawnChunkX': map['spawnChunkX'],
    'spawnChunkZ': map['spawnChunkZ'],
    'worldBorder': map['worldBorder'],
    'min': 0.0,
    'max': 100.0,
    'cells': <SampleJson>[
      for (int row = 0; row < height; row++)
        for (int column = 0; column < width; column++)
          if (scoreAt(originX + column * cell, originZ + row * cell)
              case final double score when score >= 3)
            <String, Object?>{
              'x': originX + column * cell,
              'z': originZ + row * cell,
              'sizeChunks': cell,
              'score': (score * 10).roundToDouble() / 10,
              'averageScore': (score * 7.4).roundToDouble() / 10,
              'samples': 4 + (_grain(column, row) * 36).round(),
            },
    ],
  };
}

/// 0 to 1, always the same for one place.
double _grain(int x, int z) {
  final double wave = math.sin(x * 12.9898 + z * 78.233) * 43758.5453;
  return wave - wave.floorToDouble();
}
