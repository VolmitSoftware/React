/// A drawing that the host paints: a chart, or a small line beside a value.
/// What it shows is worked out here, so that a test can read it.
library;

import 'package:arcane_ui/arcane_ui.dart';

const Slot<Plot> plotSlot = Slot<Plot>('react.plot');

/// The host draws again when [version], the height or the width changes. It
/// hides the drawing from screen readers, and the widget around it has the
/// words.
final class Plot {
  const Plot({
    required this.id,
    required this.height,
    required this.version,
    required this.draw,
    this.width,
    this.onPoint,
    this.onLeave,
  });

  final String id;
  final double height;

  /// Null for a drawing as wide as its place.
  final double? width;

  /// Equal as long as [draw] gives the same shapes.
  final Object version;
  final List<PlotShape> Function(double width) draw;

  /// Follows a pointer over the drawing, or a finger that is dragged along,
  /// with its place in pixels from the left and the width of the drawing.
  final void Function(double x, double width)? onPoint;
  final VoidCallback? onLeave;
}

sealed class PlotShape {
  const PlotShape();
}

/// Through [points], which hold x and y in turns.
final class PlotLine extends PlotShape {
  const PlotLine(
    this.points, {
    required this.color,
    this.width = 1.5,
    this.dashed = false,
  });

  final List<double> points;
  final Color color;
  final double width;
  final bool dashed;
}

/// Between two lines with the same x values.
final class PlotArea extends PlotShape {
  const PlotArea(this.above, this.below, {required this.color});

  final List<double> above;
  final List<double> below;
  final Color color;
}

final class PlotRule extends PlotShape {
  const PlotRule(
    this.x1,
    this.y1,
    this.x2,
    this.y2, {
    required this.color,
    this.dashed = false,
  });

  final double x1;
  final double y1;
  final double x2;
  final double y2;
  final Color color;
  final bool dashed;
}

final class PlotDot extends PlotShape {
  const PlotDot(
    this.x,
    this.y, {
    required this.color,
    this.ring,
    this.radius = 4,
  });

  final double x;
  final double y;
  final double radius;
  final Color color;

  /// The ground around the dot, which keeps it apart from the lines.
  final Color? ring;
}

enum PlotAlign { start, middle, end }

final class PlotText extends PlotShape {
  const PlotText(
    this.x,
    this.y,
    this.text, {
    required this.color,
    this.align = PlotAlign.start,
    this.ring,
  });

  final double x;

  /// The middle of the letters.
  final double y;
  final String text;
  final PlotAlign align;
  final Color color;

  /// The ground around the letters, which keeps them apart from the lines.
  final Color? ring;
}

/// Shows [plot], or a box of the same size where nothing paints.
class PlotBox extends StatelessWidget {
  const PlotBox(this.plot, {super.key});

  final Plot plot;

  @override
  Widget build(BuildContext context) => PlatformSlot<Plot>(
    plotSlot,
    plot,
    fallback: StyledBox(
      id: plot.id,
      semantics: BoxSemantics.decoration,
      styles: <BoxStyle>[
        BoxStyle(
          height: Length.px(plot.height),
          width: switch (plot.width) {
            final double width => Length.px(width),
            null => null,
          },
          shrink: 0,
        ),
      ],
    ),
  );
}
