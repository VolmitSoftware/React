import 'package:react_web/routes/place.dart';
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:test/test.dart';

import '../../support/screen_tester.dart';
import 'now_page.dart';

/// Gives the server [count] incidents that are over.
void _ended(SampleJson answers, int count) {
  final SampleJson status = answers['incidents']! as SampleJson;
  final List<SampleJson> all = (status['incidents']! as List<Object?>)
      .cast<SampleJson>();
  final SampleJson pattern = all.last;
  status['incidents'] = <Object?>[
    for (int index = 0; index < count; index++)
      <String, Object?>{
        ...pattern,
        'id': 'event-$index',
        'incidentId': 'incident-$index',
        'title': 'Storm $index resolved',
        'phase': 'RESOLVED',
        'occurredAtMs':
            (pattern['occurredAtMs']! as int) - index * 7 * 60 * 1000,
        'startedAtMs': (pattern['startedAtMs']! as int) - index * 7 * 60 * 1000,
      },
  ];
}

void main() {
  test('should list what ended, the latest first, with how long it took', () {
    final NowPage now = NowPage.troubled();
    expect(now.earlier, isNotEmpty);
    expect(now.earlier, everyElement(contains('State Resolved after ')));
    // Its name is that of the trouble, and not of the relief.
    expect(now.earlier.first, isNot(contains(' resolved')));
    now.page.role('group', 'Earlier').button().first.tap();
    now.tester.wait();
    now.dock.text(RegExp('^Resolved after ')).mustExist();
    now.dock.button('Run').mustBeGone();
  });

  test('should show eight that ended and the others on demand', () {
    final NowPage now = NowPage(
      change: (SampleJson answers) => _ended(answers, 13),
    );
    expect(now.earlier, hasLength(8));
    expect(now.earlier.first, startsWith('Storm 0 resolved'));
    now.main.button('Show 5 more').tap();
    expect(now.earlier, hasLength(13));
    now.main.button(RegExp(r'^Show \d')).mustBeGone();
  });

  test('should join an incident with the alert about the same metric', () {
    final NowPage now = NowPage.troubled();
    expect(
      now.problems.where((String row) => row.startsWith('Low TPS')),
      hasLength(1),
    );
    now.row('Low TPS').tap();
    now.tester.wait();
    now.dock.heading('Cause').mustExist();
  });

  test('should keep the list when the incidents cannot be read again', () {
    final NowPage now = NowPage.troubled();
    final int before = now.earlier.length;
    final int open = now.problems.length;
    now.server.faults['incidents'] = (500, 'broken');
    now.tester.wait(const Duration(seconds: 30));
    expect(now.earlier, hasLength(before));
    expect(now.problems, hasLength(open));
    now.main.text(RegExp(r'^From \d\d:\d\d:\d\d$')).mustExist();
  });

  test('should wait until every problem is known before it lists one', () {
    final TestServer server = TestServer.named(
      'Survival',
      health: ServerHealth.critical,
    )..delays['incidents'] = const Duration(seconds: 1);
    final NowPage now = NowPage(
      server: server,
      settles: const Duration(milliseconds: 300),
    );
    now.main.link(RegExp(r'^TPS, \d')).mustExist();
    expect(now.problems, isEmpty);
    now.page.text('Waiting for the first values').mustBeGone();
    now.main.text('No open problems').mustBeGone();
    // The chart would jump down by the height of the list.
    now.main.role('slider').mustBeGone();
    now.tester.wait(const Duration(seconds: 1));
    now.main.role('slider').mustExist();
    expect(now.problems, isNotEmpty);
    expect(now.problems.first, startsWith(now.dockTitle));
  });

  test('should show the last chart of a server that stopped before', () {
    final TestServer server = TestServer.named('Survival');
    final NowPage now = NowPage(server: server, address: '/server/s1/metrics');
    server.down = true;
    now.tester.wait(const Duration(seconds: 40));
    now.page.role('navigation').link(RegExp('^Now')).first.tap();
    now.tester.wait();
    expect(now.tester.address, '/server/s1');
    now.main.role('slider').mustExist();
  });

  test('should not wait long, and add what comes later at the end', () {
    final TestServer server = TestServer.named(
      'Survival',
      health: ServerHealth.critical,
    )..delays['incidents'] = const Duration(seconds: 30);
    final NowPage now = NowPage(
      server: server,
      settles: const Duration(seconds: 4),
    );
    List<String> names() => <String>[
      for (final String row in now.problems) row.split(', ').first,
    ];
    final List<String> before = names();
    final String shown = now.dockTitle;
    expect(before, isNotEmpty);
    expect(now.earlier, isEmpty);
    server.delays.clear();
    now.tester.wait(const Duration(seconds: 12));
    expect(now.earlier, isNotEmpty);
    expect(names().where(before.contains), before);
    expect(now.dockTitle, shown);
  });

  test('should show the problems of the limits without the incidents', () {
    final TestServer server = TestServer.named(
      'Survival',
      health: ServerHealth.critical,
    )..faults['incidents'] = (500, 'broken');
    final NowPage now = NowPage(server: server);
    expect(now.problems, isNotEmpty);
    now.main.text('Could not load the incidents').mustExist();
    server.faults.clear();
    now.main.button('Try again').tap();
    now.tester.wait();
    now.main.text('Could not load the incidents').mustBeGone();
    expect(now.earlier, isNotEmpty);
  });

  test('should say that a role may not see the incidents', () {
    final TestServer server = TestServer.named('Survival')
      ..faults['incidents'] = (403, 'forbidden');
    final NowPage now = NowPage(server: server);
    now.main.text('This account does not have access.').mustExist();
    now.main.button('Try again').mustBeGone();
    now.page.mustBeSound();
  });

  test('should tell the factors with points, and the others in Advanced', () {
    final NowPage simple = NowPage();
    simple.dock.text('Active entity AI').mustExist();
    simple.dock.text('Player ping').mustBeGone();
    simple.dock.button('5 more in Advanced').tap();
    simple.tester.wait();
    simple.dock.text('Player ping').mustExist();
    simple.dock.text(RegExp('more in Advanced')).mustBeGone();
  });

  test('should show the state and the backlog beside the score', () {
    final NowPage now = NowPage();
    now.dock.text('State').mustExist();
    now.dock.text('Normal').mustExist();
    now.dock.text('Backlog').mustExist();
    now.dock.text('Backlog growth').mustExist();
  });

  test('should only show what belongs to the server', () {
    final NowPage now = NowPage(
      change: (SampleJson answers) => _ended(answers, 3),
      others: <TestServer>[TestServer.named('Creative', index: 3)],
    );
    expect(now.earlier, hasLength(3));
    now.tester.go(const NowPlace('s4'));
    now.tester.wait(const Duration(seconds: 2));
    expect(now.earlier.where((String row) => row.startsWith('Storm')), isEmpty);
  });
}
