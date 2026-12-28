/// What a time chart shows, worked out without a widget.
library;

import 'dart:math' as math;

import 'package:arcane_ui/arcane_ui.dart' show Color;

import '../model/reading.dart';
import '../model/series_view.dart';
import 'chart_scale.dart';
import 'chart_timeline.dart';
import 'plot.dart';

/// The room around the lines, in pixels.
abstract final class ChartRoom {
  static const double top = 8;
  static const double end = 10;

  /// For the times.
  static const double under = 20;

  /// For the value labels at the left.
  static double startOf(Iterable<String> labels) {
    int longest = 1;
    for (final String label in labels) {
      longest = math.max(longest, label.length);
    }
    return longest * 6.6 + 12;
  }
}

/// The inks of a chart. [lines] has one for each line of averages.
final class ChartInks {
  const ChartInks({
    required this.text,
    required this.grid,
    required this.ground,
    required this.limit,
    required this.read,
    required this.lines,
  });

  final Color text;
  final Color grid;
  final Color ground;
  final Color limit;
  final Color read;
  final List<Color> lines;
}

/// A series on its scale.
final class ChartView {
  ChartView._(this.series, this.unit, this.limit, this.scale)
    : timeline = ChartTimeline.fromTimestamps(series.times),
      left = ChartRoom.startOf(scale.ticks.map(scale.label));

  /// Keeps the scale of [before] as long as every value fits into it and
  /// fills at least half of it, so that a live chart does not breathe.
  factory ChartView.of(
    SeriesView series, {
    required ChartUnit unit,
    double? limit,
    ChartView? before,
  }) {
    double? low;
    double? high;
    for (final SeriesLine line in series.lines) {
      for (final double value in line.values) {
        if (!value.isFinite) continue;
        final double shown = value / unit.per;
        low = low == null ? shown : math.min(low, shown);
        high = high == null ? shown : math.max(high, shown);
      }
    }
    final double? border = limit == null ? null : limit / unit.per;
    // Far from the values the limit would press them flat.
    final bool near =
        border != null &&
        low != null &&
        high != null &&
        border <= high * 2.5 &&
        border >= low / 2.5;
    final ChartScale next = chartScale(<double>[
      ?low,
      ?high,
      if (near) border,
    ], most: unit.text == '%' ? 100 : null);
    final ChartScale? old = before != null && before.unit == unit
        ? before.scale
        : null;
    final bool keeps =
        old != null &&
        low != null &&
        old.min <= next.min &&
        old.max >= next.max &&
        next.max - next.min >= (old.max - old.min) / 2;
    return ChartView._(series, unit, near ? border : null, keeps ? old : next);
  }

  final SeriesView series;
  final ChartUnit unit;

  /// In the shown unit; null where it is too far from the values.
  final double? limit;
  final ChartScale scale;
  final ChartTimeline timeline;

  /// Where the lines begin.
  final double left;

  double _x(int index, double width) =>
      left + timeline.positions[index] * (width - left - ChartRoom.end);

  double _y(double shown, double height) =>
      ChartRoom.top +
      (1 - scale.fraction(shown)) * (height - ChartRoom.top - ChartRoom.under);

  /// The sample nearest to [x].
  int? sampleAt(double x, double width) {
    final List<double> places = timeline.positions;
    if (places.isEmpty) return null;
    final double share = (x - left) / (width - left - ChartRoom.end);
    int low = 0;
    int high = places.length - 1;
    while (low < high) {
      final int middle = (low + high) ~/ 2;
      places[middle] < share ? low = middle + 1 : high = middle;
    }
    return low > 0 && share - places[low - 1] < places[low] - share
        ? low - 1
        : low;
  }

  /// The first sample that is not before [time], or null once that time has
  /// left the chart at its start.
  int? sampleOf(DateTime time) {
    final List<DateTime> times = series.times;
    if (times.isEmpty || time.isBefore(times.first)) return null;
    int low = 0;
    int high = times.length - 1;
    while (low < high) {
      final int middle = (low + high) ~/ 2;
      times[middle].isBefore(time) ? low = middle + 1 : high = middle;
    }
    return low;
  }

  /// Where [time] stands between the first sample at 0 and the last one at 1,
  /// or null outside of them.
  double? placeOf(DateTime time) {
    if (series.times.length < 2) return null;
    final int first = series.times.first.millisecondsSinceEpoch;
    final int span = series.times.last.millisecondsSinceEpoch - first;
    if (span <= 0) return null;
    final double place = (time.millisecondsSinceEpoch - first) / span;
    return place < 0 || place > 1 ? null : place;
  }

  /// A stored [value] in the unit of the chart, with one digit more than the
  /// round values of the axis.
  String write(double value) {
    final double shown = value / unit.per;
    return unit.write(
      shown,
      shown.abs() >= 1000 ? 0 : math.min(scale.decimals + 1, 3),
    );
  }

  /// Everything but the place of the reader. The lines with a colour in
  /// [dashed] are broken.
  List<PlotShape> draw(
    double width,
    double height,
    ChartInks inks, {
    Set<int> dashed = const <int>{},
    String? limitText,
  }) {
    final double right = width - ChartRoom.end;
    final List<PlotShape> shapes = <PlotShape>[
      for (final double tick in scale.ticks) ...<PlotShape>[
        PlotRule(
          left,
          _y(tick, height),
          right,
          _y(tick, height),
          color: inks.grid,
        ),
        PlotText(
          left - 6,
          _y(tick, height),
          scale.label(tick),
          color: inks.text,
          align: PlotAlign.end,
        ),
      ],
    ];
    if (series.times.isEmpty) return shapes;
    _drawTimes(shapes, width, height - ChartRoom.under + 12, inks.text);
    final List<double>? lowest = _boundOf(SeriesBound.lowest);
    final List<double>? highest = _boundOf(SeriesBound.highest);
    if (lowest != null && highest != null) {
      for (final (int from, int to) in _runs()) {
        shapes.add(
          PlotArea(
            _points(highest, from, to, width, height),
            _points(lowest, from, to, width, height),
            color: inks.lines.first.withOpacity(.16),
          ),
        );
      }
    }
    int place = 0;
    for (final SeriesLine line in series.lines) {
      if (line.bound != SeriesBound.average) continue;
      final Color color = inks.lines[place];
      for (final (int from, int to) in _runs()) {
        final List<double> points = _points(
          line.values,
          from,
          to,
          width,
          height,
        );
        shapes.add(
          // One sample between two gaps has no length.
          to - from == 1
              ? PlotDot(points[0], points[1], radius: 1.5, color: color)
              : PlotLine(
                  points,
                  color: color,
                  width: 2,
                  dashed: dashed.contains(place),
                ),
        );
      }
      place++;
    }
    if (limit case final double limit) {
      final double y = _y(limit, height);
      shapes.add(PlotRule(left, y, right, y, color: inks.limit, dashed: true));
      if (limitText != null) {
        shapes.add(
          PlotText(
            right,
            _besideLimit(y, width, height),
            limitText,
            color: inks.limit,
            align: PlotAlign.end,
            ring: inks.ground,
          ),
        );
      }
    }
    return shapes;
  }

  /// Where the word stands: over the rule, or under it when the lines run
  /// there and leave more room below.
  double _besideLimit(double y, double width, double height) {
    final double above = y - 8;
    final double below = y + 9;
    if (above < ChartRoom.top + 6) return below;
    if (below > height - ChartRoom.under - 6) return above;
    final double from = width - ChartRoom.end - _limitRoom;
    double overIt = double.infinity;
    double underIt = double.infinity;
    for (final SeriesLine line in series.lines) {
      for (final (int index, double value) in line.values.indexed) {
        if (!value.isFinite || _x(index, width) < from) continue;
        final double at = _y(value / unit.per, height);
        overIt = math.min(overIt, (at - above).abs());
        underIt = math.min(underIt, (at - below).abs());
      }
    }
    return overIt < _clear && underIt > overIt ? below : above;
  }

  /// About as wide as "limit 1,000 ms".
  static const double _limitRoom = 84;

  /// From the middle of the word to a line that does not touch it.
  static const double _clear = 10;

  void _drawTimes(List<PlotShape> shapes, double width, double y, Color color) {
    final DateTime first = series.times.first;
    final Duration span = series.times.last.difference(first);
    final double right = width - ChartRoom.end;
    shapes.add(PlotText(left, y, axisTime(first, span), color: color));
    if (span <= Duration.zero) return;
    if (right - left >= 280) {
      shapes.add(
        PlotText(
          (left + right) / 2,
          y,
          axisTime(first.add(span ~/ 2), span),
          color: color,
          align: PlotAlign.middle,
        ),
      );
    }
    shapes.add(
      PlotText(
        right,
        y,
        axisTime(series.times.last, span),
        color: color,
        align: PlotAlign.end,
      ),
    );
  }

  /// The rule and a dot on each line where the reader is.
  List<PlotShape> drawReading(
    int sample,
    double width,
    double height,
    ChartInks inks,
  ) {
    final double x = _x(sample, width);
    int place = 0;
    return <PlotShape>[
      PlotRule(x, ChartRoom.top, x, height - ChartRoom.under, color: inks.read),
      for (final SeriesLine line in series.lines)
        if (line.bound == SeriesBound.average)
          PlotDot(
            x,
            _y(line.values[sample] / unit.per, height),
            color: inks.lines[place++],
            ring: inks.ground,
          ),
    ];
  }

  List<double>? _boundOf(SeriesBound bound) {
    for (final SeriesLine line in series.lines) {
      if (line.bound == bound) return line.values;
    }
    return null;
  }

  /// The samples from one gap to the next, the end not included.
  List<(int, int)> _runs() {
    final List<int> starts = <int>[0, ...timeline.breakBefore.toList()..sort()];
    return <(int, int)>[
      for (final (int index, int start) in starts.indexed)
        (
          start,
          index + 1 < starts.length ? starts[index + 1] : series.times.length,
        ),
    ];
  }

  List<double> _points(
    List<double> values,
    int from,
    int to,
    double width,
    double height,
  ) => <double>[
    for (int index = from; index < to; index++) ...<double>[
      _x(index, width),
      _y(values[index] / unit.per, height),
    ],
  ];
}
