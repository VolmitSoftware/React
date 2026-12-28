import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:test/test.dart';

import '../../support/screen_tester.dart';
import 'metrics_page.dart';

void main() {
  group('The address', () {
    test('should open the metric that it names, in its group', () {
      final MetricsPage metrics = MetricsPage(query: '?metric=players');
      expect(metrics.chart.name, 'Players');
      expect(metrics.page.tab('Players').isSelected, isTrue);
      expect(metrics.row('Players').exists, isTrue);
    });

    test('should show a metric of Advanced in Simple as well', () {
      final MetricsPage metrics = MetricsPage(
        query: '?metric=scheduler-backlog',
      );
      expect(metrics.chart.name, 'Backlog');
      expect(metrics.rows, contains('Backlog'));
      expect(metrics.rows, isNot(contains('Spike rate')));
    });

    test('should name a metric that this server does not have', () {
      final MetricsPage metrics = MetricsPage(query: '?metric=old-plugin-rate');
      expect(metrics.chart.name, 'Old plugin rate');
      metrics.page.mustBeSound();
    });
  });

  group('Ranges', () {
    test('should ask for what is picked and say how it was taken', () {
      final MetricsPage metrics = MetricsPage(kept: kAdvanced);
      metrics.range('24h');
      expect(metrics.asked(), contains(contains('range=24h')));
      final PageFind figures = metrics.page.byId('metric-figures');
      figures.text(RegExp('^every 4 min, .* values, stored since')).mustExist();
      metrics.row('TPS').tap();
      metrics.tester.wait(const Duration(seconds: 2));
      expect(metrics.chart.value, contains('24h'));
    });

    test('should ask only once for what it has', () {
      final MetricsPage metrics = MetricsPage();
      metrics
        ..range('1h')
        ..range('6h')
        ..asked()
        ..range('1h')
        ..range('6h');
      expect(metrics.asked(), isEmpty);
    });

    test('should keep the old lines while the others are on their way', () {
      final MetricsPage metrics = MetricsPage();
      metrics.range('1h');
      metrics.server.delay = const Duration(seconds: 2);
      metrics.main.role('radio', '24h').tap();
      metrics.tester.wait(const Duration(milliseconds: 500));
      metrics.chart.mustExist();
      metrics.main.role('alert').mustBeGone();
      metrics.tester.wait(const Duration(seconds: 4));
      expect(metrics.chart.value, contains('24h'));
    });

    test('should offer to ask again after a failure', () {
      final MetricsPage metrics = MetricsPage();
      metrics.server.faults['metrics/range'] = (500, 'broken');
      metrics.range('24h');
      final PageFind again = metrics.main.button('Try again')..mustExist();
      metrics.server.faults.clear();
      again.tap();
      metrics.tester.wait(const Duration(seconds: 2));
      metrics.main.button('Try again').mustBeGone();
    });

    test('should only be live where the server stores nothing', () {
      final TestServer server = TestServer.named('Survival')
        ..faults['metrics/catalog'] = (404, 'not_found');
      final MetricsPage metrics = MetricsPage(
        server: server,
        kept: const <String, String>{'reactor.chart_range': '24h'},
      );
      expect(metrics.main.role('radio', 'Live').isChecked, isTrue);
      expect(metrics.main.role('radio', '24h').isDisabled, isTrue);
      expect(metrics.rows, contains('Tick time'));
      expect(metrics.chart.value, contains('Live'));
      expect(metrics.asked().join(), isNot(contains('24h')));
    });
  });

  group('A metric without a reading', () {
    MetricsPage gone({Map<String, String> kept = const <String, String>{}}) =>
        MetricsPage(
          query: '?metric=tick-ms-p95',
          kept: kept,
          change: (SampleJson answers) => putSampler(
            answers,
            'tick-ms-p95',
            name: 'Tick MS P95',
            available: false,
            reason: 'source-unavailable',
          ),
        );

    test('should show "--", why, and when it had the last one', () {
      final MetricsPage metrics = gone(kept: kAdvanced);
      metrics.row('Tick MS P95').mustExist();
      expect(
        metrics.read.singleWhere((String row) => row.contains('P95')),
        contains('Last value 2026-11-20'),
      );
      expect(metrics.page.outline, isNot(contains('1970')));
    });

    test('should have no live range, only the stored ones', () {
      final MetricsPage metrics = gone();
      expect(metrics.main.role('radio', 'Live').isDisabled, isTrue);
      expect(metrics.main.role('radio', '1h').isChecked, isTrue);
      final PageFind figures = metrics.page.byId('metric-figures');
      figures.text('Last').mustExist();
      figures.text('Now').mustBeGone();
      // The pick of the person is another matter.
      metrics.row('TPS').tap();
      metrics.tester.wait();
      expect(metrics.main.role('radio', 'Live').isChecked, isTrue);
    });
  });

  group('The search', () {
    test('should look through every group, in Simple too', () {
      final MetricsPage metrics = MetricsPage();
      metrics.search('ping');
      expect(metrics.rows, contains('Ping p95'));
      expect(metrics.headings, contains('Players'));
      metrics.search('scheduler-backlog');
      expect(metrics.rows, <String>['Backlog']);
      metrics.search('MB/s memory');
      expect(metrics.rows, isNotEmpty);
    });

    test('should show a hit in the chart and where it stands', () {
      final MetricsPage metrics = MetricsPage();
      metrics.search('ping p95');
      metrics.row('Ping p95').tap();
      metrics.tester.wait();
      expect(metrics.chart.name, 'Ping p95');
      metrics.search('');
      expect(metrics.page.tab('Players').isSelected, isTrue);
      expect(metrics.rows, contains('Ping p95'));
    });

    test('should say what it does not find and clear itself', () {
      final MetricsPage metrics = MetricsPage();
      metrics.search('tik');
      metrics.main.text('No metric contains “tik”').mustExist();
      expect(metrics.chart.name, 'Tick time');
      metrics.main.button('Clear').last.tap();
      metrics.tester.wait();
      expect(metrics.rows, contains('Tick time'));
      expect(metrics.page.field('Search metrics').isFocused, isTrue);
    });

    test('should end with Escape', () {
      final MetricsPage metrics = MetricsPage();
      metrics.search('ping');
      metrics.page.field('Search metrics').focus();
      metrics.page.press('Escape');
      metrics.tester.wait();
      expect(metrics.rows, contains('Tick time'));
    });
  });

  group('The scrolled table', () {
    MetricsPage scrolled() {
      final MetricsPage metrics = MetricsPage();
      metrics.page.place(
        'metrics-scroll',
        const BoxArea(0, 0, 900, 300),
        contentHeight: 2000,
      );
      metrics.page.byId('metrics-scroll').scrollTo(400);
      return metrics;
    }

    double top(MetricsPage metrics) =>
        metrics.page.window.scrollOf('metrics-scroll')!.y;

    test('should begin at its top in another group', () {
      final MetricsPage metrics = scrolled();
      metrics.page.tab('Host').tap();
      metrics.tester.wait();
      expect(top(metrics), 0);
    });

    test('should stay where it is with another metric', () {
      final MetricsPage metrics = scrolled();
      metrics.row('TPS').tap();
      metrics.tester.wait();
      expect(top(metrics), 400);
    });
  });

  test('should scroll in one piece in a low window', () {
    final MetricsPage high = MetricsPage();
    high.main.role('separator').mustExist();
    for (final double height in <double>[500, 720]) {
      final MetricsPage low = MetricsPage(height: height);
      low.main.role('separator').mustBeGone();
      expect(low.rows, contains('Tick time'));
      low.chart.mustExist();
    }
  });
}
