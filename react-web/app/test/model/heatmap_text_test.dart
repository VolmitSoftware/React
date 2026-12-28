library;

import 'package:react_web/model/heatmap.dart';
import 'package:react_web/model/heatmap_text.dart';
import 'package:test/test.dart';

import '../support/heatmaps.dart';

void main() {
  const HeatmapCell cell = HeatmapCell(
    x: -8,
    z: -16,
    sizeChunks: 8,
    score: 5,
    averageScore: 3,
    samples: 9,
  );

  test('one chunk and a square of chunks', () {
    expect(heatmapChunkText(3, -2, 1), 'Chunk 3, -2');
    expect(heatmapChunkText(-8, -16, 8), 'Chunks -8 to -1, -16 to -9');
    expect(heatmapBlockText(-8, -16, 8), '-128 to -1, -256 to -129');
  });

  test('the region file of a chunk, also below zero', () {
    expect(regionFile(0, 31), 'r.0.0.mca');
    expect(regionFile(-1, 32), 'r.-1.1.mca');
    expect(heatmapRegionText(-32, 0, 32), 'r.-1.0.mca');
    expect(heatmapRegionText(-64, 0, 64), 'r.-2.0.mca to r.-1.1.mca');
  });

  test('the scale runs from the lowest to the highest score', () {
    HeatmapCell at(double score) => HeatmapCell(
      x: score.round(),
      z: 0,
      sizeChunks: 1,
      score: score,
      averageScore: score,
      samples: 1,
    );
    final HeatmapScale scale = HeatmapScale.of(
      testGrid(cells: <HeatmapCell>[at(4), at(12), at(8)]),
    )!;
    expect(heatmapScaleText(scale, 'ms'), ('4 ms', '12 ms'));
    expect(heatmapScaleText(scale, null), ('4', '12'));
    expect(scale.hottest.x, 12);
    expect(scale.levelOf(8), .5);
  });

  test('a grid without samples has no scale, and a flat one stays muted', () {
    expect(HeatmapScale.of(testGrid()), isNull);
    final HeatmapScale flat = HeatmapScale.of(
      testGrid(cells: <HeatmapCell>[cell, cell]),
    )!;
    expect(flat.flat, isTrue);
    expect(flat.levelOf(5), .5);
  });
}
