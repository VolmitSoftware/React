import 'dart:async';
import 'dart:js_interop';
import 'dart:math' as math;

import 'package:arcane_ui/arcane_ui.dart' show Color;
import 'package:arcane_ui_jaspr/arcane_ui_jaspr.dart' show KeptNode;
import 'package:jaspr/jaspr.dart';
import 'package:react_web/model/heatmap.dart';
import 'package:react_web/screens/map/map_drawing.dart';
import 'package:react_web/screens/map/map_surface.dart';
import 'package:web/web.dart' as web;

import 'pointer_spot.dart';

/// Paints the map on a canvas and follows the hand on it.
class MapSlot extends StatefulComponent {
  const MapSlot(this.surface, {super.key});

  final MapSurface surface;

  @override
  State<MapSlot> createState() => _MapSlotState();
}

class _MapSlotState extends State<MapSlot> {
  /// A press that moves less than this is a click.
  static const double _slack = 5;

  /// How much a wheel turns for one step.
  static const double _notch = 100;

  final Map<int, (double, double)> _down = <int, (double, double)>{};

  late final web.HTMLCanvasElement _canvas = web.HTMLCanvasElement()
    ..setAttribute('aria-hidden', 'true')
    ..setAttribute(
      'style',
      'display:block;width:100%;height:100%;cursor:grab;'
          'touch-action:none;user-select:none',
    );
  web.CanvasRenderingContext2D? _brush;
  web.ResizeObserver? _sizes;
  StreamSubscription<web.Event>? _screen;
  String _font = 'sans-serif';
  double _width = 0;
  double _height = 0;
  bool _due = false;

  /// What the hand has made of it, until the app says otherwise.
  late MapSight _sight = component.surface.frame.sight;

  HeatmapGrid? _before;
  double _fadeStart = 0;
  double _fadeTime = 0;

  bool _dragged = false;
  double _wheel = 0;
  double _wheelAt = 0;

  void _begin(web.Element _) {
    _brush = _canvas.getContext('2d') as web.CanvasRenderingContext2D?;
    _font = web.window.getComputedStyle(_canvas).fontFamily;
    _sizes = web.ResizeObserver(
      ((
        JSArray<web.ResizeObserverEntry> _,
        web.ResizeObserver _,
      ) => _measure()).toJS,
    )..observe(_canvas);
    _follow();
    _followScreen();
    _measure();
  }

  /// A window that goes to a finer screen keeps its size and gets more dots.
  void _followScreen() {
    _screen = const web.EventStreamProvider<web.Event>('change')
        .forTarget(
          web.window.matchMedia(
            '(resolution: ${web.window.devicePixelRatio}dppx)',
          ),
        )
        .listen((_) {
          unawaited(_screen?.cancel());
          _followScreen();
          _measure();
        });
  }

  void _measure() {
    _width = _canvas.clientWidth.toDouble();
    _height = _canvas.clientHeight.toDouble();
    final double dots = web.window.devicePixelRatio;
    final int wide = (_width * dots).round();
    final int high = (_height * dots).round();
    if (_canvas.width != wide) _canvas.width = wide;
    if (_canvas.height != high) _canvas.height = high;
    // A canvas is empty after it got another size.
    _paint();
  }

  void _follow() {
    void on<E extends web.Event>(String type, void Function(E event) run) =>
        web.EventStreamProvider<E>(type).forTarget(_canvas).listen(run);
    on<web.PointerEvent>('pointerdown', _press);
    on<web.PointerEvent>('pointermove', _move);
    on<web.PointerEvent>('pointerup', _release);
    on<web.PointerEvent>('pointercancel', _release);
    on<web.PointerEvent>(
      'pointerleave',
      (_) => component.surface.onHover(null),
    );
    on<web.WheelEvent>('wheel', _turn);
  }

  MapField get _field => MapField(_sight, _width, _height);

  (double, double) _at(web.MouseEvent event) {
    final web.DOMRect place = _canvas.getBoundingClientRect();
    final PointerSpot spot = PointerSpot(event);
    return (spot.clientX - place.left, spot.clientY - place.top);
  }

  void _press(web.PointerEvent event) {
    if (event.pointerType == 'mouse' && event.button != 0) return;
    _canvas.setPointerCapture(event.pointerId);
    if (_down.isEmpty) _dragged = false;
    _down[event.pointerId] = _at(event);
    if (_down.length > 1) _dragged = true;
  }

  void _move(web.PointerEvent event) {
    final (double, double) to = _at(event);
    final (double, double)? from = _down[event.pointerId];
    if (from == null) {
      if (event.pointerType == 'mouse') {
        component.surface.onHover(_field.spotAt(to.$1, to.$2));
      }
      return;
    }
    if (!_dragged) {
      if (_distance(from, to) < _slack) return;
      _dragged = true;
      _canvas.style.cursor = 'grabbing';
      component.surface.onHover(null);
    }
    final (double, double)? other = <(double, double)?>[
      for (final MapEntry<int, (double, double)> each in _down.entries)
        if (each.key != event.pointerId) each.value,
    ].firstOrNull;
    _down[event.pointerId] = to;
    if (other == null) {
      _put(_field.dragged(to.$1 - from.$1, to.$2 - from.$2));
      return;
    }
    final (double, double) before = _middle(from, other);
    final (double, double) after = _middle(to, other);
    _sight = _field.dragged(after.$1 - before.$1, after.$2 - before.$2);
    final double wide = _distance(from, other);
    _put(
      _field.zoomedAt(
        after.$1,
        after.$2,
        wide < 1 ? 1 : _distance(to, other) / wide,
      ),
    );
  }

  void _release(web.PointerEvent event) {
    final (double, double)? from = _down.remove(event.pointerId);
    if (from == null || _down.isNotEmpty) return;
    _canvas.style.cursor = 'grab';
    if (_dragged || event.type != 'pointerup') return;
    final MapSpot? spot = _field.spotAt(from.$1, from.$2);
    if (spot != null) component.surface.onPick(spot);
  }

  void _turn(web.WheelEvent event) {
    event.preventDefault();
    final (double x, double y) = _at(event);
    final double turned =
        event.deltaY *
        switch (event.deltaMode) {
          web.WheelEvent.DOM_DELTA_LINE => 33,
          web.WheelEvent.DOM_DELTA_PAGE => 400,
          _ => 1,
        };
    // Two fingers on a trackpad arrive as a wheel with Ctrl held.
    if (event.ctrlKey) {
      _put(_field.zoomedAt(x, y, math.exp(-turned / _notch)));
      return;
    }
    if (event.timeStamp - _wheelAt > 200) _wheel = 0;
    _wheelAt = event.timeStamp;
    _wheel += turned;
    final int steps = (_wheel / _notch).truncate();
    if (steps == 0) return;
    _wheel -= steps * _notch;
    _put(_field.zoomedAt(x, y, math.pow(2, -steps).toDouble()));
  }

  static double _distance((double, double) a, (double, double) b) =>
      math.sqrt(math.pow(a.$1 - b.$1, 2) + math.pow(a.$2 - b.$2, 2));

  static (double, double) _middle((double, double) a, (double, double) b) =>
      ((a.$1 + b.$1) / 2, (a.$2 + b.$2) / 2);

  void _put(MapSight sight) {
    _sight = sight;
    _schedule();
    component.surface.onMove(sight);
  }

  @override
  void didUpdateComponent(MapSlot oldComponent) {
    super.didUpdateComponent(oldComponent);
    final MapFrame before = oldComponent.surface.frame;
    final MapFrame now = component.surface.frame;
    _sight = now.sight;
    if (!identical(before.grid, now.grid)) {
      final bool still = web.window
          .matchMedia('(prefers-reduced-motion: reduce)')
          .matches;
      _before = before.grid;
      _fadeStart = web.window.performance.now();
      _fadeTime = still
          ? 0
          : before.grid?.id == now.grid?.id &&
                before.grid?.world == now.grid?.world
          ? 120
          : 160;
    }
    _schedule();
  }

  void _schedule() {
    if (_due) return;
    _due = true;
    web.window.requestAnimationFrame(
      ((JSNumber _) {
        _due = false;
        if (mounted) _paint();
      }).toJS,
    );
  }

  void _paint() {
    final web.CanvasRenderingContext2D? brush = _brush;
    if (brush == null || _width <= 0 || _height <= 0) return;
    final MapFrame frame = component.surface.frame;
    final double past = web.window.performance.now() - _fadeStart;
    final double fade = _fadeTime <= 0 ? 1 : (past / _fadeTime).clamp(0, 1);
    final double dots = _canvas.width / _width;
    brush
      ..setTransform(dots.toJS, 0, 0, _canvas.height / _height, 0, 0)
      ..font = '11px $_font'
      ..direction = 'ltr'
      ..textBaseline = 'middle';
    final _Brush hand = _Brush(brush, dots);
    for (final MapShape shape in drawMap(
      MapFrame(
        sight: _sight,
        grid: frame.grid,
        border: frame.border,
        picked: frame.picked,
        lit: _down.isEmpty ? frame.lit : null,
        spawn: frame.spawn,
        words: frame.words,
      ),
      component.surface.palette,
      width: _width,
      height: _height,
      before: _before,
      fade: fade,
    )) {
      hand.draw(shape);
    }
    if (fade < 1) {
      _schedule();
    } else {
      _before = null;
    }
  }

  @override
  void dispose() {
    _sizes?.disconnect();
    unawaited(_screen?.cancel());
    super.dispose();
  }

  @override
  Component build(BuildContext context) =>
      KeptNode(() => _canvas, onShown: _begin);
}

/// Puts shapes on a canvas, with straight edges on whole dots of the screen.
final class _Brush {
  _Brush(this._brush, this._dots);

  final web.CanvasRenderingContext2D _brush;
  final double _dots;

  double _snap(double value) => (value * _dots).roundToDouble() / _dots;

  void draw(MapShape shape) {
    final JSString color = _css(shape.color).toJS;
    switch (shape) {
      case MapFill():
        final double x = _snap(shape.x);
        final double y = _snap(shape.y);
        _brush
          ..fillStyle = color
          ..fillRect(
            x,
            y,
            _snap(shape.x + shape.width) - x,
            _snap(shape.y + shape.height) - y,
          );
      case MapHatch():
        _hatch(shape, color);
      case MapRing():
        final double x = _snap(shape.x) + shape.line / 2;
        final double y = _snap(shape.y) + shape.line / 2;
        _brush
          ..strokeStyle = color
          ..lineWidth = shape.line
          ..strokeRect(
            x,
            y,
            _snap(shape.x + shape.width) - x,
            _snap(shape.y + shape.height) - y,
          );
      case MapRule():
        final double half = shape.line / 2;
        final bool upright = shape.x1 == shape.x2;
        _brush
          ..strokeStyle = color
          ..lineWidth = shape.line
          ..setLineDash(
            <JSNumber>[
              if (shape.dashed) ...<JSNumber>[6.toJS, 4.toJS],
            ].toJS,
          )
          ..beginPath()
          ..moveTo(
            upright ? _snap(shape.x1) + half : shape.x1,
            upright ? shape.y1 : _snap(shape.y1) + half,
          )
          ..lineTo(
            upright ? _snap(shape.x2) + half : shape.x2,
            upright ? shape.y2 : _snap(shape.y2) + half,
          )
          ..stroke()
          ..setLineDash(<JSNumber>[].toJS);
      case MapDot():
        _brush
          ..fillStyle = color
          ..beginPath()
          ..arc(shape.x, shape.y, shape.radius, 0, math.pi * 2)
          ..fill();
      case MapText():
        _brush
          ..fillStyle = color
          ..textAlign = switch (shape.align) {
            MapAlign.start => 'left',
            MapAlign.middle => 'center',
            MapAlign.end => 'right',
          }
          ..fillText(shape.text, shape.x, shape.y);
    }
  }

  void _hatch(MapHatch shape, JSString color) {
    final double right = shape.x + shape.width;
    final double bottom = shape.y + shape.height;
    _brush
      ..save()
      ..beginPath()
      ..rect(shape.x, shape.y, shape.width, shape.height)
      ..clip()
      ..strokeStyle = color
      ..lineWidth = 1
      ..beginPath();
    double at =
        ((shape.x + shape.y - shape.along) / MapHatch.apart).floor() *
            MapHatch.apart +
        shape.along;
    for (; at < right + bottom; at += MapHatch.apart) {
      _brush
        ..moveTo(at - shape.y, shape.y)
        ..lineTo(at - bottom, bottom);
    }
    _brush
      ..stroke()
      ..restore();
  }

  static String _css(Color color) =>
      'rgba(${color.red},${color.green},${color.blue},${color.alpha / 255})';
}
