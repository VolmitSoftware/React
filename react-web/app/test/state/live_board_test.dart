import 'package:react_web/state/connection_manager.dart';
import 'package:react_web/state/standing.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  late TestServer survival;
  late TestServer creative;
  late ScreenTester tester;

  setUp(() {
    survival = TestServer.named('Survival');
    creative = TestServer.named('Creative', index: 3);
    tester = ScreenTester.open(
      servers: <TestServer>[survival, creative],
      address: '/fleet',
    );
    tester.wait(const Duration(seconds: 4));
  });

  test('should tell of one server only those who watch it', () {
    final List<String> told = <String>[];
    tester.console.live.watch('s1').addListener(() => told.add('s1'));
    tester.console.live.watch('s4').addListener(() => told.add('s4'));
    creative.down = true;
    tester.wait(const Duration(seconds: 1));
    told.clear();
    survival.set('tick-time', 30);
    tester.wait(const Duration(seconds: 2));
    expect(told, contains('s1'));
    expect(told.where((String id) => id == 's1').length, lessThan(3));
  });

  test('should tell once per frame of several servers', () {
    int frames = 0;
    tester.console.live.all.addListener(() => frames++);
    tester.wait(const Duration(seconds: 2));
    // Two servers have answered in this time.
    expect(frames, 1);
  });

  test('should tell the title at once while the page is hidden', () {
    int drawn = 0;
    int heard = 0;
    tester.console.live.all.addListener(() => drawn++);
    tester.console.live.now.addListener(() => heard++);
    tester.page.run(() => tester.host.visible = false);
    tester.wait(const Duration(seconds: 6));
    expect(drawn, 0);
    expect(heard, greaterThan(0));
    tester.page.run(() => tester.host.visible = true);
    tester.wait(const Duration(milliseconds: 100));
    expect(drawn, 1);
  });

  test('should know since when a server is silent', () {
    expect(tester.console.live.silentSince('s1'), isNull);
    survival.down = true;
    tester.wait(const Duration(seconds: 12));
    final DateTime since = tester.console.live.silentSince('s1')!;
    tester.wait(const Duration(seconds: 10));
    expect(tester.console.live.silentSince('s1'), since);
    expect(Link.of(tester.console.live.server('s1')!), Link.noAnswer);
    survival.down = false;
    tester.wait(const Duration(seconds: 40));
    expect(tester.console.live.silentSince('s1'), isNull);
    expect(tester.console.live.server('s1')!.state, ConnState.live);
  });

  test('should ask again at once on request, but not a live server', () {
    survival.down = true;
    tester.wait(const Duration(seconds: 30));
    survival.down = false;
    final int before = survival.calls.length;
    tester.page.run(
      () => tester.console.fleet.sessionFor('s1')!.connection.retryNow(),
    );
    expect(survival.calls.length, before + 1);
    tester.wait(const Duration(milliseconds: 200));
    expect(tester.console.live.server('s1')!.state, ConnState.live);

    final int live = creative.calls.length;
    tester.page.run(
      () => tester.console.fleet.sessionFor('s4')!.connection.retryNow(),
    );
    expect(creative.calls.length, live);
  });
}
