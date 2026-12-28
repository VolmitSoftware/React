import 'package:arcane_ui/workbench.dart';
import 'package:react_web/model/range_history.dart';
import 'package:react_web/model/reading.dart';
import 'package:react_web/model/series_view.dart';
import 'package:react_web/plot/chart_view.dart';
import 'package:react_web/plot/palette.dart';
import 'package:react_web/plot/plot.dart';
import 'package:react_web/plot/time_chart.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  final DateTime start = DateTime(2026, 11, 20, 14);

  SeriesView view(
    Map<String, List<double>> lines, {
    bool loading = false,
    Object? error,
  }) => SeriesView(
    times: <DateTime>[
      for (
        int index = 0;
        index < (lines.values.firstOrNull?.length ?? 0);
        index++
      )
        start.add(Duration(seconds: index * 10)),
    ],
    lines: <SeriesLine>[
      for (final MapEntry<String, List<double>> line in lines.entries)
        SeriesLine(line.key, line.value),
    ],
    loading: loading,
    error: error,
  );

  const Map<String, String> names = <String, String>{
    'main': 'Main thread',
    'gc': 'GC pause',
    'net': 'Network',
  };

  late ScreenTester tester;

  /// What the page last asked the host to paint.
  late Plot plot;
  SlotRegistry<Widget> slots() =>
      SlotRegistry<Widget>()..register<Plot>(plotSlot, (Plot next) {
        plot = next;
        return const SizedBox();
      });
  setUp(() => tester = ScreenTester.open(address: '/pair', slots: slots()));

  void show(
    SeriesView series, {
    ChartUnit unit = const ChartUnit('ms'),
    double? limit,
    List<ChartMark> marks = const <ChartMark>[],
    ValueChanged<String>? onMark,
    VoidCallback? retry,
    ChartRange range = ChartRange.live,
    double height = 220,
  }) => tester.showPart(
    TimeChart(
      id: 'chart',
      label: 'Tick time',
      series: series,
      range: range,
      names: names,
      unit: unit,
      limit: limit,
      marks: marks,
      onMark: onMark,
      retry: retry,
      height: height,
    ),
  );

  PageFind chart() => tester.page.role('slider', 'Tick time');

  List<PlotShape> drawn([double width = 600]) => plot.draw(width);

  test('should show the newest value of each line', () {
    show(
      view(<String, List<double>>{
        'main': <double>[10, 12],
        'gc': <double>[1, 3],
      }),
    );
    expect(tester.page.screen, contains('Main thread'));
    expect(tester.page.screen, contains('12.0 ms'));
    expect(tester.page.screen, contains('3.0 ms'));
    tester.page.mustBeSound();
  });

  test('should keep the colour of a line while another has no values', () {
    show(
      view(<String, List<double>>{
        'net': <double>[4, 5],
      }),
    );
    final PlotLine line = drawn().whereType<PlotLine>().single;
    final SeriesPalette palette = tester.console.look.dark
        ? SeriesPalette.dark
        : SeriesPalette.light;
    expect(line.color, palette.series[2]);
  });

  test('should read the chart with the arrow keys', () {
    show(
      view(<String, List<double>>{
        'main': <double>[10, 20, 30],
      }),
    );
    chart().focus();
    expect(chart().value, contains('Tick time'));
    tester.page.press('ArrowLeft');
    expect(chart().value, contains('30.0 ms'));
    tester.page.press('ArrowLeft');
    expect(chart().value, contains('20.0 ms'));
    expect(tester.page.screen, contains('20.0 ms'));
    tester.page.press('Home');
    expect(chart().value, contains('10.0 ms'));
    tester.page.press('End');
    expect(chart().value, contains('30.0 ms'));
    tester.page.press('Escape');
    expect(chart().value, isNot(contains('14:00')));
  });

  test('should stay at the time of the reader while values arrive', () {
    show(
      view(<String, List<double>>{
        'main': <double>[10, 20, 30],
      }),
    );
    chart().focus();
    tester.page.press('ArrowLeft');
    tester.page.press('ArrowLeft');
    show(
      view(<String, List<double>>{
        'main': <double>[10, 20, 30, 40],
      }),
    );
    expect(chart().value, contains('20.0 ms'));
  });

  test('should follow the pointer over the drawing', () {
    show(
      view(<String, List<double>>{
        'main': <double>[10, 20, 30],
      }),
    );
    tester.page.run(() => plot.onPoint!(599, 600));
    expect(tester.page.screen, contains('30.0 ms'));
    tester.page.run(() => plot.onPoint!(20, 600));
    expect(tester.page.screen, contains('10.0 ms'));
    expect(drawn().whereType<PlotDot>(), isNotEmpty);
    tester.page.run(() => plot.onLeave!());
    expect(tester.page.screen, contains('30.0 ms'));
    expect(drawn().whereType<PlotDot>(), isEmpty);
  });

  test('should write the limit from the right in Hebrew', () {
    tester = ScreenTester.open(
      host: TestHost(address: '/pair', languages: <String>['he-IL']),
      slots: slots(),
    );
    show(
      view(<String, List<double>>{
        'main': <double>[40, 48],
      }),
      limit: 50,
    );
    expect(
      drawn().whereType<PlotText>().map((PlotText shape) => shape.text),
      contains('\u2067גבול \u206650 ms\u2069\u2069'),
    );
  });

  test('should draw a limit near the values only', () {
    show(
      view(<String, List<double>>{
        'main': <double>[40, 44],
      }),
      limit: 50,
    );
    Iterable<PlotRule> limits() =>
        drawn().whereType<PlotRule>().where((PlotRule rule) => rule.dashed);
    expect(limits(), hasLength(1));
    show(
      view(<String, List<double>>{
        'main': <double>[4, 5],
      }),
      limit: 50,
    );
    expect(limits(), isEmpty);
  });

  test('should keep its height and its old lines while a range loads', () {
    show(
      view(<String, List<double>>{
        'main': <double>[10, 20],
      }),
    );
    show(
      view(const <String, List<double>>{}, loading: true),
      range: ChartRange.day,
    );
    expect(plot.height, 220);
    expect(drawn().whereType<PlotLine>(), hasLength(1));
    expect(plot.onPoint, isNull);
    tester.wait(const Duration(milliseconds: 300));
    expect(tester.page.screen, contains('Loading'));
  });

  test('should offer another try only where it helps', () {
    int tries = 0;
    show(
      view(const <String, List<double>>{}, error: const ReactUnavailable()),
      retry: () => tries++,
    );
    tester.page.button('Try again').tap();
    expect(tries, 1);
    show(
      view(const <String, List<double>>{}, error: const ReactRevoked()),
      retry: () => tries++,
    );
    tester.page.button('Try again').mustBeGone();
    expect(plot.height, 220);
  });

  test('should give an error the whole place of a low chart', () {
    show(
      view(const <String, List<double>>{}, error: const ReactUnavailable()),
      height: 96,
    );
    chart().mustBeGone();
    tester.page.role('alert').mustExist();
    show(
      view(<String, List<double>>{
        'main': <double>[10, 20],
      }, error: const ReactUnavailable()),
      height: 96,
    );
    chart().mustExist();
    tester.page.role('alert').mustBeGone();
  });

  test('should mark what happened inside its time', () {
    final List<String> picked = <String>[];
    show(
      view(<String, List<double>>{
        'main': <double>[10, 20, 30],
      }),
      marks: <ChartMark>[
        ChartMark(
          id: 'a',
          at: start.add(const Duration(seconds: 10)),
          label: 'Tick time high',
          tone: WorkTone.warning,
        ),
        ChartMark(
          id: 'b',
          at: start.subtract(const Duration(hours: 1)),
          label: 'Long gone',
        ),
      ],
      onMark: picked.add,
    );
    tester.page.button('Long gone').mustBeGone();
    tester.page.button('Tick time high').tap();
    expect(picked, <String>['a']);
  });

  group('a view', () {
    test('should keep its scale while the values fit', () {
      final ChartView first = ChartView.of(
        view(<String, List<double>>{
          'main': <double>[0, 80],
        }),
        unit: ChartUnit.none,
      );
      final ChartView next = ChartView.of(
        view(<String, List<double>>{
          'main': <double>[0, 60],
        }),
        unit: ChartUnit.none,
        before: first,
      );
      expect(next.scale, same(first.scale));
      final ChartView small = ChartView.of(
        view(<String, List<double>>{
          'main': <double>[0, 6],
        }),
        unit: ChartUnit.none,
        before: next,
      );
      expect(small.scale.max, lessThan(20));
    });

    test('should find the sample under a place', () {
      final ChartView three = ChartView.of(
        view(<String, List<double>>{
          'main': <double>[1, 2, 3],
        }),
        unit: ChartUnit.none,
      );
      expect(three.sampleAt(0, 600), 0);
      expect(three.sampleAt(590, 600), 2);
      final double middle = three.left + (600 - three.left - ChartRoom.end) / 2;
      expect(three.sampleAt(middle + 5, 600), 1);
    });
  });
}
