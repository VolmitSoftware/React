import 'package:arcane_ui/arcane_ui.dart' show Color;
import 'package:react_web/plot/plot.dart';
import 'package:react_web/plot/small_lines.dart';
import 'package:test/test.dart';

void main() {
  const Color line = Color(0xff000001);
  const Color above = Color(0xff000002);
  const Color rule = Color(0xff000003);

  List<PlotShape> ticks(List<double> values) => tickShapes(
    values,
    limit: 50,
    width: 60,
    height: 22,
    line: line,
    above: above,
    rule: rule,
  );

  group('a tick line', () {
    test('should always have the limit at the same height', () {
      for (final List<double> values in <List<double>>[
        <double>[],
        <double>[5, 6],
        <double>[90, 400],
      ]) {
        final PlotRule limit = ticks(values).first as PlotRule;
        expect((limit.y1, limit.y2), (11, 11));
        expect((limit.x1, limit.x2), (0, 60));
      }
    });

    test('should be one line under the limit', () {
      final List<PlotLine> lines = ticks(<double>[0, 50, 25])
          .whereType<PlotLine>()
          .toList();
      expect(lines, hasLength(1));
      expect(lines.single.color, line);
      expect(lines.single.points, <double>[0, 21, 30, 11, 60, 16]);
    });

    test('should change its ink where it crosses the limit', () {
      final List<PlotLine> lines = ticks(<double>[0, 100])
          .whereType<PlotLine>()
          .toList();
      expect(
        <Color>[for (final PlotLine each in lines) each.color],
        <Color>[line, above],
      );
      expect(lines.first.points, <double>[0, 21, 30, 11]);
      expect(lines.last.points, <double>[30, 11, 60, 1]);
    });

    test('should stay inside its box above 100 ms', () {
      final PlotLine high = ticks(<double>[900, 900]).last as PlotLine;
      expect(high.points, <double>[0, 1, 60, 1]);
    });
  });

  group('a value line', () {
    List<double> points(List<double> values) =>
        (valueShapes(values, width: 60, height: 22, color: line).single
                as PlotLine)
            .points;

    test('should need two values', () {
      expect(
        valueShapes(<double>[4], width: 60, height: 22, color: line),
        isEmpty,
      );
    });

    test('should fill its height where the values differ much', () {
      expect(points(<double>[0, 10]), <double>[0, 21, 60, 1]);
    });

    test('should keep a small wobble small', () {
      final List<double> drawn = points(<double>[100, 101]);
      expect(drawn[1] - drawn[3], closeTo(1, .02));
    });

    test('should stand in the middle for equal values', () {
      expect(points(<double>[0, 0]), <double>[0, 11, 60, 11]);
      expect(points(<double>[7, 7]), <double>[0, 11, 60, 11]);
    });
  });
}
