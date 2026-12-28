import 'package:arcane_ui/workbench.dart' show WorkTone;
import 'package:react_web/model/alert.dart';
import 'package:react_web/model/onset.dart';
import 'package:react_web/state/problem_desk.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  ScreenTester open(ServerHealth health) {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[TestServer.named('Survival', health: health)],
      address: '/server/s1',
    );
    tester.wait(const Duration(seconds: 4));
    return tester;
  }

  ProblemDesk deskOf(ScreenTester tester) {
    final ProblemDesk desk = tester.console.problemsOf(
      tester.console.stage.server!,
    );
    tester.page.run(desk.hold);
    tester.wait(const Duration(seconds: 1));
    return desk;
  }

  test('should join an alert with the incident that is about it', () {
    final ScreenTester tester = open(ServerHealth.critical);
    final ProblemDesk desk = deskOf(tester);
    final Problem tick = desk.open.firstWhere(
      (Problem problem) => problem.incident != null && problem.alert != null,
    );
    // Its server wrote it down a while after the value had passed the limit.
    final Onset passed = tester.console.alerts.onsetOf(tick.alert!);
    expect(passed.at.isBefore(tick.incident!.startedAt), isTrue);
    expect(tick.since, passed);
    // It is not there a second time.
    expect(
      desk.open.where((Problem each) => each.incident?.id == tick.incident!.id),
      hasLength(1),
    );
    expect(problemIn(desk.open, tick.incident!.id), same(tick));
    expect(problemIn(desk.open, tick.id), same(tick));
  });

  test('should put critical problems first and then the oldest', () {
    final ProblemDesk desk = deskOf(open(ServerHealth.critical));
    final List<bool> critical = <bool>[
      for (final Problem each in desk.open) each.tone == WorkTone.problem,
    ];
    expect(critical.first, isTrue);
    expect(critical.lastIndexOf(true), lessThan(critical.indexOf(false)));
  });

  test('should move what is put aside under the earlier ones', () {
    final ScreenTester tester = open(ServerHealth.critical);
    final ProblemDesk desk = deskOf(tester);
    final Problem first = desk.open.firstWhere(
      (Problem problem) => problem.alert != null,
    );
    tester.page.run(
      () => tester.console.acknowledge(<FleetAlert>[first.alert!]),
    );
    expect(desk.open.map((Problem each) => each.id), isNot(contains(first.id)));
    expect(problemIn(desk.earlier, first.id)!.acknowledged, isTrue);
  });

  test('should keep what was wrong while the server is silent', () {
    final TestServer server = TestServer.named(
      'Survival',
      health: ServerHealth.critical,
    );
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[server],
      address: '/server/s1/metrics',
    );
    tester.wait(const Duration(seconds: 4));
    final ProblemDesk desk = deskOf(tester);
    final List<Problem> before = desk.open;
    expect(
      before.where((Problem each) => each.alert != null),
      hasLength(greaterThan(1)),
    );
    server.down = true;
    tester.wait(const Duration(seconds: 20));
    expect(desk.open, same(before));

    server.down = false;
    tester.wait(const Duration(seconds: 40));
    expect(desk.open, isNot(same(before)));
    expect(desk.open, hasLength(before.length));
  });

  test('should name when an earlier incident ended', () {
    final ProblemDesk desk = deskOf(open(ServerHealth.healthy));
    expect(desk.open, isEmpty);
    expect(desk.earlier, isNotEmpty);
    for (final Problem each in desk.earlier) {
      expect(each.endedAt, isNotNull);
    }
  });
}
