import '../../model/heatmap.dart';
import '../../state/notifier.dart';
import 'map_drawing.dart' show MapField;
import 'map_viewport.dart';

/// A map on screen: what part of the world shows, the cells on it, and the
/// picked one. It is the same for a live map and for a saved grid.
final class MapPlane extends Notifier {
  MapViewport? _view;
  double _width = 0;
  double _height = 0;
  HeatmapGrid? _grid;
  Map<(int, int), HeatmapCell> _cells = const <(int, int), HeatmapCell>{};
  MapSpot? _picked;
  MapSpot? _hovered;

  /// Null until it is known where the map starts.
  MapViewport? get view => _view;
  HeatmapGrid? get grid => _grid;

  bool get measured => _width > 0 && _height > 0;
  double get _edge => MapField.edgeOf(_width, _height);

  MapSight? get sight => measured ? _view?.sight(_edge) : null;

  MapSpot? get spawn => switch (_grid) {
    final HeatmapGrid grid => (x: grid.spawnChunkX, z: grid.spawnChunkZ),
    null => null,
  };

  HeatmapWorldBorder? get border => switch (_grid?.worldBorder) {
    final HeatmapWorldBorder border when border.sizeBlocks > 0 => border,
    _ => null,
  };

  /// The picked cell, null while there is none.
  HeatmapTarget? get picked => _around(_picked);

  /// The cell under the pointer.
  HeatmapTarget? get hovered => _around(_hovered);

  /// Null for a cell without samples.
  HeatmapCell? cellOf(HeatmapTarget target) =>
      _cells[(target.originChunkX, target.originChunkZ)];

  HeatmapTarget? _around(MapSpot? chunk) => switch ((_grid, chunk)) {
    (final HeatmapGrid grid, final MapSpot chunk) => cellAround(grid, chunk),
    _ => null,
  };

  /// What to ask a server for. Null until there is a view.
  MapQuery? query(String map) => measured
      ? _view?.query(
          map,
          width: _width - MapField.left,
          height: _height - MapField.top,
        )
      : _view?.query(map);

  void measure(double width, double height) {
    if (width <= 0 || height <= 0) return;
    if (width == _width && height == _height) return;
    _width = width;
    _height = height;
    notifyListeners();
  }

  void show(MapViewport view) {
    if (view == _view) return;
    _view = view;
    notifyListeners();
  }

  /// Puts [grid] under the view. A picked cell that it does not hold is given
  /// up.
  void take(HeatmapGrid? grid) {
    if (identical(grid, _grid)) return;
    _grid = grid;
    _cells = grid?.indexCells() ?? const <(int, int), HeatmapCell>{};
    if (grid != null && picked == null) _picked = null;
    notifyListeners();
  }

  void moveTo(MapSight sight) {
    if (_view case final MapViewport view) show(view.seenFrom(sight, _edge));
  }

  /// By half of what shows, to the east for 1 and the south for 1.
  void pan(int columns, int rows) {
    if (_view case final MapViewport view) {
      show(
        view.movedTo(
          x: view.x + columns * (view.radius + .5),
          z: view.z + rows * (view.radius + .5),
        ),
      );
    }
  }

  void zoom(double factor) {
    if (_view case final MapViewport view) show(view.zoomed(factor));
  }

  void goToSpawn() {
    if ((_view, spawn) case (final MapViewport view, final MapSpot spawn)) {
      show(MapViewport.around(view.world, spawn, view.radius));
    }
  }

  void showBorder() {
    if ((_view, border) case (
      final MapViewport view,
      final HeatmapWorldBorder border,
    )) {
      show(MapViewport.of(view.world, border));
    }
  }

  void hover(MapSpot? chunk) {
    if (chunk == _hovered) return;
    final HeatmapTarget? before = hovered;
    _hovered = chunk;
    if (hovered != before) notifyListeners();
  }

  void pick(MapSpot chunk) {
    if (chunk == _picked) return;
    _picked = chunk;
    notifyListeners();
  }

  /// Picks the next cell, and moves the view along when it is outside.
  void step(int columns, int rows) {
    final HeatmapGrid? grid = _grid;
    final MapViewport? view = _view;
    if (grid == null || view == null || grid.columns == 0 || grid.rows == 0) {
      return;
    }
    final MapSpot next = stepInGrid(
      grid,
      _picked,
      view.center,
      columns: columns,
      rows: rows,
    );
    _picked = next;
    if (sight case final MapSight sight) {
      final MapField field = MapField(sight, _width, _height);
      final double size = grid.cellSizeChunks * sight.pixels;
      double away(double at, double from, double to) => at < from
          ? at - from
          : at + size > to
          ? at + size - to
          : 0;
      final double byX = away(field.xOf(next.x), MapField.left, _width);
      final double byY = away(field.yOf(next.z), MapField.top, _height);
      if (byX != 0 || byY != 0) {
        _view = view.movedTo(
          x: view.x + byX / sight.pixels,
          z: view.z + byY / sight.pixels,
        );
      }
    }
    notifyListeners();
  }
}
