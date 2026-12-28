import 'package:arcane_ui/workbench.dart';
import 'package:react_web/model/metric_catalog.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:react_web/screens/metrics/metric_table.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';
import 'metrics_page.dart';

/// Every sampler that a row of the table is for.
Iterable<MetricRow> _rowsOf(MetricGroup group) sync* {
  for (final MetricSection section in kMetricGroups[group]!) {
    yield* section.rows;
  }
}

/// Changes the host facts of recorded [answers].
SampleJson _host(SampleJson answers) => answers['environment']! as SampleJson;

void main() {
  group('Groups', () {
    for (final MetricGroup group in kMetricGroups.keys) {
      test('should have a row for each metric of ${group.name}', () {
        final MetricsPage metrics = MetricsPage(
          kept: kAdvanced,
          query: '?group=${group.name}',
          change: (SampleJson answers) {
            for (final MetricRow row in _rowsOf(group)) {
              putSampler(answers, row.id, value: 7);
            }
          },
        );
        for (final MetricRow row in _rowsOf(group)) {
          // The disks have rows of their own.
          if (row.id == 'disk-usable') continue;
          metrics.page.byId('metrics-${row.id}').mustExist();
        }
        // Straight under the title of the page.
        expect(
          metrics.main.widgets<WorkHeading>().map((WorkHeading each) {
            return each.tag;
          }),
          everyElement(BoxTag.h2),
        );
        metrics.page.mustBeSound();
      });
    }

    test('should show what an operator needs first, and count the rest', () {
      final MetricsPage metrics = MetricsPage();
      expect(metrics.rows, <String>['TPS', 'Tick time', 'Slowest world']);
      expect(metrics.row('Tick time').exists, isTrue);
      metrics.main.button(RegExp(r'^\d+ more in Advanced$')).tap();
      metrics.tester.wait();
      expect(metrics.rows, hasLength(greaterThan(10)));
      metrics.main.text(RegExp('more in Advanced')).mustBeGone();
    });

    test('should leave React and the rest to Advanced', () {
      final MetricsPage metrics = MetricsPage();
      metrics.page.tab('Memory').mustExist();
      metrics.page.tab('React').mustBeGone();
      metrics.tester.console.preferences.mode = ReactorMode.advanced;
      metrics.tester.wait();
      metrics.page.tab('React').tap();
      metrics.tester.wait();
      expect(metrics.headings, contains('Jobs'));
    });

    test('should show every group under its name', () {
      final MetricsPage metrics = MetricsPage(query: '?group=all');
      expect(metrics.headings, containsAll(<String>['Ticks', 'Memory']));
      expect(
        metrics.headings,
        containsAllInOrder(<String>['Host', 'Host: Disk', 'World: Chunks']),
      );
      expect(metrics.headings, isNot(contains(startsWith('React'))));
    });

    test('should name the plugins that send values, and only those', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=plugins',
        change: (SampleJson answers) {
          dropSamplers(answers, (String id) => id.startsWith('adapt-'));
          putSampler(answers, 'iris-chunks', name: 'Iris Chunks');
          putSampler(answers, 'gloss-panels', name: 'Gloss Panels');
        },
      );
      expect(metrics.headings, containsAll(<String>['Iris', 'Gloss']));
      expect(metrics.headings, isNot(contains('Adapt')));
      expect(metrics.rows, contains('Chunks'));
    });

    test('should say so for a server without plugin values', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=plugins',
        change: (SampleJson answers) {
          final Set<String> plugins = <String>{};
          for (final Object? each in answers['metrics']! as List<Object?>) {
            final String id = (each! as SampleJson)['id']! as String;
            if (metricGroupOf(id) == MetricGroup.plugins) plugins.add(id);
          }
          dropSamplers(answers, plugins.contains);
          (answers['plugin-api-packs']! as SampleJson)['packs'] = <Object?>[];
        },
      );
      metrics.main.text('No metrics published').mustExist();
      metrics.page.tab('Ticks').tap();
      metrics.tester.wait();
      expect(metrics.rows, contains('TPS'));
    });
  });

  group('The chart', () {
    test('should show the picked metric with its figures', () {
      final MetricsPage metrics = MetricsPage();
      expect(metrics.chart.name, 'Tick time');
      final PageFind figures = metrics.page.byId('metric-figures');
      for (final String name in <String>['Average', 'Lowest', 'Highest']) {
        figures.text(name).mustExist();
      }
      // The header has the newest value.
      figures.text('Now').mustBeGone();
      figures.text(RegExp(r'^\d+ values$')).mustExist();
      metrics.row('TPS').tap();
      metrics.tester.wait();
      expect(metrics.chart.name, 'TPS');
      expect(
        metrics.tester.address,
        '/server/s1/metrics?metric=ticks-per-second',
      );
    });

    test('should add the percentiles in Advanced', () {
      final MetricsPage simple = MetricsPage();
      expect(simple.page.screen, isNot(contains('P95')));
      final MetricsPage metrics = MetricsPage(kept: kAdvanced);
      expect(
        metrics.page.screen,
        allOf(contains('P50'), contains('P95'), contains('P99')),
      );
      metrics.asked();
      metrics.range('1h');
      expect(
        metrics.asked().join(),
        allOf(contains('tick-time'), contains('tick-ms-p95')),
      );
    });

    test('should draw both directions of the disks together', () {
      final MetricsPage metrics = MetricsPage(query: '?metric=disk-read-rate');
      metrics.tester.wait(const Duration(seconds: 12));
      expect(metrics.chart.name, 'Disk: Read');
      expect(metrics.page.byId('metric-chart').exists, isTrue);
      expect(metrics.page.screen, allOf(contains('Read'), contains('Write')));
      // Nobody stores what the page works out itself.
      expect(metrics.main.role('radio', '1h').isDisabled, isTrue);
    });
  });

  group('Host', () {
    test('should list the disks, and those of the system in Advanced', () {
      final MetricsPage simple = MetricsPage(query: '?group=host');
      expect(simple.read, contains(matches(RegExp(r'^/\S*, Now .* of .*B$'))));
      simple.main.button('System mounts').mustBeGone();
      final MetricsPage metrics = MetricsPage(
        query: '?group=host',
        kept: kAdvanced,
      );
      final int before = metrics.rows.length;
      expect(metrics.main.button('System mounts').isExpanded, isFalse);
      metrics.main.button('System mounts').tap();
      expect(metrics.rows.length, greaterThan(before));
      expect(metrics.main.button('System mounts').isExpanded, isTrue);
    });

    test('should keep the slash of a disk in front in Hebrew', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=host',
        language: 'he-IL',
      );
      expect(readingOf(metrics.page, '/srv/minecraft'), BoxReading.ofText);
    });

    test('should wait for the facts of the machine, but not for long', () {
      final TestServer server = TestServer.named('Survival')
        ..delays['environment'] = const Duration(seconds: 1);
      final MetricsPage metrics = MetricsPage(
        server: server,
        settles: const Duration(milliseconds: 800),
      );
      expect(metrics.rows, isNotEmpty);
      metrics.main.tab('Host').tap();
      metrics.tester.wait(const Duration(milliseconds: 400));
      expect(metrics.rows, isEmpty);
      expect(metrics.page.screen, contains('Last 4 min'));
      metrics.main.text('Waiting for the first values').mustBeGone();
      metrics.main.role('slider').mustExist();
      metrics.tester.wait(const Duration(seconds: 1));
      expect(metrics.rows, contains('Read'));

      final TestServer slow = TestServer.named('Survival')
        ..delays['environment'] = const Duration(seconds: 30);
      final MetricsPage late = MetricsPage(
        server: slow,
        query: '?group=host',
        settles: const Duration(seconds: 4),
      );
      expect(late.rows, isNotEmpty);
      expect(late.rows, isNot(contains('Read')));
    });

    test('should show network errors only once there are any', () {
      const String errors = 'network-receive-errors';
      final MetricsPage metrics = MetricsPage(
        query: '?group=host',
        change: (SampleJson answers) =>
            putSampler(answers, errors, value: 0, name: 'Receive errors'),
      );
      expect(metrics.rows, isNot(contains('Receive errors')));
      metrics.server.set(errors, 40);
      metrics.tester.wait(const Duration(seconds: 3));
      expect(metrics.rows, contains('Receive errors'));
      // It keeps its place once it was worth one.
      metrics.server.set(errors, 0);
      metrics.tester.wait(const Duration(seconds: 3));
      expect(metrics.rows, contains('Receive errors'));
    });

    test('should wait with a line until there are two readings', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=host',
        settles: const Duration(seconds: 1),
      );
      expect(metrics.rows, containsAll(<String>['Read', 'Write', 'Received']));
      expect(
        metrics.read.singleWhere((String row) => row.startsWith('Read, ')),
        'Read, Now --',
      );
      metrics.tester.wait(const Duration(seconds: 6));
      expect(
        metrics.read.singleWhere((String row) => row.startsWith('Read, ')),
        matches(RegExp(r'^Read, Now \d+(\.\d)? \w?B/s')),
      );
    });

    test('should fold the facts, and copy all of them', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=host',
        kept: kAdvanced,
        change: (SampleJson answers) =>
            (_host(answers)['server']! as SampleJson)['reactVersion'] = '9.9.9',
      );
      expect(metrics.main.button('Facts').isExpanded, isFalse);
      metrics.main.text('CPU').mustBeGone();
      metrics.main.button('Facts').tap();
      metrics.main.heading('CPU').mustExist();
      metrics.main.heading('JVM').mustExist();
      metrics.main.text('9.9.9').mustBeGone();
      metrics.main.button('Copy all facts').tap();
      metrics.tester.wait();
      expect(
        metrics.tester.host.copied.last,
        allOf(contains('CPU\n'), contains('model: ')),
      );
      metrics.page.mustBeSound();
    });

    test('should leave the facts out of Simple', () {
      final MetricsPage metrics = MetricsPage(query: '?group=host');
      metrics.main.button('Facts').mustBeGone();
    });

    test('should offer to load the facts again', () {
      final TestServer server = TestServer.named('Survival')
        ..faults['environment'] = (500, 'broken');
      final MetricsPage metrics = MetricsPage(
        server: server,
        query: '?group=host',
        kept: kAdvanced,
      );
      metrics.main.button('Facts').tap();
      metrics.main.text('Could not load the host facts').mustExist();
      metrics.main.button(RegExp('^Copy')).mustBeGone();
      server.faults.clear();
      metrics.main.button('Try again').tap();
      metrics.tester.wait();
      metrics.main.heading('CPU').mustExist();
    });
  });

  group('Live values', () {
    test('should never move a row', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=world',
        change: (SampleJson answers) {
          for (int mod = 0; mod < 4; mod++) {
            putSampler(answers, 'worldgen-mod-m$mod', value: 10.0 - mod);
          }
        },
      );
      final List<String> before = metrics.rows;
      expect(
        before.where((String row) => row.startsWith('worldgen')),
        hasLength(4),
      );
      metrics.server.set('worldgen-mod-m3', 900);
      metrics.server.set('entities', 3);
      metrics.tester.wait(const Duration(seconds: 5));
      expect(metrics.rows, before);
      expect(
        metrics.read.firstWhere((String row) => row.contains('m3')),
        contains(RegExp(r'Now \d{3}')),
      );
    });

    test('should keep the last ones of a server that stops', () {
      final MetricsPage metrics = MetricsPage();
      final List<String> before = metrics.rows;
      metrics.server.down = true;
      metrics.tester.wait(const Duration(seconds: 40));
      expect(metrics.rows, before);
      expect(metrics.read.first, isNot(contains('Now --')));
    });

    test('should build the table once', () {
      final MetricsPage metrics = MetricsPage(query: '?group=world');
      final PageBuilds builds = metrics.page.buildsDuring(
        () => metrics.tester.wait(const Duration(seconds: 2)),
      );
      expect(builds.of<MetricTable>(), 0);
    });

    test('should be waited for with the name of what comes', () {
      final TestServer server = TestServer.named('Survival')
        ..delay = const Duration(seconds: 3);
      final MetricsPage metrics = MetricsPage(
        server: server,
        settles: Duration.zero,
      );
      metrics.main.text('Waiting for the first values').mustExist();
      metrics.main.role('slider').mustBeGone();
      metrics.page.mustBeSound();
    });
  });

  group('A pick', () {
    test('should hold over a change of the server and of the range', () {
      final MetricsPage metrics = MetricsPage(
        others: <TestServer>[TestServer.named('Creative', index: 3)],
      );
      metrics.page.tab('Players').tap();
      metrics.tester.wait();
      metrics.row('Ping p95').tap();
      metrics.range('6h');
      expect(metrics.chart.name, 'Ping p95');
      metrics.page.link(RegExp('Creative')).tap();
      metrics.tester.wait(const Duration(seconds: 2));
      expect(
        metrics.tester.address,
        '/server/s4/metrics?metric=player-ping-p95',
      );
      expect(metrics.chart.name, 'Ping p95');
      expect(metrics.page.tab('Players').isSelected, isTrue);
      expect(metrics.main.role('radio', '6h').isChecked, isTrue);
    });

    test('should be remembered for each group', () {
      final MetricsPage metrics = MetricsPage();
      metrics.row('TPS').tap();
      metrics.page.tab('Memory').tap();
      metrics.tester.wait();
      expect(metrics.chart.name, 'Memory: Used');
      metrics.page.tab('Ticks').tap();
      metrics.tester.wait();
      expect(metrics.chart.name, 'TPS');
    });

    test('should start anew on a server that has other values', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=plugins',
        others: <TestServer>[
          TestServer.named(
            'Creative',
            index: 3,
            change: (SampleJson answers) {
              dropSamplers(answers, (String id) => id.startsWith('adapt-'));
              putSampler(answers, 'iris-chunks', name: 'Iris Chunks');
            },
          ),
        ],
      );
      expect(metrics.headings, contains('Adapt'));
      metrics.tester.go(const MetricsPlace('s4', group: MetricGroup.plugins));
      metrics.tester.wait(const Duration(seconds: 2));
      expect(metrics.headings, isNot(contains('Adapt')));
      expect(metrics.headings, contains('Iris'));
    });

    test('should lead from a hot spot to its heatmap', () {
      final MetricsPage metrics = MetricsPage(
        query: '?group=world',
        kept: kAdvanced,
        change: (SampleJson answers) =>
            putSampler(answers, 'entity-pressure-heatmap', value: 12),
      );
      metrics.row('Entity pressure').hover();
      metrics.table.button(RegExp('^Show on map')).first.tap();
      metrics.tester.wait();
      expect(metrics.tester.address, startsWith('/server/s1/map'));
    });
  });

  group('On a phone', () {
    test('should choose the group and the range from selects', () {
      final MetricsPage metrics = MetricsPage(width: 390, height: 844);
      metrics.page.role('tab').mustBeGone();
      metrics.page.field('Group').choose('Memory');
      metrics.tester.wait();
      expect(metrics.rows, contains('Used'));
      expect(metrics.chart.name, 'Memory: Used');
      metrics.page.mustBeSound();
    });
  });
}
