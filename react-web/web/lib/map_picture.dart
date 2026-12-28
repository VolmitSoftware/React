import 'dart:async';
import 'dart:js_interop';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:arcane_ui/arcane_ui.dart' show Color;
import 'package:react_web/model/heatmap.dart';
import 'package:react_web/plot/palette.dart';
import 'package:web/web.dart' as web;

const int _padding = 12;
const int _header = 36;

/// [grid] as a PNG under a line with [title]. Null when the browser cannot
/// make one.
Future<Uint8List?> mapPicture(
  HeatmapGrid grid,
  MapPalette palette,
  String title,
) async {
  final int columns = math.max(1, grid.columns);
  final int rows = math.max(1, grid.rows);
  final int cell = (768 / math.max(columns, rows)).floor().clamp(4, 48);
  final int filled = cell > 6 ? cell - 1 : cell;
  final web.HTMLCanvasElement canvas = web.HTMLCanvasElement()
    ..width = columns * cell + _padding * 2
    ..height = rows * cell + _padding * 2 + _header;
  final web.CanvasRenderingContext2D? context =
      canvas.getContext('2d') as web.CanvasRenderingContext2D?;
  if (context == null) return null;
  void fill(int column, int row, Color color) => context
    ..fillStyle = _css(color).toJS
    ..fillRect(
      _padding + column * cell,
      _padding + _header + row * cell,
      filled,
      filled,
    );
  context
    ..fillStyle = _css(palette.ground).toJS
    ..fillRect(0, 0, canvas.width, canvas.height)
    ..fillStyle = _css(palette.text).toJS
    ..font = '14px system-ui, sans-serif'
    ..fillText(title, _padding, _padding + 14);
  for (int row = 0; row < rows; row++) {
    for (int column = 0; column < columns; column++) {
      fill(column, row, palette.empty);
    }
  }
  final HeatmapScale? scale = HeatmapScale.of(grid);
  for (final HeatmapCell each in grid.cells) {
    final int column = (each.x - grid.originChunkX) ~/ grid.cellSizeChunks;
    final int row = (each.z - grid.originChunkZ) ~/ grid.cellSizeChunks;
    if (column < 0 || row < 0 || column >= columns || row >= rows) continue;
    fill(column, row, palette.colorAt(scale!.levelOf(each.score)));
  }
  final Completer<web.Blob?> picture = Completer<web.Blob?>();
  canvas.toBlob(((web.Blob? blob) => picture.complete(blob)).toJS, 'image/png');
  final web.Blob? png = await picture.future;
  return png == null
      ? null
      : (await png.arrayBuffer().toDart).toDart.asUint8List();
}

String _css(Color color) => 'rgb(${color.red}, ${color.green}, ${color.blue})';
