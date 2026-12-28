import 'package:react_web/routes/place.dart';
import 'package:react_web/state/layout_store.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

TestServer _survival({void Function(Map<String, Object?>)? change}) =>
    TestServer.named('Survival', change: change);
TestServer _creative() => TestServer.named('Creative', index: 3);

/// Every kind of address and the heading there. What the middle holds is
/// tested with its screen.
const List<(String, String)> _places = <(String, String)>[
  ('/', 'Servers'),
  ('/fleet', 'Servers'),
  ('/alerts', 'Alerts'),
  ('/pair', 'Pair a server'),
  ('/settings', 'Settings'),
  ('/server/s1', 'Now, Survival'),
  ('/server/s1/metrics', 'Metrics, Survival'),
  ('/server/s1/map', 'Map, Survival'),
  ('/server/s1/profiler', 'Profiler, Survival'),
  ('/server/s1/profiler?tab=snapshots', 'Profiler, Survival'),
  ('/server/s1/profiler/snapshot/abc', 'Profiler, Survival'),
  ('/server/s1/console', 'Console, Survival'),
  ('/server/s1/plugins', 'Plugins, Survival'),
  ('/server/s1/plugins?tab=packs', 'Plugins, Survival'),
  ('/server/s1/plugins?tab=packs&pack=new', 'API packs, Survival'),
  ('/server/s1/tuning', 'Tuning, Survival'),
];

void main() {
  group('Places', () {
    for (final (String address, String heading) in _places) {
      test('should show $heading at $address', () {
        final ScreenTester tester = ScreenTester.open(
          servers: <TestServer>[_survival(), _creative()],
          address: address,
        );
        tester.page.role('main').heading(heading).mustExist();
        tester.page.mustBeSound();
      });
    }

    test('should offer to pair the first server where none is saved', () {
      final ScreenTester tester = ScreenTester.open();
      tester.page.heading('Pair a server').mustExist();
      tester.page.button('Online').mustBeGone();
      tester.page.mustBeSound();
    });

    test('should say what an unknown address is and lead to the servers', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival()],
        address: '/nowhere/at/all',
      );
      tester.page.text('No page at this address').mustExist();
      tester.page.role('main').link('Servers').tap();
      expect(tester.address, '/fleet');
    });

    test('should follow back and forward', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival()],
        address: '/server/s1',
      );
      tester.page.link('Metrics').tap();
      tester.wait();
      tester.page.link('Map').tap();
      tester.wait();
      expect(tester.address, '/server/s1/map');
      tester.page.run(() => tester.host.history.back());
      tester.wait();
      expect(tester.address, '/server/s1/metrics');
      tester.page.heading('Metrics, Survival').mustExist();
    });

    test('should name the place and the open problems in the title', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[
          TestServer.named('Survival', health: ServerHealth.critical),
        ],
        address: '/server/s1',
      );
      tester.wait(const Duration(seconds: 3));
      final int count = tester.console.alerts.open.length;
      expect(count, greaterThan(1));
      expect(
        tester.host.description!.title,
        '($count) Now, Survival · React Web',
      );
    });
  });

  group('Side column', () {
    test('should list the servers with their state and lead to them', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival(), _creative()],
        address: '/server/s1/map',
      );
      tester.wait(const Duration(seconds: 3));
      final PageFind side = tester.page.role('navigation', 'Servers');
      side.link(RegExp(r'^Survival, Healthy, [\d.]+ TPS$')).mustExist();
      side.link(RegExp('^Creative, Healthy')).tap();
      tester.wait();
      // The same place of the other server.
      expect(tester.address, '/server/s4/map');
    });

    test('should show a proxy only what a proxy has', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[TestServer.proxy('Network')],
        address: '/server/s8',
      );
      tester.wait(const Duration(seconds: 3));
      final PageFind side = tester.page.role('navigation', 'Servers');
      side.link('Metrics').mustExist();
      side.link('Console').mustExist();
      side.link('Map').mustBeGone();
      side.link('Tuning').mustBeGone();
    });

    test('should hide with its key and stay hidden for the next visit', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival()],
        address: '/server/s1',
      );
      tester.page.press('Mod+b');
      tester.wait();
      tester.page.role('navigation', 'Servers').mustBeGone();
      tester.page.button('Show servers').mustExist();
      final ScreenTester next = ScreenTester.open(
        host: TestHost(
          servers: <TestServer>[_survival()],
          address: '/server/s1',
          kept: tester.host.kept.values,
        ),
      );
      next.page.role('navigation', 'Servers').mustBeGone();
      next.page.button('Show servers').tap();
      next.wait();
      next.page.role('navigation', 'Servers').mustExist();
    });

    test('should be a drawer on a phone that closes with a choice', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival(), _creative()],
        address: '/server/s1',
        width: 390,
        height: 844,
        hovers: false,
      );
      tester.page.role('navigation', 'Servers').mustBeGone();
      tester.page.button('Survival, Show servers').tap();
      tester.wait();
      final PageFind side = tester.page.role('navigation', 'Servers');
      side.link('Metrics').tap();
      tester.wait();
      expect(tester.address, '/server/s1/metrics');
      side.mustBeGone();
      tester.page.mustBeSound();
    });

    test('should not be there without a server', () {
      final ScreenTester tester = ScreenTester.open(address: '/settings');
      tester.page.role('navigation', 'Servers').mustBeGone();
      tester.page.button(RegExp('servers\$')).mustBeGone();
      tester.page.link('React Web').mustExist();
    });

    test('should narrow a long list by name', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[
          for (int index = 0; index < 10; index++)
            TestServer.named('Realm ${index + 1}', index: index),
        ],
        address: '/fleet',
      );
      final PageFind side = tester.page.role('navigation', 'Servers');
      side.field('Search servers').type('realm 7');
      tester.wait();
      side.link(RegExp('Realm 7')).mustExist();
      side.link(RegExp('Realm 3')).mustBeGone();
    });
  });

  group('Dock', () {
    test('should hide with its key, by the place that it belongs to', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival()],
        address: '/server/s1',
      );
      tester.page.role('complementary').mustExist();
      tester.page.press('Mod+j');
      tester.wait();
      tester.page.role('complementary').mustBeGone();
      expect(tester.console.layout.dockOpen('now', otherwise: true), isFalse);
      tester.page.press('Mod+j');
      tester.wait();
      tester.page.role('complementary').mustExist();
    });

    test('should have a button that brings it back', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival()],
        address: '/server/s1',
      );
      final PageFind button = tester.page.button('Show or hide the details');
      expect(button.isPressed, isTrue);
      // The one button in the header is enough where it stays in sight.
      tester.page.button('Hide details').mustBeGone();
      button.tap();
      tester.wait();
      tester.page.role('complementary').mustBeGone();
      expect(button.isPressed, isFalse);
      button.tap();
      tester.wait();
      tester.page.role('complementary').mustExist();

      tester.go(const ConsolePlace('s1'));
      button.mustExist();
      // A dock that comes with a row goes with it.
      tester.go(const PluginsPlace('s1'));
      button.mustBeGone();
    });

    test('should be a tab of the content on a phone', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival()],
        address: '/server/s1',
        width: 390,
        height: 844,
        hovers: false,
      );
      tester.page.role('complementary').mustBeGone();
      tester.page.tab().last.tap();
      tester.wait();
      expect(tester.page.tab().last.isSelected, isTrue);
      // The tab goes with the place.
      tester.go(const MetricsPlace('s1'));
      tester.go(const NowPlace('s1'));
      expect(tester.page.tab().first.isSelected, isTrue);
    });

    test('should lie over the content in a window of middle width', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[_survival()],
        address: '/server/s1',
        width: 900,
      );
      tester.page.role('complementary').mustBeGone();
      tester.page.press('Mod+j');
      tester.wait();
      tester.page.button('Hide details').mustExist();
      tester.page.press('Escape');
      tester.wait();
      tester.page.button('Hide details').mustBeGone();
    });
  });

  group('Footer', () {
    test('should name the server, the role and the connection', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[TestServer.named('Survival', role: 'viewer')],
        address: '/server/s1',
      );
      tester.wait(const Duration(seconds: 3));
      final PageFind footer = tester.page.role('contentinfo');
      footer.text('Survival').mustExist();
      footer.text('Viewer, read only').mustExist();
      footer.button('Online').mustExist();
    });

    test('should lead from the number of alerts to them', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[
          TestServer.named('Survival', health: ServerHealth.critical),
        ],
        address: '/server/s1',
      );
      tester.wait(const Duration(seconds: 3));
      final int count = tester.console.alerts.open.length;
      tester.page
          .role('contentinfo')
          .link(count == 1 ? '1 alert' : '$count alerts')
          .tap();
      tester.wait();
      expect(tester.address, '/alerts');
    });
  });

  test('should keep the width that a person gives the columns', () {
    final TestHost host = TestHost(
      servers: <TestServer>[_survival()],
      address: '/server/s1',
    );
    final ScreenTester tester = ScreenTester.open(host: host);
    tester.page.run(() => tester.console.layout.sideWidth = 333);
    expect(LayoutStore(host.kept).sideWidth, 333);
  });
}
