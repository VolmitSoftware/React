import 'package:react_web/routes/place.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const Duration _answers = Duration(seconds: 8);

ScreenTester _open(
  TestServer proxy, {
  bool advanced = false,
  double width = 1600,
  bool hovers = true,
}) {
  final ScreenTester tester = ScreenTester.open(
    servers: <TestServer>[proxy],
    address: '/server/${proxy.id}',
    width: width,
    hovers: hovers,
    kept: <String, String>{if (advanced) Preferences.modeKey: 'advanced'},
  );
  tester.wait(_answers);
  return tester;
}

void main() {
  late TestServer proxy;
  setUp(
    () => proxy = TestServer.proxy(
      'Lobby',
      members: <TestServer>[
        TestServer.named('Skyblock', index: 1),
        TestServer.named('Events', index: 2),
      ],
    ),
  );

  PageFind row(ScreenTester tester, String name) =>
      tester.page.role('main').role('group', 'Servers').link(RegExp('^$name,'));

  test('should say how the servers behind the proxy are', () {
    final ScreenTester tester = _open(proxy);
    final PageFind main = tester.page.role('main');
    main.text('3 of 3 servers online').mustExist();
    main.text('83 players').mustExist();
    main.text('2 with React').mustExist();
    expect(
      row(tester, 'Skyblock').name,
      allOf(
        contains('State Healthy'),
        contains('Players 40'),
        contains('Latency 3 ms'),
        contains('TPS 20.0'),
        matches(RegExp(r'Heap in use \d\.\d of 16\.0 GB')),
      ),
    );
    main.button('Address').mustBeGone();
    tester.page.mustBeSound();
  });

  test('should open a server with React through the proxy', () {
    final ScreenTester tester = _open(proxy);
    row(tester, 'Skyblock').tap();
    tester.wait(_answers);
    tester.page.role('contentinfo').text('Skyblock').mustExist();
    expect(tester.address, startsWith('/server/'));
    expect(tester.address, isNot('/server/${proxy.id}'));
  });

  test('should show a server without React, but lead nowhere', () {
    final ScreenTester tester = _open(proxy);
    final PageFind legacy = tester.page
        .role('main')
        .button(RegExp('^legacy, State Online, Players 3'));
    expect(legacy.isDisabled, isTrue);
    legacy.role('img', 'Needs React on that server').first.mustExist();
  });

  test('should show address and platform in Advanced', () {
    final ScreenTester tester = _open(proxy, advanced: true);
    expect(
      row(tester, 'Events').name,
      allOf(contains('Address 127.0.0.1:25568'), contains('Loader Paper')),
    );
  });

  test('should keep the last values when the proxy stops answering', () {
    final ScreenTester tester = _open(proxy);
    proxy.faults['GET network'] = (500, 'internal_error');
    tester.wait(const Duration(seconds: 20));
    row(tester, 'Skyblock').mustExist();
    proxy.faults.clear();
    tester.page.role('main').button(RegExp(r'Try again$')).tap();
    tester.wait(const Duration(seconds: 2));
    tester.page.role('main').button(RegExp(r'Try again$')).mustBeGone();
  });

  test('should say why the servers of the proxy did not load', () {
    proxy.faults['GET network'] = (500, 'internal_error');
    final ScreenTester tester = _open(proxy);
    tester.page.text('Could not load the servers of the proxy').mustExist();
    proxy.faults.clear();
    tester.page.button('Try again').tap();
    tester.wait(const Duration(seconds: 2));
    row(tester, 'Skyblock').mustExist();
  });

  test('should ask often only while it shows', () {
    final ScreenTester tester = _open(proxy);
    int asked() =>
        proxy.calls.where((String call) => call == 'GET network').length;
    int before = asked();
    tester.wait(const Duration(seconds: 30));
    final int often = asked() - before;
    tester.go(const ServersPlace());
    before = asked();
    tester.wait(const Duration(seconds: 30));
    expect(asked() - before, lessThan(often));
  });

  test('should read well on a phone', () {
    final ScreenTester tester = _open(proxy, width: 390, hovers: false);
    row(tester, 'Skyblock').mustExist();
    tester.page.mustBeSound();
    tester.page.role('main').button(RegExp('^Sort by')).tap();
    tester.page.role('menuitemradio', 'TPS').mustExist();
    tester.page.role('menuitemradio', 'Memory').mustBeGone();
  });

  test('should know from the proxy since when a server is silent', () {
    final ScreenTester tester = _open(
      TestServer.proxy(
        'Lobby',
        members: <TestServer>[
          TestServer.named('Skyblock', index: 1)..down = true,
        ],
      ),
    );
    row(tester, 'Skyblock').role('img', 'Not reachable').mustExist();
    tester.go(const ServersPlace());
    expect(row(tester, 'Skyblock').name, contains('Since 2026-11-20 12:'));
  });
}
