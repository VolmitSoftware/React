import 'package:test/test.dart';

import '../support/screen_tester.dart';

ScreenTester _open(String address, {double width = 1600, bool hovers = true}) =>
    ScreenTester.open(
      servers: <TestServer>[
        TestServer.named('Survival', health: ServerHealth.critical),
        TestServer.named('Creative', index: 3),
      ],
      address: address,
      width: width,
      hovers: hovers,
    )..wait(const Duration(seconds: 5));

void main() {
  test('should go to the title of a place that a row opens, and back', () {
    final ScreenTester tester = _open('/fleet');
    final PageFind row = tester.page.role('main').link(RegExp('^Creative,'));
    row
      ..focus()
      ..press('Enter');
    tester.wait();
    expect(tester.address, '/server/s4');
    expect(tester.page.focused.name, 'Now, Creative');
    tester.page.run(() => tester.host.history.back());
    tester.wait();
    expect(tester.address, '/fleet');
    expect(row.isFocused, isTrue);
  });

  test('should go to the problem that an alert leads to', () {
    final ScreenTester tester = _open('/alerts');
    tester.page.role('main').link(RegExp('^Tick time,'))
      ..focus()
      ..press('Enter');
    tester.wait();
    expect(tester.address, '/server/s1?problem=tick-time');
    expect(tester.page.focused.name, startsWith('Tick time, Value'));
  });

  test('should leave the focus where a person still sees it', () {
    final ScreenTester tester = _open('/server/s1');
    final PageFind metrics = tester.page
        .role('navigation', 'Servers')
        .link('Metrics');
    metrics
      ..focus()
      ..press('Enter');
    tester.wait();
    expect(metrics.isFocused, isTrue);
  });

  test('should take what was typed before Back leaves the place', () {
    final ScreenTester tester = _open('/fleet');
    tester.page.link('Settings').tap();
    tester.wait();
    final PageFind limit = tester.page.role(
      'spinbutton',
      'Tick time, warning above',
    );
    limit
      ..focus()
      ..type('33');
    expect(tester.console.alerts.limits.msptWarn, 50);
    tester.page.run(() => tester.host.history.back());
    tester.wait();
    expect(tester.address, '/fleet');
    expect(tester.console.alerts.limits.msptWarn, 33);
  });

  test('should stay in the header when its button goes', () {
    final ScreenTester tester = _open('/server/s1/tuning?tab=worlds');
    tester.page.role('spinbutton', 'Budget, world').edit('34');
    tester.page.button('Save 1 change')
      ..focus()
      ..press('Enter');
    tester.wait();
    tester.page.button('Save 1 change').mustBeGone();
    expect(tester.page.focused.name, 'Tuning, Survival');

    tester.page.role('spinbutton', 'Budget, world').edit('35');
    tester.page.button('Discard')
      ..focus()
      ..press('Enter');
    tester.wait();
    tester.page.button('Undo')
      ..focus()
      ..press('Enter');
    tester.wait();
    tester.page.button('Undo').mustBeGone();
    expect(tester.page.focused.name, 'Tuning, Survival');
  });

  test('should follow a pick to the tab of its details, and back', () {
    final ScreenTester tester = _open('/server/s1', width: 390, hovers: false);
    final PageFind row = tester.page
        .role('main')
        .button(RegExp('^Tick time, Value'));
    row
      ..focus()
      ..press('Enter');
    tester.wait();
    expect(tester.page.tab('Tick time').isFocused, isTrue);
    tester.page.tab('Problems').tap();
    tester.wait();
    expect(tester.page.tab('Problems').isFocused, isTrue);
  });

  test('should start at the title of details that lie over the place', () {
    final ScreenTester tester = _open('/server/s1/plugins', width: 1000);
    final PageFind row = tester.page.role('main').link(RegExp('^Iris'));
    row
      ..focus()
      ..press('Enter');
    tester.wait();
    expect(tester.page.focused.name, 'Iris');
    tester.page.press('Escape');
    tester.wait();
    expect(row.isFocused, isTrue);
  });
}
