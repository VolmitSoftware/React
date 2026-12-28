import 'package:test/test.dart';

import '../../support/screen_tester.dart';

void main() {
  late TestServer survival;
  late TestServer creative;
  late TestServer down;

  ScreenTester open({String address = '/fleet'}) {
    survival = TestServer.named('Survival', health: ServerHealth.critical);
    creative = TestServer.named('Creative', index: 3);
    down = TestServer.named('Minigames', index: 1)..down = true;
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[survival, creative, down],
      address: address,
    );
    tester.wait(const Duration(seconds: 5));
    return tester;
  }

  List<String> order(ScreenTester tester) => <String>[
    for (final PageFind row
        in tester.page.role('main').role('group', 'Servers').link().all)
      row.name.split(',').first,
  ];

  PageFind row(ScreenTester tester, String name) =>
      tester.page.role('main').link(RegExp('^$name,'));

  test('should rank by the chosen metric with the best one first', () {
    final ScreenTester tester = open();
    tester.page.role('combobox', 'Compare').choose('TPS');
    tester.wait();
    expect(tester.address, '/fleet?compare=ticks-per-second');
    expect(order(tester), <String>['Creative', 'Survival', 'Minigames']);
    expect(row(tester, 'Creative').name, contains('TPS 1. 20'));
    expect(row(tester, 'Survival').name, contains('TPS 2. '));
    expect(row(tester, 'Minigames').name, contains('TPS no value'));
    // The arrow speaks of the values, and turns them round when pressed.
    tester.page.button('TPS, descending').tap();
    expect(order(tester), <String>['Survival', 'Creative', 'Minigames']);
  });

  test('should put the lowest first where lower is better', () {
    final ScreenTester tester = open(address: '/fleet?compare=tick-time');
    expect(order(tester).first, 'Creative');
    expect(row(tester, 'Creative').name, contains('Tick time 1. '));
  });

  test('should give no rank for a metric that has no better side', () {
    final ScreenTester tester = open(address: '/fleet?compare=chunks');
    expect(row(tester, 'Creative').name, isNot(contains('1. ')));
    expect(row(tester, 'Minigames').name, contains('Chunks no value'));
  });

  test('should go back to the order by need', () {
    final ScreenTester tester = open(address: '/fleet?compare=chunks');
    tester.page.role('combobox', 'Compare').choose('Compare');
    tester.wait();
    expect(tester.address, '/fleet');
    expect(order(tester), <String>['Minigames', 'Survival', 'Creative']);
  });

  test('should take an unknown metric of an address as none', () {
    final ScreenTester tester = open(address: '/fleet?compare=nothing');
    expect(tester.page.role('combobox', 'Compare').value, 'Compare');
    expect(order(tester).first, 'Minigames');
  });
}
