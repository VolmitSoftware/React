import 'package:react_web/model/alert.dart';
import 'package:react_web/routes/addresses.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/state/alert_store.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const Duration _answers = Duration(seconds: 5);

ScreenTester _open(
  List<TestServer> servers, {
  String address = '/alerts',
  double width = 1600,
  bool hovers = true,
  Map<String, String> kept = const <String, String>{},
}) {
  final ScreenTester tester = ScreenTester.open(
    servers: servers,
    address: address,
    width: width,
    hovers: hovers,
    kept: kept,
  );
  tester.wait(_answers);
  return tester;
}

extension on ScreenTester {
  PageFind get main => page.role('main');

  /// Title and server of each alert that shows, from the top.
  List<String> get rows => <String>[
    for (final PageFind row in main.role('group', 'Alerts').link().all)
      row.name.split(',').take(2).join(','),
  ];

  PageFind row(String name) => main.link(RegExp('^$name,'));
}

void main() {
  late TestServer survival;
  late TestServer creative;
  setUp(() {
    survival = TestServer.named('Survival', health: ServerHealth.critical);
    creative = TestServer.named('Creative', index: 3);
  });

  test('should list each alert, critical ones first, and open its server', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    final int count = tester.console.alerts.open.length;
    expect(count, greaterThan(2));
    expect(tester.rows, hasLength(count));
    expect(tester.rows.first, startsWith('Low TPS, '));
    expect(tester.rows.first, contains('Survival'));
    expect(tester.row('Low TPS').name, contains('limit 10'));
    tester.row('Low TPS').tap();
    tester.wait();
    expect(tester.address, '/server/s1?problem=ticks-per-second');
    tester.page.mustBeSound();
  });

  test('should read a value and its limit from the right in Hebrew', () {
    final ScreenTester tester = ScreenTester.open(
      host: TestHost(
        servers: <TestServer>[survival],
        address: '/alerts',
        languages: <String>['he-IL'],
      ),
      width: 390,
    )..wait(_answers);
    final String value = tester.page
        .widgets<StyledBox>()
        .expand((StyledBox box) => box.children.whereType<TextRun>())
        .map((TextRun run) => run.text)
        .firstWhere(
          (String text) => text.contains(' ms') && text.contains('גבול'),
        );
    expect(value, matches('^\u2066.*\\d ms\u2069, גבול \\d+\$'));
    expect(readingOf(tester.page, value), isNull);
  });

  test('should put an alert aside everywhere, and take that back', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    final int count = tester.console.alerts.open.length;
    tester.row('Low TPS').hover();
    tester.main.button('Acknowledge, Low TPS, Survival').tap();
    tester.wait();
    tester.page.text('Acknowledged Low TPS on Survival').mustExist();
    tester.row('Low TPS').mustBeGone();
    expect(tester.console.alerts.open, hasLength(count - 1));
    expect(
      tester.main.button(RegExp('^Acknowledged')).isExpanded,
      isFalse,
      reason: 'The fold stays closed.',
    );
    tester.page.button('Undo').tap();
    tester.wait();
    tester.row('Low TPS').mustExist();
  });

  test('should put the alert with the focus aside by its key', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    final List<String> before = tester.rows;
    tester.row('Low TPS').focus();
    tester.page.press('a');
    tester.wait();
    expect(tester.rows, before.skip(1));
    expect(
      tester.page.focused.name,
      startsWith(before[1].split(',').first),
      reason: 'The next alert has the focus.',
    );
    tester.page.press('a');
    tester.wait();
    expect(tester.rows, before.skip(2));
  });

  test('should open an acknowledged alert again', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.row('Low TPS').hover();
    tester.main.button('Acknowledge, Low TPS, Survival').tap();
    tester.wait();
    tester.main.button(RegExp('^Acknowledged')).tap();
    tester.wait();
    tester.row('Low TPS').hover();
    tester.main.button('Open again, Low TPS, Survival').tap();
    tester.wait();
    tester.main.button(RegExp('^Acknowledged')).mustBeGone();
    tester.row('Low TPS').mustExist();
  });

  test('should acknowledge all that show, and no others', () {
    final TestServer second = TestServer.named(
      'Events',
      index: 1,
      health: ServerHealth.critical,
    );
    final ScreenTester tester = _open(<TestServer>[survival, second]);
    final int all = tester.console.alerts.open.length;
    tester.main.role('combobox', 'Server').choose('Survival');
    tester.wait();
    expect(tester.address, '/alerts?server=s1');
    final int shown = tester.rows.length;
    expect(shown, lessThan(all));
    tester.main.button('More actions').tap();
    tester.wait();
    tester.page.menuItem('Acknowledge all $shown').tap();
    tester.wait();
    expect(tester.console.alerts.open, hasLength(all - shown));
    tester.page.text('No open alerts on Survival').mustExist();
    tester.page.button('Show all').tap();
    tester.wait();
    expect(tester.address, '/alerts');
    expect(tester.rows, hasLength(all - shown));
    tester.page.button('Undo').tap();
    tester.wait();
    expect(tester.rows, hasLength(all));
  });

  test('should offer to pair without a server', () {
    final ScreenTester tester = _open(const <TestServer>[]);
    tester.main.field('Pairing link').mustExist();
    tester.main.role('combobox').mustBeGone();
    expect(tester.address, '/alerts');
  });

  test('should count what the filters leave', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    final int critical = tester.console.alerts.open
        .where((FleetAlert alert) => alert.severity == AlertSeverity.critical)
        .length;
    tester.main.text('$critical critical').mustExist();
    tester.main.text(RegExp(r'^\d+ warnings?$')).mustExist();
    tester.go(placeAt(Uri.parse('/alerts?severity=critical')));
    tester.main.text('$critical critical').mustExist();
    tester.main.text(RegExp(r'^\d+ warnings?$')).mustBeGone();
    tester.go(placeAt(Uri.parse('/alerts?server=s4')));
    tester.main.text(RegExp('^\\d+ critical')).mustBeGone();
    tester.main.text(RegExp('^No open alerts')).mustExist();
  });

  test('should filter by severity and server in the address', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.main.role('combobox', 'Severity').choose('Critical');
    tester.wait();
    expect(tester.address, '/alerts?severity=critical');
    expect(
      tester.rows,
      hasLength(
        tester.console.alerts.open
            .where((FleetAlert alert) => alert.severity.name == 'critical')
            .length,
      ),
    );
    tester.main.role('combobox', 'Server').choose('Creative');
    tester.wait();
    tester.page.text('No critical alerts on Creative').mustExist();
  });

  test('should drop a server that is not saved from the address', () {
    final ScreenTester tester = _open(<TestServer>[
      survival,
      creative,
    ], address: '/alerts?severity=critical&server=gone');
    expect(tester.address, '/alerts?severity=critical');
    expect(tester.rows, isNotEmpty);
    tester.go(const AlertsPlace(server: 's1'));
    tester.wait();
    expect(tester.address, '/alerts?server=s1');
    tester.page.run(() => tester.console.fleet.remove('s1'));
    tester.wait();
    expect(tester.address, '/alerts');
  });

  test('should say that nothing is wrong and lead to the limits', () {
    final ScreenTester tester = _open(<TestServer>[creative]);
    tester.main.text('No open alerts').first.mustExist();
    tester.main.button('Limits').tap();
    tester.wait();
    expect(tester.address, '/settings?tab=alerts');
    tester.page.role('spinbutton', 'Tick time, warning above').mustExist();
  });

  test('should tell no alerts from no answer', () {
    survival.delay = const Duration(seconds: 3);
    creative.delay = const Duration(seconds: 3);
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[survival, creative],
      address: '/alerts',
    );
    tester.page.text('Waiting for the first values from 2 servers').mustExist();
    survival
      ..delay = Duration.zero
      ..down = true;
    creative
      ..delay = Duration.zero
      ..down = true;
    tester.wait(const Duration(seconds: 90));
    tester.page.text('No server answers. Alerts need live values.').mustExist();
    tester.main.button('Servers').tap();
    tester.wait();
    expect(tester.address, '/fleet');
  });

  test('should warn by the limits of this browser', () {
    final ScreenTester tester = _open(
      <TestServer>[creative],
      kept: <String, String>{AlertStore.thresholdsKey: '{"msptWarn": 5}'},
    );
    expect(tester.rows, <String>['Tick time, Server Creative']);
    expect(tester.row('Tick time').name, contains('limit 5'));
  });

  test('should keep the tools of a row in its menu without a pointer', () {
    final ScreenTester tester = _open(
      <TestServer>[survival, creative],
      width: 390,
      hovers: false,
    );
    final int count = tester.rows.length;
    tester.main.button('More actions, Low TPS, Survival').tap();
    tester.wait();
    tester.page.menuItem('Acknowledge').tap();
    tester.wait();
    expect(tester.console.alerts.open, hasLength(count - 1));
    tester.page.mustBeSound();
  });
}
