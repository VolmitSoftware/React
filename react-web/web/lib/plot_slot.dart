import 'dart:js_interop';

import 'package:arcane_ui/arcane_ui.dart' show Color;
import 'package:arcane_ui_jaspr/arcane_ui_jaspr.dart' show KeptNode;
import 'package:jaspr/dom.dart' as dom;
import 'package:jaspr/jaspr.dart';
import 'package:react_web/plot/plot.dart';
import 'package:web/web.dart' as web;

import 'pointer_spot.dart';

const String _svg = 'http://www.w3.org/2000/svg';

/// Draws a [Plot] as one picture that changes in place: a live chart gets new
/// shapes every second, and its nodes stay.
class PlotSlot extends StatefulComponent {
  const PlotSlot(this.plot, {super.key});

  final Plot plot;

  @override
  State<PlotSlot> createState() => _PlotSlotState();
}

class _PlotSlotState extends State<PlotSlot> {
  final GlobalNodeKey<web.HTMLElement> _place =
      GlobalNodeKey<web.HTMLElement>();
  late final web.Element _picture = web.document.createElementNS(_svg, 'svg')
    ..setAttribute('width', '100%')
    ..setAttribute('height', '100%')
    ..setAttribute('style', 'display:block;overflow:visible');
  web.ResizeObserver? _sizes;
  final List<_Drawn> _drawn = <_Drawn>[];
  double _width = 0;
  Object? _version;
  double _drawnWidth = -1;

  void _begin(web.Element _) {
    final web.HTMLElement box = _place.currentNode!;
    _sizes = web.ResizeObserver(
      ((
        JSArray<web.ResizeObserverEntry> _,
        web.ResizeObserver _,
      ) => _measure()).toJS,
    )..observe(box);
    if (component.plot.onPoint != null) _follow(box);
    _measure();
  }

  void _follow(web.HTMLElement box) {
    void point(web.PointerEvent event) => component.plot.onPoint?.call(
      PointerSpot(event).clientX - box.getBoundingClientRect().left,
      _width,
    );
    const web.EventStreamProvider<web.PointerEvent>('pointerdown')
        .forTarget(box)
        .listen((web.PointerEvent event) {
          // A finger keeps the chart until it lifts, also beside it.
          if (event.pointerType != 'mouse') {
            box.setPointerCapture(event.pointerId);
          }
          point(event);
        });
    const web.EventStreamProvider<web.PointerEvent>('pointermove')
        .forTarget(box)
        .listen(point);
    for (final String end in const <String>['pointerleave', 'pointercancel']) {
      web.EventStreamProvider<web.PointerEvent>(end)
          .forTarget(box)
          .listen((_) => component.plot.onLeave?.call());
    }
  }

  void _measure() {
    _width = _place.currentNode?.clientWidth.toDouble() ?? 0;
    _draw();
  }

  void _draw() {
    if (_width <= 0) return;
    final Plot plot = component.plot;
    if (_drawnWidth == _width && _version == plot.version) return;
    _drawnWidth = _width;
    _version = plot.version;
    int count = 0;
    for (final PlotShape shape in plot.draw(_width)) {
      final (String tag, Map<String, String> values, String? text) = _node(
        shape,
      );
      if (count == _drawn.length) {
        _drawn.add(_Drawn(tag));
        _picture.append(_drawn.last.node);
      } else if (_drawn[count].tag != tag) {
        final _Drawn other = _Drawn(tag);
        _drawn[count].node.replaceWith(other.node);
        _drawn[count] = other;
      }
      _drawn[count++].set(values, text);
    }
    while (_drawn.length > count) {
      _drawn.removeLast().node.remove();
    }
  }

  @override
  void didUpdateComponent(PlotSlot oldComponent) {
    super.didUpdateComponent(oldComponent);
    _draw();
  }

  @override
  void dispose() {
    _sizes?.disconnect();
    super.dispose();
  }

  @override
  Component build(BuildContext context) => dom.div(
    key: _place,
    id: component.plot.id,
    attributes: <String, String>{
      'aria-hidden': 'true',
      'style': <String>[
        'height:${_number(component.plot.height)}px',
        switch (component.plot.width) {
          final double width => 'width:${_number(width)}px',
          null => 'width:100%',
        },
        'flex:none;direction:ltr',
        if (component.plot.onPoint != null) 'touch-action:pan-y',
      ].join(';'),
    },
    <Component>[KeptNode(() => _picture, onShown: _begin)],
  );
}

/// One node of the picture with what it was given, so that only what differs
/// is written.
final class _Drawn {
  _Drawn(this.tag) : node = web.document.createElementNS(_svg, tag);

  final String tag;
  final web.Element node;
  Map<String, String> _values = const <String, String>{};
  String? _text;

  void set(Map<String, String> values, String? text) {
    for (final MapEntry<String, String> value in values.entries) {
      if (_values[value.key] != value.value) {
        node.setAttribute(value.key, value.value);
      }
    }
    for (final String name in _values.keys) {
      if (!values.containsKey(name)) node.removeAttribute(name);
    }
    _values = values;
    if (text != _text) {
      node.textContent = text ?? '';
      _text = text;
    }
  }
}

(String, Map<String, String>, String?) _node(PlotShape shape) =>
    switch (shape) {
      PlotLine() => (
        'path',
        <String, String>{
          'd': _path(shape.points),
          'fill': 'none',
          'stroke': _css(shape.color),
          'stroke-width': _number(shape.width),
          'stroke-linejoin': 'round',
          'stroke-linecap': 'round',
          if (shape.dashed) 'stroke-dasharray': '5 4',
        },
        null,
      ),
      PlotArea() => (
        'path',
        <String, String>{
          'd':
              '${_path(shape.above)}'
              '${_path(_backwards(shape.below), joins: true)}Z',
          'fill': _css(shape.color),
          'stroke': 'none',
        },
        null,
      ),
      PlotRule() => (
        'line',
        <String, String>{
          'x1': _number(shape.x1),
          'y1': _number(shape.y1),
          'x2': _number(shape.x2),
          'y2': _number(shape.y2),
          'stroke': _css(shape.color),
          'stroke-width': '1',
          'shape-rendering': 'crispEdges',
          if (shape.dashed) 'stroke-dasharray': '5 4',
        },
        null,
      ),
      PlotDot() => (
        'circle',
        <String, String>{
          'cx': _number(shape.x),
          'cy': _number(shape.y),
          'r': _number(shape.radius),
          'fill': _css(shape.color),
          if (shape.ring case final Color ring) ...<String, String>{
            'stroke': _css(ring),
            'stroke-width': '2',
          },
        },
        null,
      ),
      PlotText() => (
        'text',
        <String, String>{
          'x': _number(shape.x),
          'y': _number(shape.y),
          'fill': _css(shape.color),
          'font-size': '11',
          'text-anchor': shape.align.name,
          'dominant-baseline': 'central',
          'style': 'font-variant-numeric:tabular-nums',
          if (shape.ring case final Color ring) ...<String, String>{
            'stroke': _css(ring),
            'stroke-width': '4',
            'stroke-linejoin': 'round',
            'paint-order': 'stroke',
          },
        },
        shape.text,
      ),
    };

String _path(List<double> points, {bool joins = false}) {
  final StringBuffer path = StringBuffer();
  for (int index = 0; index + 1 < points.length; index += 2) {
    path
      ..write(index == 0 && !joins ? 'M' : 'L')
      ..write(_number(points[index]))
      ..write(' ')
      ..write(_number(points[index + 1]));
  }
  return path.toString();
}

List<double> _backwards(List<double> points) => <double>[
  for (int index = points.length - 2; index >= 0; index -= 2) ...<double>[
    points[index],
    points[index + 1],
  ],
];

/// A tenth of a pixel is enough, and keeps the paths short.
String _number(double value) {
  final double rounded = (value * 10).roundToDouble() / 10;
  return rounded == rounded.roundToDouble()
      ? '${rounded.toInt()}'
      : rounded.toStringAsFixed(1);
}

String _css(Color color) =>
    'rgba(${color.red},${color.green},${color.blue},${color.alpha / 255})';
