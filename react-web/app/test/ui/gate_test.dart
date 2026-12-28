import 'package:react_web/state/grants.dart';
import 'package:react_web/state/preferences.dart';
import 'package:react_web/ui/ui.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  late TestServer survival;
  late ScreenTester tester;

  void open({String role = 'viewer'}) {
    survival = TestServer.named('Survival', role: role);
    tester = ScreenTester.open(
      servers: <TestServer>[survival],
      address: '/server/s1',
    );
    tester.wait(const Duration(seconds: 3));
  }

  test('should leave a control alone that may be used', () {
    open();
    int runs = 0;
    tester.showPart(
      Gated(
        grant: const Allowed(),
        label: 'Run',
        builder: (bool enabled) =>
            Button(label: 'Run', onPressed: enabled ? () => runs++ : null),
      ),
    );
    tester.page.button('Run').tap();
    expect(runs, 1);
  });

  test('should let the keyboard reach the reason of one that may not', () {
    open();
    tester.showPart(
      Gated(
        grant: const Refused('Needs the Admin role'),
        label: 'Run',
        builder: (bool enabled) =>
            Button(label: 'Run', onPressed: enabled ? () {} : null),
      ),
    );
    final PageFind run = tester.page.button('Run, Needs the Admin role');
    expect(run.isDisabled, isTrue);
    tabTo(tester.page, run);
    expect(tester.page.button('Run').exists, isFalse);
    tester.page.mustBeSound();
  });

  test('should ask again when the connection is lost', () {
    open(role: 'admin');
    tester.showPart(
      GrantBuilder(
        server: tester.console.fleet.sessionFor(survival.id)!,
        need: Need.administer,
        builder: (BuildContext context, Grant grant) => TextRun(switch (grant) {
          Allowed() => 'may',
          Refused(:final String reason) => reason,
        }),
      ),
    );
    tester.page.text('may').mustExist();
    survival.down = true;
    tester.wait(const Duration(seconds: 12));
    tester.page.text('No live connection').mustExist();
    survival.down = false;
    tester.wait(const Duration(seconds: 20));
    tester.page.text('may').mustExist();
  });

  test('should turn to Advanced after a press on the count', () {
    open();
    tester.showPart(const HiddenRows(14));
    tester.page.button('14 more in Advanced').tap();
    expect(tester.console.preferences.mode, ReactorMode.advanced);
  });
}
