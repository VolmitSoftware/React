import 'package:react_web/routes/place.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  ScreenTester open(
    List<TestServer> servers, {
    String address = '/settings',
    double width = 1600,
  }) {
    final ScreenTester tester = ScreenTester.open(
      servers: servers,
      address: address,
      width: width,
      hovers: width > 760,
    );
    tester.wait(const Duration(seconds: 3));
    return tester;
  }

  test('should lead from a critical alert to the server', () {
    final ScreenTester tester = open(<TestServer>[
      TestServer.named('Survival', health: ServerHealth.critical),
      TestServer.named('Creative', index: 3),
    ]);
    tester.page.text(RegExp(r'critical alerts? on Survival')).mustExist();
    tester.page.button('Open').tap();
    tester.wait();
    expect(tester.address, startsWith('/server/s1?problem='));
    // It has done its work, also for the places that come after.
    tester.page.text(RegExp(r'critical alerts? on Survival')).mustBeGone();
    tester.go(const SettingsPlace());
    tester.page.text(RegExp(r'critical alerts? on Survival')).mustBeGone();
  });

  test('should keep its line while a person looks around', () {
    final ScreenTester tester = open(<TestServer>[
      TestServer.named('Survival', health: ServerHealth.critical),
      TestServer.named('Creative', index: 3),
    ], address: '/server/s1');
    final PageFind strip = tester.page.text(RegExp('critical alerts? on Surv'));
    strip.mustBeGone();
    for (final Place place in <Place>[
      const NowPlace('s4'),
      const ServersPlace(),
      const NowPlace('s1'),
      const AlertsPlace(),
    ]) {
      tester.go(place);
      strip.mustExist();
    }
  });

  test('should acknowledge the critical alerts it is closed for', () {
    final ScreenTester tester = open(<TestServer>[
      TestServer.named('Survival', health: ServerHealth.critical),
    ]);
    final int before = tester.console.alerts.open.length;
    tester.page.button('Dismiss').tap();
    tester.wait();
    expect(tester.console.alerts.open.length, lessThan(before));
    tester.page.text(RegExp(r'critical alerts? on Survival')).mustBeGone();
    tester.page.button('Undo').tap();
    tester.wait();
    expect(tester.console.alerts.open, hasLength(before));
    tester.page.text(RegExp(r'critical alerts? on Survival')).mustExist();
  });

  test('should say when a server went silent and ask it again', () {
    final TestServer survival = TestServer.named('Survival');
    final ScreenTester tester = open(<TestServer>[
      survival,
    ], address: '/server/s1');
    survival.down = true;
    tester.wait(const Duration(seconds: 30));
    tester.page
        .text(RegExp(r'^Survival has not answered since 14:30\.$'))
        .mustExist();
    // The last values stay on screen.
    tester.page.heading('Now, Survival').mustExist();
    survival.down = false;
    tester.page.button('Try now').tap();
    tester.wait(const Duration(seconds: 1));
    tester.page.text(RegExp('has not answered')).mustBeGone();
    tester.page.button('Online').mustExist();
  });

  test('should keep an ended pairing closed for the next visit', () {
    List<TestServer> servers() => <TestServer>[
      TestServer.named('Survival'),
      TestServer.named('Old', index: 1, ended: 'token_revoked'),
    ];
    final ScreenTester tester = open(servers());
    tester.page.text('The pairing with Old ended.').mustExist();
    tester.page.button('Dismiss').tap();
    tester.wait();
    tester.page.text('The pairing with Old ended.').mustBeGone();
    final ScreenTester next = ScreenTester.open(
      host: TestHost(
        servers: servers(),
        address: '/settings',
        kept: tester.host.kept.values,
      ),
    );
    next.wait(const Duration(seconds: 3));
    next.page.text('The pairing with Old ended.').mustBeGone();
  });

  test('should show the rest behind the first one', () {
    final ScreenTester tester = open(<TestServer>[
      TestServer.named('Survival', health: ServerHealth.critical),
      TestServer.named('Old', index: 1, ended: 'token_revoked'),
      TestServer.named('Gone', index: 2)..down = true,
    ]);
    tester.wait(const Duration(seconds: 20));
    tester.page.text('The pairing with Old ended.').mustBeGone();
    tester.page.button('2 more').tap();
    tester.wait();
    tester.page.text('The pairing with Old ended.').mustExist();
    tester.page.text('Gone does not answer.').mustExist();
    tester.page.button('Show one').tap();
    tester.wait();
    tester.page.text('The pairing with Old ended.').mustBeGone();
    tester.page.mustBeSound();
  });

  test('should keep its tools beside the words on a phone', () {
    final ScreenTester tester = open(<TestServer>[
      TestServer.named('Survival', health: ServerHealth.critical),
      TestServer.named('Old', index: 1, ended: 'token_revoked'),
    ], width: 390);
    tester.page.role('note', RegExp('critical alerts? on Surv')).mustExist();
    tester.page.button('1 more').tap();
    tester.wait();
    tester.page.role('note', 'The pairing with Old ended.').mustExist();
    tester.page.button('Show one').tap();
    tester.wait();
    tester.page.role('note', 'The pairing with Old ended.').mustBeGone();
    tester.page.button('Open').tap();
    tester.wait();
    expect(tester.address, startsWith('/server/s1?problem='));
    tester.page.mustBeSound();
  });

  test('should say a very long name short', () {
    final ScreenTester tester = open(<TestServer>[
      TestServer.named('Survival ${'x' * 300}', health: ServerHealth.critical),
    ]);
    final String said = tester.page
        .text(RegExp('critical alerts? on Survival'))
        .words;
    expect(said.length, lessThan(90));
    expect(said, contains('…'));
  });

  test('should leave to the list of servers what its rows say', () {
    final ScreenTester tester = open(<TestServer>[
      TestServer.named('Survival', health: ServerHealth.critical),
      TestServer.named('Old', index: 1, ended: 'token_revoked'),
    ], address: '/fleet');
    tester.page.button('Dismiss').mustBeGone();
    tester.go(const AlertsPlace());
    tester.page.text('The pairing with Old ended.').mustExist();
  });

  test('should hand out an unreadable list before it starts empty', () {
    final ScreenTester tester = ScreenTester.open(
      kept: const <String, String>{FleetManager.storageKey: '[{"broken":'},
      address: '/fleet',
    );
    tester.page.text('The saved server list could not be read.').mustExist();
    tester.page.button('Save a copy').tap();
    tester.wait();
    expect(
      String.fromCharCodes(tester.host.saved['react-servers.json']!),
      '[{"broken":',
    );
    expect(tester.host.kept.read(FleetManager.storageKey), '[{"broken":');
    tester.page.button('Start empty').tap();
    tester.wait();
    tester.page.text('The saved server list could not be read.').mustBeGone();
  });
}
