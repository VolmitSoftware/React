import 'package:react_web/routes/place.dart';
import 'package:react_web/state/server_session.dart';
import 'package:react_web/state/undo.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  late TestServer skyblock;
  late TestServer proxy;
  late ScreenTester tester;

  void open({String address = '/fleet'}) {
    skyblock = TestServer.named('Skyblock', index: 1);
    proxy = TestServer.proxy(
      'Network',
      members: <TestServer>[skyblock, TestServer.named('Lobby', index: 2)],
    );
    tester = ScreenTester.open(
      servers: <TestServer>[proxy, TestServer.named('Survival')],
      address: address,
    );
    tester.wait(const Duration(seconds: 6));
  }

  List<String> names() => <String>[
    for (final ServerSession session in tester.console.fleet.sessions)
      session.label,
  ];

  int asks() =>
      proxy.calls.where((String call) => call == 'GET network').length;

  test('should list the servers behind a proxy and reach them through it', () {
    open();
    expect(names(), containsAll(<String>['Skyblock', 'Lobby']));
    final String id = tester.console.fleet.sessions
        .firstWhere((ServerSession session) => session.label == 'Skyblock')
        .serverId;
    expect(tester.console.live.server(id)!.snapshot, isNotNull);
    expect(skyblock.calls, isNotEmpty);
    // The proxy keeps what it has no React for to itself.
    expect(names(), isNot(contains('legacy')));
  });

  test('should show the members under their proxy', () {
    open();
    final PageFind side = tester.page.role('navigation', 'Servers');
    side.link(RegExp('Skyblock')).mustExist();
    side.button(RegExp('Network')).tap();
    tester.wait();
    side.link(RegExp('Skyblock')).mustBeGone();
  });

  test('should leave a forgotten member away until it is brought back', () {
    open();
    final String id = tester.console.fleet.sessions
        .firstWhere((ServerSession session) => session.label == 'Skyblock')
        .serverId;
    late final Undo undo;
    tester.page.run(() => undo = tester.console.pairings.forget(id));
    expect(names(), isNot(contains('Skyblock')));
    tester.wait(const Duration(seconds: 65));
    expect(names(), isNot(contains('Skyblock')));
    tester.page.run(undo.run);
    tester.wait(const Duration(seconds: 65));
    expect(names(), contains('Skyblock'));
  });

  test('should ask more often only while the proxy itself shows', () {
    open();
    final int before = asks();
    tester.wait(const Duration(seconds: 60));
    expect(asks() - before, 2);
    tester.page.run(() => tester.console.network.show('s8'));
    final int shown = asks();
    tester.wait(const Duration(seconds: 60));
    expect(asks() - shown, inInclusiveRange(19, 21));
    tester.go(const AlertsPlace());
  });
}
