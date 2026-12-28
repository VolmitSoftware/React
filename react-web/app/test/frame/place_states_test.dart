import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  test('should offer to pair a server that is not saved here', () {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[TestServer.named('Survival')],
      address: '/server/elsewhere/map',
    );
    tester.page.role('main').link('Servers').mustExist();
    tester.page.role('main').link('Pair a server').tap();
    tester.wait();
    expect(tester.address, '/pair');
  });

  test('should ask a server without any values again on request', () {
    final TestServer survival = TestServer.named('Survival')..down = true;
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[survival],
      address: '/server/s1/metrics',
    );
    tester.wait(const Duration(seconds: 6));
    tester.page.text('Survival does not answer').mustExist();
    tester.page.heading('Metrics, Survival').mustExist();
    survival.down = false;
    tester.page.role('main').button('Try now').tap();
    tester.wait();
    tester.page.text('Survival does not answer').mustBeGone();
    tester.page.heading('Metrics, Survival').mustExist();
  });

  test('should offer to pair again where a pairing ended', () {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[
        TestServer.named('Old', ended: 'token_revoked'),
        TestServer.named('Creative', index: 3),
      ],
      address: '/server/s1',
    );
    tester.wait(const Duration(seconds: 3));
    tester.page.heading('Pair Old').mustExist();
    tester.page.text(RegExp(r'^The pairing with Old ended\.')).mustExist();
    tester.page.button('Pairing ended').mustExist();
  });

  test('should say what a proxy does not have', () {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[TestServer.proxy('Network')],
      address: '/server/s8/map',
    );
    tester.wait(const Duration(seconds: 3));
    tester.page.role('main').link('Now').tap();
    tester.wait();
    expect(tester.address, '/server/s8');
    tester.page.heading('Now, Network').mustExist();
  });

  test('should not take a page away while a single request fails', () {
    final TestServer survival = TestServer.named('Survival');
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[survival],
      address: '/server/s1',
    );
    tester.wait(const Duration(seconds: 3));
    survival.faults['metrics'] = (500, 'internal');
    tester.wait(const Duration(seconds: 2));
    tester.page.heading('Now, Survival').mustExist();
    tester.page.text(RegExp('does not answer')).mustBeGone();
    tester.page.text(RegExp('has not answered')).mustBeGone();
  });
}
