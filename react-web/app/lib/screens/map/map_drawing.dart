/// What a picture of the map shows, as shapes in the order they are painted.
/// North is up and east is right in every language.
library;

import 'dart:math' as math;

import 'package:arcane_ui/arcane_ui.dart' show Color;

import '../../model/heatmap.dart';
import '../../plot/palette.dart';
import 'map_surface.dart';
import 'map_viewport.dart';

/// Where chunks stand on a picture of [width] by [height] pixels.
final class MapField {
  const MapField(this.sight, this.width, this.height);

  /// The rulers with the chunk numbers. The world ends at a number of eight
  /// letters.
  static const double left = 58;
  static const double top = 20;

  /// The shorter edge of what the rulers leave free.
  static double edgeOf(double width, double height) =>
      math.max(1, math.min(width - left, height - top));

  final MapSight sight;
  final double width;
  final double height;

  double get edge => edgeOf(width, height);
  double get middleX => left + (width - left) / 2;
  double get middleY => top + (height - top) / 2;

  double xOf(num chunk) => middleX + (chunk - sight.x) * sight.pixels;
  double yOf(num chunk) => middleY + (chunk - sight.z) * sight.pixels;
  double chunkX(double x) => sight.x + (x - middleX) / sight.pixels;
  double chunkZ(double y) => sight.z + (y - middleY) / sight.pixels;

  bool holds(double x, double y) =>
      x >= left && y >= top && x < width && y < height;

  /// Null on a ruler and beside the picture.
  MapSpot? spotAt(double x, double y) =>
      holds(x, y) ? (x: chunkX(x).floor(), z: chunkZ(y).floor()) : null;

  /// The picture moved by pixels.
  MapSight dragged(double byX, double byY) => (
    x: sight.x - byX / sight.pixels,
    z: sight.z - byY / sight.pixels,
    pixels: sight.pixels,
  );

  /// The picture [factor] times as big. What is at [x], [y] stays there.
  MapSight zoomedAt(double x, double y, double factor) {
    final double pixels = (sight.pixels * factor).clamp(
      edge / (mapReach * 2 + 1),
      edge / 3,
    );
    return (
      x: chunkX(x) - (x - middleX) / pixels,
      z: chunkZ(y) - (y - middleY) / pixels,
      pixels: pixels,
    );
  }
}

sealed class MapShape {
  const MapShape(this.color);

  final Color color;
}

final class MapFill extends MapShape {
  const MapFill(this.x, this.y, this.width, this.height, super.color);

  final double x;
  final double y;
  final double width;
  final double height;
}

/// Slanted lines, for cells without samples.
final class MapHatch extends MapShape {
  const MapHatch(
    this.x,
    this.y,
    this.width,
    this.height,
    super.color, {
    this.along = 0,
  });

  /// From one line to the next.
  static const double apart = 8;

  final double x;
  final double y;
  final double width;
  final double height;

  /// Where the first line crosses the upper edge of the picture. The lines
  /// move with the map.
  final double along;
}

final class MapRing extends MapShape {
  const MapRing(
    this.x,
    this.y,
    this.width,
    this.height,
    super.color, {
    this.line = 1,
  });

  final double x;
  final double y;
  final double width;
  final double height;
  final double line;
}

/// Straight up or straight across.
final class MapRule extends MapShape {
  const MapRule(
    this.x1,
    this.y1,
    this.x2,
    this.y2,
    super.color, {
    this.line = 1,
    this.dashed = false,
  });

  final double x1;
  final double y1;
  final double x2;
  final double y2;
  final double line;
  final bool dashed;
}

final class MapDot extends MapShape {
  const MapDot(this.x, this.y, this.radius, super.color);

  final double x;
  final double y;
  final double radius;
}

enum MapAlign { start, middle, end }

/// [y] is the middle of the letters.
final class MapText extends MapShape {
  const MapText(
    this.x,
    this.y,
    this.text,
    super.color, {
    this.align = MapAlign.start,
  });

  /// About how many pixels a letter of a number takes.
  static const double letter = 6.3;

  final double x;
  final double y;
  final String text;
  final MapAlign align;
}

/// The shapes of [frame]. [fade] runs from 0 to 1 while its grid comes in over
/// the one [before] it.
List<MapShape> drawMap(
  MapFrame frame,
  MapPalette palette, {
  required double width,
  required double height,
  HeatmapGrid? before,
  double fade = 1,
}) => _Drawing(
  frame,
  palette,
  MapField(frame.sight, width, height),
  before,
  fade,
).shapes;

final class _Drawing {
  _Drawing(
    this.frame,
    this.palette,
    this.field,
    HeatmapGrid? before,
    double fade,
  ) {
    shapes.add(MapFill(0, 0, field.width, field.height, palette.ground));
    if (before != null && fade < 1) {
      _cells(before, frame.grid == null ? 1 - fade : 1, numbers: false);
    }
    if (frame.grid case final HeatmapGrid grid) {
      _cells(grid, fade, numbers: true);
      if (showsRegions(grid, field.sight.pixels)) _regions();
    }
    _axes();
    _border();
    if (frame.grid case final HeatmapGrid grid) _hottest(grid);
    if (frame.lit case final HeatmapTarget lit) _ring(lit, 1);
    if (frame.picked case final HeatmapTarget picked) _ring(picked, 2);
    _spawn();
    _rulers();
  }

  /// Cells from here on have a gap between them.
  static const double _gapFrom = 9;

  static const double _leastRing = 12;

  /// Scores show as numbers from here on.
  static const double _numbersFrom = 28;

  final MapFrame frame;
  final MapPalette palette;
  final MapField field;
  final List<MapShape> shapes = <MapShape>[];

  static Color _with(Color color, double share) =>
      color.withAlpha((share * 255).round());

  void _cells(HeatmapGrid grid, double share, {required bool numbers}) {
    final double size = grid.cellSizeChunks * field.sight.pixels;
    final double west = math.max(MapField.left, field.xOf(grid.originChunkX));
    final double north = math.max(MapField.top, field.yOf(grid.originChunkZ));
    final double east = math.min(
      field.width,
      field.xOf(grid.maximumChunkX + 1),
    );
    final double south = math.min(
      field.height,
      field.yOf(grid.maximumChunkZ + 1),
    );
    if (east <= west || south <= north) return;
    shapes
      ..add(
        MapFill(
          west,
          north,
          east - west,
          south - north,
          _with(palette.empty, share),
        ),
      )
      ..add(
        MapHatch(
          west,
          north,
          east - west,
          south - north,
          _with(palette.text, share * .13),
          along: (field.xOf(0) + field.yOf(0)) % MapHatch.apart,
        ),
      );
    final double gap = size >= _gapFrom ? 1 : 0;
    final HeatmapScale? scale = HeatmapScale.of(grid);
    if (scale == null) return;
    for (final HeatmapCell cell in grid.cells) {
      final double x = field.xOf(cell.x);
      final double y = field.yOf(cell.z);
      if (x + size <= MapField.left ||
          y + size <= MapField.top ||
          x >= field.width ||
          y >= field.height) {
        continue;
      }
      final Color color = palette.colorAt(scale.levelOf(cell.score));
      if (gap > 0) {
        // The hatch must not show between two cells.
        shapes.add(MapFill(x, y, size, size, _with(palette.ground, share)));
      }
      shapes.add(MapFill(x, y, size - gap, size - gap, _with(color, share)));
      if (!numbers || size < _numbersFrom) continue;
      if (_score(cell.score, size) case final String score
          when !_underSpawn(x + size / 2, y + size / 2, score)) {
        shapes.add(
          MapText(
            x + size / 2,
            y + size / 2,
            score,
            _with(_inkOn(color), share),
            align: MapAlign.middle,
          ),
        );
      }
    }
  }

  /// A ring inside of the cell, for the ring around one belongs to a pick.
  void _hottest(HeatmapGrid grid) {
    final HeatmapScale? scale = HeatmapScale.of(grid);
    if (scale == null || scale.flat) return;
    final double size = grid.cellSizeChunks * field.sight.pixels;
    final double inset = size >= _gapFrom ? 2 : (size - _leastRing) / 2;
    shapes.add(
      MapRing(
        field.xOf(scale.hottest.x) + inset,
        field.yOf(scale.hottest.z) + inset,
        size - 1 - inset * 2,
        size - 1 - inset * 2,
        palette.text,
      ),
    );
  }

  /// Where the spawn is drawn, if it is in sight.
  late final ({double x, double y})? _spawnAt = switch (frame.spawn) {
    final MapSpot spawn
        when field.holds(field.xOf(spawn.x + .5), field.yOf(spawn.z + .5)) =>
      (x: field.xOf(spawn.x + .5), y: field.yOf(spawn.z + .5)),
    _ => null,
  };

  /// Whether the mark of the spawn or its name would cover a score at [x], [y].
  bool _underSpawn(double x, double y, String score) {
    final double half = score.length * MapText.letter / 2 + 2;
    return _meetsSpawn(x - half, x + half, y, apart: 14);
  }

  /// Whether a line of text at [y] would touch the mark of the spawn or its
  /// name.
  bool _meetsSpawn(double from, double to, double y, {double apart = 18}) {
    final ({double x, double y})? at = _spawnAt;
    return at != null &&
        (y - at.y).abs() <= apart &&
        to > at.x - 6 &&
        from < at.x + 9 + _roomFor(frame.words.spawn);
  }

  /// The most of [score] that fits into a cell of [size] pixels.
  static String? _score(double score, double size) {
    for (final String text in <String>[
      score.toStringAsFixed(1),
      score.toStringAsFixed(0),
    ]) {
      if (text.length * MapText.letter <= size - 6) return text;
    }
    return null;
  }

  /// Black or white, whichever is easier to read on [ground].
  static Color _inkOn(Color ground) {
    double part(int value) {
      final double share = value / 255;
      return share <= .04045
          ? share / 12.92
          : math.pow((share + .055) / 1.055, 2.4).toDouble();
    }

    final double light =
        .2126 * part(ground.red) +
        .7152 * part(ground.green) +
        .0722 * part(ground.blue);
    return light > .179 ? const Color(0xff16171a) : const Color(0xffffffff);
  }

  void _regions() {
    final Color color = _with(palette.text, .3);
    final int west = (field.chunkX(MapField.left) / 32).ceil() * 32;
    final int north = (field.chunkZ(MapField.top) / 32).ceil() * 32;
    for (int x = west; field.xOf(x) < field.width; x += 32) {
      if (x != 0) _column(x, color);
    }
    for (int z = north; field.yOf(z) < field.height; z += 32) {
      if (z != 0) _row(z, color);
    }
  }

  void _axes() {
    final Color color = _with(palette.text, .65);
    _column(0, color);
    _row(0, color);
  }

  void _column(num chunk, Color color, {double line = 1, bool dashed = false}) {
    final double x = field.xOf(chunk);
    if (x < MapField.left || x > field.width) return;
    shapes.add(
      MapRule(
        x,
        MapField.top,
        x,
        field.height,
        color,
        line: line,
        dashed: dashed,
      ),
    );
  }

  void _row(num chunk, Color color, {double line = 1, bool dashed = false}) {
    final double y = field.yOf(chunk);
    if (y < MapField.top || y > field.height) return;
    shapes.add(
      MapRule(
        MapField.left,
        y,
        field.width,
        y,
        color,
        line: line,
        dashed: dashed,
      ),
    );
  }

  /// Only the edges that cross the picture.
  void _border() {
    final HeatmapWorldBorder? border = frame.border;
    if (border == null || border.sizeBlocks <= 0) return;
    final double west = field.xOf(border.minimumBlockX / 16);
    final double east = field.xOf(border.maximumBlockX / 16);
    final double north = field.yOf(border.minimumBlockZ / 16);
    final double south = field.yOf(border.maximumBlockZ / 16);
    final double fromX = math.max(MapField.left, west);
    final double toX = math.min(field.width, east);
    final double fromY = math.max(MapField.top, north);
    final double toY = math.min(field.height, south);
    if (fromX >= toX || fromY >= toY) return;
    for (final double x in <double>[west, east]) {
      if (x < MapField.left || x > field.width) continue;
      shapes.add(
        MapRule(x, fromY, x, toY, palette.text, line: 2, dashed: true),
      );
    }
    for (final double y in <double>[north, south]) {
      if (y < MapField.top || y > field.height) continue;
      shapes.add(
        MapRule(fromX, y, toX, y, palette.text, line: 2, dashed: true),
      );
    }
    final String name = frame.words.border;
    final double room = _roomFor(name);
    final bool wide = toX - fromX > room + 24;
    final double middle = (fromX + toX - room) / 2;
    for (final (double x, double y) in <(double, double)>[
      if (wide && north >= MapField.top && north <= field.height)
        (middle, north),
      if (wide && south >= MapField.top && south <= field.height)
        (middle, south),
      if (west >= MapField.left && west <= field.width)
        (west + 6, (fromY + toY) / 2),
      if (east >= MapField.left && east <= field.width)
        (east - 6 - room, (fromY + toY) / 2),
    ]) {
      if (_meetsSpawn(x, x + room, y)) continue;
      _tag(x, y, name);
      return;
    }
  }

  void _spawn() {
    final ({double x, double y})? at = _spawnAt;
    if (at == null) return;
    shapes
      ..add(MapDot(at.x, at.y, 6, palette.ground))
      ..add(MapDot(at.x, at.y, 4, palette.text));
    _tag(at.x + 9, at.y, frame.words.spawn);
  }

  static double _roomFor(String text) => text.length * MapText.letter + 8;

  /// A name on a ground of its own.
  void _tag(double x, double y, String text) {
    if (text.isEmpty) return;
    shapes
      ..add(MapFill(x, y - 8, _roomFor(text), 16, _with(palette.ground, .88)))
      ..add(MapText(x + 4, y, text, palette.text));
  }

  void _ring(HeatmapTarget cell, double line) {
    final double size = math.max(4, cell.sizeChunks * field.sight.pixels);
    final double x = field.xOf(cell.originChunkX);
    final double y = field.yOf(cell.originChunkZ);
    if (line > 1) {
      // The ground around it keeps the ring apart from dark cells.
      shapes.add(
        MapRing(x - 2, y - 2, size + 3, size + 3, palette.ground, line: 1.5),
      );
    }
    shapes.add(MapRing(x, y, size - 1, size - 1, palette.text, line: line));
  }

  void _rulers() {
    final Color line = _with(palette.text, .2);
    final Color number = _with(palette.text, .75);
    shapes
      ..add(MapFill(0, 0, field.width, MapField.top, palette.ground))
      ..add(MapFill(0, 0, MapField.left, field.height, palette.ground))
      ..add(
        MapRule(MapField.left, MapField.top, field.width, MapField.top, line),
      )
      ..add(
        MapRule(MapField.left, MapField.top, MapField.left, field.height, line),
      );
    final double widest =
        math.max(
          _long(field.chunkX(MapField.left)),
          _long(field.chunkX(field.width)),
        ) *
        MapText.letter;
    final int step = rulerStep(field.sight.pixels, math.max(56, widest + 16));
    for (
      int x = (field.chunkX(MapField.left) / step).ceil() * step;
      field.xOf(x) < field.width;
      x += step
    ) {
      final double at = field.xOf(x);
      final String text = '$x';
      shapes.add(MapRule(at, MapField.top - 5, at, MapField.top, number));
      if (at + 3 + text.length * MapText.letter <= field.width) {
        shapes.add(MapText(at + 3, MapField.top / 2, text, number));
      }
    }
    for (
      int z = (field.chunkZ(MapField.top) / step).ceil() * step;
      field.yOf(z) < field.height - 12;
      z += step
    ) {
      final double at = field.yOf(z);
      shapes
        ..add(MapRule(MapField.left - 5, at, MapField.left, at, number))
        ..add(
          MapText(
            MapField.left - 7,
            math.max(at, MapField.top + 7),
            '$z',
            number,
            align: MapAlign.end,
          ),
        );
    }
  }

  static int _long(double chunk) => '${chunk.round()}'.length;
}
