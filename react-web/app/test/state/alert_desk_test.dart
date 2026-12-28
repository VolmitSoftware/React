import 'dart:convert';

import 'package:react_web/model/alert.dart';
import 'package:react_web/model/alert_thresholds.dart';
import 'package:react_web/state/alert_desk.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  late TestServer survival;
  late ScreenTester tester;
  late AlertDesk desk;

  void open(List<TestServer> servers, {Map<String, String>? kept}) {
    tester = ScreenTester.open(
      host: TestHost(
        servers: servers,
        address: '/fleet',
        kept: kept ?? const <String, String>{},
      ),
    );
    desk = tester.console.alerts;
    tester.wait(const Duration(seconds: 4));
  }

  List<String> openKeys() => <String>[
    for (final FleetAlert alert in desk.open) alert.key,
  ];

  /// Survival is fine until something is set.
  setUp(() {
    survival = TestServer.named('Survival')
      ..set('incident-score', 5)
      ..set('gc-time-percent', 1);
  });

  test('should be empty while every value is within its limit', () {
    open(<TestServer>[survival]);
    expect(openKeys(), isEmpty);
    expect(desk.worstOf('s1'), isNull);
  });

  test('should know the moment when it sees an alert begin', () {
    open(<TestServer>[survival]);
    survival.set('ticks-per-second', 6);
    tester.wait(const Duration(seconds: 4));
    expect(openKeys(), <String>['s1/ticks-per-second']);
    expect(desk.open.single.severity, AlertSeverity.critical);
    expect(desk.onsetOf(desk.open.single).exact, isTrue);
  });

  test('should ask the server since when what it finds has been so', () {
    // The recorded trouble began 38 minutes before the page opens.
    open(<TestServer>[
      TestServer.named('Survival', health: ServerHealth.critical),
    ]);
    final FleetAlert tps = desk.open.firstWhere(
      (FleetAlert alert) => alert.metricId == 'ticks-per-second',
    );
    final Duration age = ScreenTester.openedAt.difference(desk.onsetOf(tps).at);
    expect(desk.onsetOf(tps).exact, isTrue);
    expect(age.inMinutes, inInclusiveRange(30, 40));
  });

  test('should say "or longer" when nothing is stored', () {
    survival = TestServer.named('Survival', health: ServerHealth.critical)
      ..faults['metrics/history'] = (404, 'not_found');
    open(<TestServer>[survival]);
    expect(desk.onsetOf(desk.open.first).exact, isFalse);
  });

  test('should put aside, bring back, and remember it for the next visit', () {
    survival.set('ticks-per-second', 6);
    open(<TestServer>[survival]);
    final FleetAlert alert = desk.open.single;
    tester.page.run(() => tester.console.acknowledge(<FleetAlert>[alert]));
    expect(openKeys(), isEmpty);
    expect(desk.acknowledged.single.key, alert.key);
    tester.page.button('Undo').tap();
    expect(openKeys(), hasLength(1));
    tester.page.run(() => desk.acknowledge(<FleetAlert>[alert]));

    final Map<String, String> kept = tester.host.kept.values;
    survival = TestServer.named('Survival')
      ..set('incident-score', 5)
      ..set('gc-time-percent', 1)
      ..set('ticks-per-second', 6);
    open(<TestServer>[survival], kept: kept);
    expect(openKeys(), isEmpty);
    expect(desk.acknowledged, hasLength(1));
  });

  test('should raise an acknowledged alert again once it had ended', () {
    survival.set('ticks-per-second', 6);
    open(<TestServer>[survival]);
    tester.page.run(() => desk.acknowledge(desk.open.toList()));
    survival.set('ticks-per-second', 20);
    tester.wait(const Duration(seconds: 4));
    expect(desk.acknowledged, isEmpty);
    survival.set('ticks-per-second', 6);
    tester.wait(const Duration(seconds: 4));
    expect(openKeys(), hasLength(1));
  });

  test('should count a server once that is saved twice', () {
    survival.set('ticks-per-second', 6);
    final Map<String, Object?> saved = survival.credential.toJson();
    open(
      <TestServer>[survival],
      kept: <String, String>{
        FleetManager.storageKey: jsonEncode(<Object?>[
          saved,
          <String, Object?>{...saved, 'id': 's1-again', 'label': 'Again'},
        ]),
      },
    );
    expect(openKeys(), hasLength(1));
    // Each of the two entries has it, the total does not.
    expect(desk.of('s1'), hasLength(1));
    expect(desk.of('s1-again'), hasLength(1));
  });

  test('should follow a new limit at once, with a way back', () {
    survival.set('tick-time', 45);
    open(<TestServer>[survival]);
    expect(openKeys(), isEmpty);
    late final void Function() back;
    tester.page.run(
      () => back = desk.setLimits(const AlertThresholds(msptWarn: 20)).run,
    );
    expect(openKeys(), <String>['s1/tick-time']);
    tester.page.run(back);
    expect(openKeys(), isEmpty);
    expect(desk.limits.msptWarn, 50);
  });

  test('should put critical ones first and then the oldest', () {
    open(<TestServer>[survival]);
    survival.set('tick-time', 90);
    tester.wait(const Duration(seconds: 6));
    survival.set('gc-time-percent', 40);
    tester.wait(const Duration(seconds: 6));
    survival.set('ticks-per-second', 6);
    tester.wait(const Duration(seconds: 6));
    expect(openKeys(), <String>[
      's1/ticks-per-second',
      's1/tick-time',
      's1/gc-time-percent',
    ]);
  });
}
