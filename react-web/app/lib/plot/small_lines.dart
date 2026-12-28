/// The two lines without axes that stand beside a value.
library;

import 'dart:math' as math;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import 'plot.dart';

/// The last tick times of a server, always from 0 to 100 ms, so that two
/// lines can be compared. Above the limit it wears the ink of a warning. The
/// value beside it has the words.
class TickLine extends StatelessWidget {
  const TickLine(
    this.values, {
    required this.id,
    this.limit = 50,
    this.width = 64,
    this.height = 16,
    super.key,
  });

  final String id;
  final List<double> values;
  final double limit;

  /// Null for one as wide as its place.
  final double? width;
  final double height;

  static const double most = 100;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return WorkMemo(
      inputs: (id, values, limit, width, height, c),
      builder: () => PlotBox(
        Plot(
          id: id,
          width: width,
          height: height,
          version: (values, limit, c),
          draw: (double width) => tickShapes(
            values,
            limit: limit,
            width: width,
            height: height,
            line: c.muted,
            above: c.warning,
            rule: c.border,
          ),
        ),
      ),
    );
  }
}

/// The parts of a [TickLine]: the rule, then runs under and above it.
List<PlotShape> tickShapes(
  List<double> values, {
  required double limit,
  required double width,
  required double height,
  required Color line,
  required Color above,
  required Color rule,
}) {
  double at(double value) =>
      1 + (1 - (value / TickLine.most).clamp(0.0, 1.0)) * (height - 2);
  final double border = at(limit);
  final List<PlotShape> shapes = <PlotShape>[
    PlotRule(0, border, width, border, color: rule),
  ];
  if (values.length < 2) return shapes;
  double x(int index) => index * width / (values.length - 1);
  bool high = values.first > limit;
  List<double> run = <double>[x(0), at(values.first)];
  void end() => shapes.add(PlotLine(run, color: high ? above : line));
  for (int index = 1; index < values.length; index++) {
    final double value = values[index];
    final bool nowHigh = value > limit;
    if (nowHigh != high) {
      // The colour changes where the line crosses the limit.
      final double before = values[index - 1];
      final double share = (limit - before) / (value - before);
      final double crossing = x(index - 1) + (x(index) - x(index - 1)) * share;
      run.addAll(<double>[crossing, border]);
      end();
      run = <double>[crossing, border];
      high = nowHigh;
    }
    run.addAll(<double>[x(index), at(value)]);
  }
  end();
  return shapes;
}

/// The last values of one metric on a scale of their own, which spans at
/// least a fifth of the value, so that a small wobble stays small.
class ValueLine extends StatelessWidget {
  const ValueLine(
    this.values, {
    required this.id,
    this.width = 96,
    this.height = 16,
    this.tone = WorkTone.neutral,
    super.key,
  });

  final String id;
  final List<double> values;
  final double width;
  final double height;
  final WorkTone tone;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final Color color = tone == WorkTone.neutral ? c.muted : c.inkOf(tone);
    return WorkMemo(
      inputs: (id, values, width, height, color),
      builder: () => PlotBox(
        Plot(
          id: id,
          width: width,
          height: height,
          version: (values, color),
          draw: (double width) =>
              valueShapes(values, width: width, height: height, color: color),
        ),
      ),
    );
  }
}

List<PlotShape> valueShapes(
  List<double> values, {
  required double width,
  required double height,
  required Color color,
}) {
  if (values.length < 2) return const <PlotShape>[];
  final double low = values.reduce(math.min);
  final double high = values.reduce(math.max);
  final double size = math.max(low.abs(), high.abs());
  final double span = math.max(high - low, size == 0 ? 1 : size * .2);
  final double middle = (high + low) / 2;
  return <PlotShape>[
    PlotLine(<double>[
      for (final (int index, double value) in values.indexed) ...<double>[
        index * width / (values.length - 1),
        1 + (.5 - (value - middle) / span) * (height - 2),
      ],
    ], color: color),
  ];
}
