import 'package:react_web/routes/place.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  ScreenTester open({String address = '/server/s1'}) {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[
        TestServer.named('Survival'),
        TestServer.named('Creative', index: 3),
      ],
      address: address,
    );
    tester.wait(const Duration(seconds: 3));
    return tester;
  }

  void press(ScreenTester tester, String keys) {
    tester.page.press(keys);
    tester.wait();
  }

  test('should walk through the servers and stop at both ends', () {
    final ScreenTester tester = open(address: '/server/s1/map');
    press(tester, 'Alt+ArrowDown');
    expect(tester.address, '/server/s4/map');
    press(tester, 'Alt+ArrowDown');
    expect(tester.address, '/server/s4/map');
    press(tester, 'Alt+ArrowUp');
    press(tester, 'Alt+ArrowUp');
    expect(tester.address, '/fleet');
  });

  test('should walk through the places and read the new heading', () {
    final ScreenTester tester = open();
    press(tester, 'Alt+Shift+ArrowDown');
    expect(tester.address, '/server/s1/metrics');
    expect(tester.page.focused.name, 'Metrics, Survival');
    press(tester, 'Alt+Shift+ArrowUp');
    press(tester, 'Alt+Shift+ArrowUp');
    expect(tester.address, '/server/s1');
  });

  test('should leave the keys of a text to its field', () {
    final ScreenTester tester = open(address: '/server/s1/map');
    press(tester, 'Mod+k');
    press(tester, 'Alt+ArrowDown');
    expect(tester.address, '/server/s1/map');
  });

  test('should list every key and run the one that is chosen', () {
    final ScreenTester tester = open();
    press(tester, 'F1');
    final PageFind dialog = tester.page.dialog('Shortcuts');
    dialog.heading('Everywhere').mustExist();
    dialog.button(RegExp('^Server below')).tap();
    tester.wait();
    expect(tester.address, '/server/s4');
    dialog.mustBeGone();
  });

  test('should do nothing under a dialog', () {
    final ScreenTester tester = open();
    press(tester, 'F1');
    press(tester, 'Alt+ArrowDown');
    expect(tester.address, '/server/s1');
  });

  test('should put the heading of the place behind the first Tab stop', () {
    final ScreenTester tester = open();
    tester.go(const TuningPlace('s1'));
    tester.page.button('Skip to content').tap();
    expect(tester.page.focused.name, 'Tuning, Survival');
  });
}
