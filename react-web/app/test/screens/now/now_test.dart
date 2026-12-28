import 'package:react_web/routes/place.dart';
import 'package:react_web/screens/now/earlier_list.dart';
import 'package:react_web/screens/now/problem_list.dart';
import 'package:react_web/screens/now/score_details.dart';
import 'package:react_web/screens/now/tick_chart.dart';
import 'package:react_web/screens/now/vitals.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';
import 'now_page.dart';

const String _advanced = 'reactor.mode';

void main() {
  group('Now', () {
    test('should say that all is well once, and show the score', () {
      final NowPage now = NowPage();
      expect(now.lead, 'Healthy');
      now.main.text('No open problems').mustExist();
      expect(now.dockTitle, 'Incident score');
      now.dock.text(RegExp('critical from 70')).mustExist();
      now.dock.text('Contributing factors').mustExist();
      now.page.button('Run Incident Playbook').mustBeGone();
      now.page.mustBeSound();
    });

    test('should say how long it has been critical, the worst first', () {
      final NowPage now = NowPage.troubled();
      expect(now.lead, startsWith('Critical for '));
      expect(now.problems, hasLength(greaterThan(3)));
      expect(now.problems.first, contains('Since'));
      final int warnings = now.marks.indexOf('Warning');
      expect(now.marks.take(warnings), everyElement('Critical'));
      expect(now.marks.skip(warnings), everyElement('Warning'));
      now.page.mustBeSound();
    });

    test('should name the value and the limit of a problem', () {
      final NowPage now = NowPage(
        change: (Map<String, Object?> answers) =>
            setSampler(answers, 'tick-time', 68),
      );
      expect(now.lead, startsWith('Warning for '));
      expect(
        now.problems.singleWhere((String row) => row.startsWith('Tick time')),
        matches(RegExp(r'^Tick time, Value \d+(\.\d)? ms, limit 50, Since ')),
      );
    });

    test('should lead from each value to its metric', () {
      final NowPage now = NowPage();
      now.main.link(RegExp('^TPS')).mustExist();
      now.main.link(RegExp('^Players')).mustExist();
      now.main.link(RegExp(r'^Heap in use, .* of .* GB, \d+%')).mustExist();
      now.main.link(RegExp('^Tick time')).tap();
      now.tester.wait();
      expect(now.tester.address, '/server/s1/metrics?metric=tick-time');
    });

    test('should show the score as chart where no tick time is measured', () {
      final NowPage now = NowPage(
        change: (Map<String, Object?> answers) =>
            refuseSampler(answers, 'tick-time'),
      );
      now.main.role('slider', 'Incident score').mustExist();
      now.main.role('slider', 'Tick time').mustBeGone();
      now.main.link('Tick time, Not reported by this server').mustExist();
    });

    test('should lead on to the Profiler and to the memory', () {
      final NowPage now = NowPage.troubled();
      now.row('Low TPS').tap();
      now.tester.wait();
      now.dock.link('Open the Profiler').tap();
      now.tester.wait();
      expect(now.tester.address, '/server/s1/profiler');
      now.tester.go(const NowPlace('s1', problem: 'gc-time-percent'));
      now.dock.link('Open Memory').tap();
      now.tester.wait();
      expect(now.tester.address, '/server/s1/metrics?group=memory');
    });

    test('should copy a report for a chat', () {
      final NowPage now = NowPage.troubled();
      now.main.button('More actions').tap();
      now.page.menuItem('Copy a report').tap();
      now.tester.wait();
      final String report = now.tester.host.copied.last;
      expect(report, contains('Survival'));
      expect(report, contains('Low TPS'));
      expect(report, contains('Tick time'));
      expect(report, isNot(contains('null')));
    });

    test('should lead to the console', () {
      final NowPage now = NowPage();
      now.main.button('More actions').tap();
      now.page.menuItem('Open the console').tap();
      now.tester.wait();
      expect(now.tester.address, '/server/s1/console');
    });

    test('should wait with names and no values before the first answer', () {
      final TestServer server = TestServer.named('Survival')
        ..delay = const Duration(seconds: 3);
      final NowPage now = NowPage(server: server, settles: Duration.zero);
      expect(now.lead, 'Waiting for the first values');
      expect(now.page.text('Waiting for the first values').count, 1);
      now.main.link('TPS, --').mustExist();
      now.main.role('slider').mustBeGone();
      now.page.mustBeSound();
    });

    test('should keep the last values of a server that stops', () {
      final NowPage now = NowPage.troubled();
      final int before = now.problems.length;
      now.server.down = true;
      now.tester.wait(const Duration(seconds: 40));
      expect(now.problems, hasLength(before));
      now.main.link('TPS, --').mustBeGone();
      expect(now.lead, startsWith('Critical for '));
    });
  });

  group('A picked problem', () {
    test('should be the worst one as soon as the place opens', () {
      final NowPage now = NowPage.troubled();
      expect(now.problems.first, startsWith(now.dockTitle));
      expect(now.tester.address, '/server/s1');
    });

    test('should show in the dock and in the address', () {
      final NowPage now = NowPage.troubled();
      now.row('GC time').tap();
      now.tester.wait();
      expect(now.dockTitle, 'GC time');
      expect(now.tester.address, '/server/s1?problem=gc-time-percent');
      now.dock.role('slider', 'GC time').mustExist();
      now.dock.link('Open in Metrics').tap();
      now.tester.wait();
      expect(now.tester.address, '/server/s1/metrics?metric=gc-time-percent');
    });

    test('should go back to the score with Escape', () {
      final NowPage now = NowPage.troubled();
      now.row('Low TPS')
        ..tap()
        ..focus();
      now.page.press('Escape');
      now.tester.wait();
      expect(now.dockTitle, 'Incident score');
      now.dock.text(RegExp('critical from')).mustExist();
      expect(now.tester.address, '/server/s1');
    });

    test('should not change when another problem comes', () {
      final NowPage now = NowPage(
        change: (Map<String, Object?> answers) =>
            setSampler(answers, 'player-ping-p95', 300),
      );
      expect(now.dockTitle, 'Ping p95');
      now.tester.wait(const Duration(seconds: 5));
      now.server.set('ticks-per-second', 4);
      now.tester.wait(const Duration(seconds: 20));
      expect(now.problems.first, startsWith('Low TPS'));
      expect(now.dockTitle, 'Ping p95');
    });

    test('should say how it ended and stay', () {
      final NowPage now = NowPage(
        change: (Map<String, Object?> answers) =>
            setSampler(answers, 'player-ping-p95', 300),
        address: '/server/s1?problem=player-ping-p95',
      );
      expect(now.dockTitle, 'Ping p95');
      now.server.set('player-ping-p95', 20);
      now.tester.wait(const Duration(seconds: 30));
      now.main.text('No open problems').mustExist();
      expect(now.dockTitle, 'Ping p95');
      now.dock.text(RegExp('^Resolved after ')).mustExist();
    });

    test('should show the row of a link focused', () {
      final NowPage now = NowPage.troubled(
        address: '/server/s1?problem=gc-time-percent',
      );
      expect(now.dockTitle, 'GC time');
      expect(now.row('GC time').isFocused, isTrue);
    });

    test('should say that the problem of an old link is over', () {
      final NowPage now = NowPage(address: '/server/s1?problem=tick-time');
      now.dock.text('The problem of this link has ended').mustExist();
      now.dock.text(RegExp('critical from')).mustExist();
    });

    test('should leave the list when it is acknowledged', () {
      final NowPage now = NowPage.troubled();
      final int before = now.problems.length;
      now.row('GC time').focus();
      now.page.press('a');
      now.tester.wait();
      expect(now.problems, hasLength(before - 1));
      expect(
        now.earlier.singleWhere((String row) => row.startsWith('GC time')),
        contains('Acknowledged'),
      );
    });

    test('should name cause, place, evidence and what React did', () {
      final NowPage now = NowPage.troubled();
      now.row('Low TPS').tap();
      now.tester.wait();
      for (final String title in <String>[
        'Cause',
        'Where',
        'What to do',
        'What React did',
        'Evidence',
      ]) {
        now.dock.heading(title).mustExist();
      }
      // The server is the one that is open, and the world stands in "Where".
      now.dock.text('World').mustBeGone();
      now.dock.text('Source').mustBeGone();
      now.dock.button(RegExp('^Copy')).tap();
      now.tester.wait();
      expect(
        now.tester.host.copied.last,
        matches(RegExp(r'^\S+ -?\d+ -?\d+ -?\d+$')),
      );
      now.dock.link('Show on map').tap();
      now.tester.wait();
      expect(now.tester.address, startsWith('/server/s1/map?'));
    });

    test('should add phase and source in Advanced', () {
      final NowPage now = NowPage.troubled(
        kept: const <String, String>{_advanced: 'advanced'},
      );
      now.row('Low TPS').tap();
      now.tester.wait();
      now.dock.text('Phase').mustExist();
      now.dock.text('Source').mustExist();
    });
  });

  group('What to do', () {
    test('should run the playbook of the server from the dock', () {
      final NowPage now = NowPage.troubled(role: 'admin');
      now.row('Low TPS').tap();
      now.tester.wait();
      now.dock.button('Run Incident Playbook').tap();
      now.tester.wait();
      expect(now.server.writes.single, contains('action-incident-playbook'));
    });

    test('should have one place for the playbook', () {
      final NowPage now = NowPage.troubled();
      expect(now.page.button('Run Incident Playbook').count, 1);
      now.page.button('Show or hide the details').tap();
      now.tester.wait();
      expect(now.page.button('Run Incident Playbook').count, 1);
      now.main.button('Run Incident Playbook').mustExist();
    });

    test('should refuse what a role may not do, with the reason', () {
      final NowPage now = NowPage.troubled(role: 'viewer');
      now.row('Low TPS').tap();
      now.tester.wait();
      final PageFind run = now.dock.button(RegExp('^Run Incident Playbook'));
      expect(run.isDisabled, isTrue);
      expect(now.server.writes, isEmpty);
    });

    test('should mark a destructive step and ask an operator for more', () {
      final NowPage now = NowPage.troubled(role: 'operator');
      now.row('Low TPS').tap();
      now.tester.wait();
      now.dock.text('Destructive').first.mustExist();
      expect(
        now.dock.button(RegExp('^Run Quarantine Hot Chunks')).isDisabled,
        isTrue,
      );
    });
  });

  group('The chart', () {
    test('should ask the server for the picked range', () {
      final NowPage now = NowPage();
      now.server.calls.clear();
      now.main.role('radio', '24h').tap();
      now.tester.wait();
      expect(
        now.server.calls,
        contains(allOf(startsWith('GET metrics/'), contains('tick-time'))),
      );
      now.main.role('slider', RegExp('Tick time')).mustExist();
      expect(
        now.main.role('slider', 'Tick time').value,
        contains('Tick time, 24h'),
      );
    });

    test('should only offer live values where nothing is stored', () {
      final NowPage now = NowPage.troubled(stores: false);
      expect(now.main.role('radio', 'Live').isChecked, isTrue);
      expect(now.main.role('radio', '1h').isDisabled, isTrue);
      now.page.mustBeSound();
    });

    test('should pick the incident of a mark', () {
      final NowPage now = NowPage.troubled();
      now.row('GC time').tap();
      now.tester.wait();
      now.main.byId('now-chart').mustExist();
      now.main.button('Low TPS').tap();
      now.tester.wait();
      expect(now.dockTitle, 'Low TPS');
    });

    test('should add the percentiles in Advanced', () {
      final NowPage now = NowPage(
        kept: const <String, String>{_advanced: 'advanced'},
      );
      now.main.text('P95').mustBeGone();
      expect(now.page.screen, allOf(contains('P50'), contains('P99')));
    });
  });

  group('On a phone', () {
    test('should show the dock as a tab and the playbook as a bar', () {
      final NowPage now = NowPage.troubled(width: 390);
      now.page.tab('Problems').mustExist();
      now.page.button('Run Incident Playbook').mustExist();
      now.row('Low TPS').tap();
      now.tester.wait();
      expect(now.page.tab('Low TPS').isSelected, isTrue);
      now.page.text(RegExp(r'^\d+(\.\d)?, limit 10$')).mustExist();
      now.page.tab('Problems').tap();
      now.tester.wait();
      expect(now.problems, isNotEmpty);
      now.page.mustBeSound();
    });

    test('should show the problem of a link at once', () {
      const String link = '/server/s1?problem=gc-time-percent';
      final NowPage now = NowPage.troubled(width: 390, address: link);
      expect(now.page.tab('GC time').isSelected, isTrue);
      final NowPage narrow = NowPage.troubled(width: 1000, address: link);
      expect(narrow.dockTitle, 'GC time');
    });
  });

  test('should show the problems of the other server after a change', () {
    final NowPage now = NowPage.troubled(
      others: <TestServer>[TestServer.named('Creative', index: 3)],
    );
    now.row('GC time').tap();
    now.tester.go(const NowPlace('s4'));
    now.tester.wait();
    expect(now.lead, 'Healthy');
    expect(now.dockTitle, 'Incident score');
    now.tester.go(const NowPlace('s1'));
    now.tester.wait();
    expect(now.lead, startsWith('Critical for '));
  });

  test('should build no list again for a new value', () {
    final NowPage now = NowPage();
    final PageBuilds builds = now.page.buildsDuring(
      () => now.tester.wait(const Duration(seconds: 2)),
    );
    expect(builds.of<ProblemList>(), 0);
    expect(builds.of<EarlierList>(), 0);
    expect(builds.of<TickChart>(), 0);
    expect(builds.of<Vitals>(), 0);
    expect(builds.of<ScoreDetails>(), 0);
  });
}
