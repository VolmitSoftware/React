/// What one picture of the map shows.
library;

import 'package:arcane_ui/arcane_ui.dart' show Color;
import 'package:react_web/model/heatmap.dart';
import 'package:react_web/plot/palette.dart';
import 'package:react_web/screens/map/map_drawing.dart';
import 'package:react_web/screens/map/map_surface.dart';
import 'package:test/test.dart';

import '../../support/heatmaps.dart';

HeatmapCell cell(int x, int z, double score, {int size = 1}) => HeatmapCell(
  x: x,
  z: z,
  sizeChunks: size,
  score: score,
  averageScore: score,
  samples: 3,
);

void main() {
  const double width = 650;
  const double height = 420;
  const MapPalette palette = MapPalette.light;

  List<MapShape> drawn(
    HeatmapGrid grid, {
    double pixels = 30,
    double x = 0,
    double z = 0,
    HeatmapTarget? picked,
    MapSpot? spawn,
    HeatmapGrid? before,
    double fade = 1,
  }) => drawMap(
    MapFrame(
      sight: (x: x, z: z, pixels: pixels),
      grid: grid,
      border: grid.worldBorder,
      picked: picked,
      spawn: spawn,
      words: const MapWords(spawn: 'Spawn', border: 'World border'),
    ),
    palette,
    width: width,
    height: height,
    before: before,
    fade: fade,
  );

  Iterable<String> texts(List<MapShape> shapes) =>
      shapes.whereType<MapText>().map((MapText text) => text.text);

  Iterable<MapRule> dashed(List<MapShape> shapes) =>
      shapes.whereType<MapRule>().where((MapRule rule) => rule.dashed);

  MapFill cellAt(List<MapShape> shapes, Color color) => shapes
      .whereType<MapFill>()
      .firstWhere((MapFill fill) => fill.color.value == color.value);

  test('north is up and east is right', () {
    final List<MapShape> shapes = drawn(
      testGrid(
        cells: <HeatmapCell>[cell(-1, -2, 4), cell(1, 1, 2), cell(0, 0, 0)],
      ),
    );
    final MapFill northwest = cellAt(shapes, palette.colorAt(1));
    final MapFill southeast = cellAt(shapes, palette.colorAt(.5));
    expect(northwest.x, lessThan(southeast.x));
    expect(northwest.y, lessThan(southeast.y));
  });

  test('nothing measured is muted and the highest score is red', () {
    expect(palette.colorAt(0).value, palette.ramp.first.value);
    expect(palette.colorAt(1).value, palette.ramp.last.value);
    expect(palette.ramp.last.red, greaterThan(palette.ramp.last.green * 3));
  });

  test('the colours run from the lowest to the highest score', () {
    final List<MapShape> shapes = drawn(
      testGrid(
        cells: <HeatmapCell>[cell(-1, 0, 41), cell(0, 0, 42), cell(1, 0, 43)],
      ),
    );
    for (final double level in <double>[0, .5, 1]) {
      expect(cellAt(shapes, palette.colorAt(level)).width, greaterThan(0));
    }
  });

  test('the hottest cell has a ring inside of it, unless all are alike', () {
    final HeatmapGrid grid = testGrid(
      cells: <HeatmapCell>[cell(-1, 0, 2), cell(1, 0, 3), cell(1, 1, 3)],
    );
    final MapRing ring = drawn(grid).whereType<MapRing>().single;
    final MapFill hottest = cellAt(drawn(grid), palette.colorAt(1));
    expect(ring.x, hottest.x + 2);
    expect(ring.y, hottest.y + 2);
    expect(ring.width, hottest.width - 4);
    final MapRing far = drawn(grid, pixels: 1).whereType<MapRing>().single;
    expect(far.width, greaterThan(8), reason: 'A dot of a cell is no mark.');
    expect(
      drawn(testGrid(cells: <HeatmapCell>[cell(0, 0, 3), cell(1, 0, 3)]))
          .whereType<MapRing>(),
      isEmpty,
    );
  });

  test('scores stand on cells that are wide enough to read them', () {
    final HeatmapGrid grid = testGrid(cells: <HeatmapCell>[cell(0, 0, 7)]);
    expect(texts(drawn(grid, pixels: 40)), contains('7.0'));
    expect(texts(drawn(grid, pixels: 27)), isNot(contains('7.0')));
    final HeatmapGrid high = testGrid(
      cells: <HeatmapCell>[cell(0, 0, 81234.5)],
    );
    expect(texts(drawn(high, pixels: 40)), contains('81235'));
    expect(texts(drawn(high, pixels: 30)), isNot(contains('81235')));
  });

  test('the picked cell has a whole ring around it', () {
    const HeatmapTarget target = HeatmapTarget(
      world: 'world',
      originChunkX: 1,
      originChunkZ: 1,
      sizeChunks: 1,
    );
    final List<MapRing> rings = drawn(
      testGrid(),
      picked: target,
    ).whereType<MapRing>().toList();
    expect(rings.map((MapRing ring) => ring.line), <double>[1.5, 2]);
    expect(rings.last.width, 29);
    expect(rings.last.height, 29);
  });

  test('region files begin every 32 chunks, also below zero', () {
    final List<MapShape> shapes = drawn(
      testGrid(origin: -40, side: 80),
      pixels: 6,
    );
    final MapField field = MapField((x: 0, z: 0, pixels: 6), width, height);
    final Iterable<double> uprights = shapes
        .whereType<MapRule>()
        .where((MapRule rule) => rule.x1 == rule.x2 && rule.y2 == height)
        .map((MapRule rule) => rule.x1);
    expect(uprights, containsAll(<double>[field.xOf(-32), field.xOf(32)]));
  });

  test('a close grid does not fill a wide view with region lines', () {
    expect(drawn(testGrid(side: 17), pixels: .003).length, lessThan(100));
  });

  test('all four edges of a border that fits', () {
    final List<MapShape> shapes = drawn(
      testGrid(
        border: const HeatmapWorldBorder(
          centerBlockX: 0,
          centerBlockZ: 0,
          sizeBlocks: 128,
        ),
      ),
    );
    expect(dashed(shapes), hasLength(4));
    expect(texts(shapes), contains('World border'));
  });

  test('no edge where the border lies outside of the picture', () {
    expect(
      dashed(
        drawn(
          testGrid(
            border: const HeatmapWorldBorder(
              centerBlockX: 0,
              centerBlockZ: 0,
              sizeBlocks: 60000000,
            ),
          ),
        ),
      ),
      isEmpty,
    );
  });

  test('the spawn has its name, and none when it is far away', () {
    expect(texts(drawn(testGrid(), spawn: (x: 1, z: 1))), contains('Spawn'));
    expect(
      texts(drawn(testGrid(), spawn: (x: 900, z: 1))),
      isNot(contains('Spawn')),
    );
  });

  test('the name of the border makes room for that of the spawn', () {
    final List<MapShape> shapes = drawn(
      testGrid(
        border: const HeatmapWorldBorder(
          centerBlockX: 0,
          centerBlockZ: 0,
          sizeBlocks: 128,
        ),
      ),
      spawn: (x: -1, z: -4),
    );
    MapText named(String name) => shapes.whereType<MapText>().firstWhere(
      (MapText text) => text.text == name,
    );
    expect((named('Spawn').y - named('World border').y).abs(), greaterThan(18));
  });

  test('the number at the end of the world fits on its ruler', () {
    final Iterable<MapText> numbers = drawn(
      testGrid(),
      pixels: .000107,
    ).whereType<MapText>().where((MapText text) => text.align == MapAlign.end);
    expect(numbers.map((MapText text) => text.text), contains('-1048576'));
    for (final MapText number in numbers) {
      expect(number.x, greaterThan(number.text.length * MapText.letter));
    }
  });

  test('no score stands under the mark of the spawn', () {
    final HeatmapGrid grid = testGrid(
      cells: <HeatmapCell>[cell(1, 1, 4), cell(1, 3, 8)],
    );
    expect(texts(drawn(grid)), containsAll(<String>['4.0', '8.0']));
    final Iterable<String> marked = texts(drawn(grid, spawn: (x: 1, z: 1)));
    expect(marked, contains('8.0'));
    expect(marked, isNot(contains('4.0')));
  });

  test('a new grid comes in over the one before', () {
    final HeatmapGrid grid = testGrid(cells: <HeatmapCell>[cell(0, 0, 4)]);
    final List<MapShape> half = drawn(
      grid,
      before: testGrid(cells: <HeatmapCell>[cell(0, 0, 4)]),
      fade: .5,
    );
    final List<int> strengths = half
        .whereType<MapFill>()
        .where(
          (MapFill fill) =>
              fill.color.withAlpha(255).value == palette.colorAt(.5).value,
        )
        .map((MapFill fill) => fill.color.alpha)
        .toList();
    expect(strengths, <int>[255, 128]);
  });

  test('no number on a ruler is cut at the edge', () {
    for (double x = 1000; x < 1010; x += .5) {
      final Iterable<MapText> numbers = drawn(
        testGrid(),
        x: x,
      ).whereType<MapText>().where((MapText text) => text.y == 10);
      expect(numbers, isNotEmpty);
      for (final MapText number in numbers) {
        expect(
          number.x + number.text.length * MapText.letter,
          lessThanOrEqualTo(width),
        );
      }
    }
  });

  test('numbers on the rulers do not run into each other', () {
    final List<MapText> numbers = drawn(
      testGrid(),
      pixels: .001,
      x: 1000000,
    ).whereType<MapText>().where((MapText text) => text.y == 10).toList();
    expect(numbers, isNotEmpty);
    for (int index = 1; index < numbers.length; index++) {
      expect(
        numbers[index].x - numbers[index - 1].x,
        greaterThan(numbers[index - 1].text.length * MapText.letter),
      );
    }
  });
}
