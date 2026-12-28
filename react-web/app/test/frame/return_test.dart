import 'package:react_web/routes/addresses.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  for (final String place in <String>[
    'tuning',
    'tuning?tab=worlds',
    'tuning?tab=config',
    'plugins',
    'profiler?tab=snapshots',
    'map',
    'console',
  ]) {
    test('should load $place by itself once the server is back', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[server],
        address: '/server/s1',
      );
      tester.wait();
      server.down = true;
      tester.wait(const Duration(seconds: 3));
      tester.go(placeAt(Uri.parse('/server/s1/$place')));
      tester.wait(const Duration(seconds: 10));
      final PageFind main = tester.page.role('main');
      final PageFind failed = main.text('Survival does not answer');
      failed.mustExist();
      main.button(RegExp('^Try')).mustBeGone();
      server.down = false;
      tester.wait(const Duration(seconds: 12));
      failed.mustBeGone();
      tester.page.mustBeSound();
    });
  }

  for (final String place in <String>[
    '',
    '/metrics',
    '/profiler',
    '/console',
    '/tuning',
    '/plugins',
  ]) {
    test('should keep the values of "$place" and say when they came', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[server],
        address: '/server/s1$place',
      );
      tester.wait(const Duration(seconds: 3));
      final PageFind main = tester.page.role('main');
      final PageFind mark = main.button(RegExp('^From .+, Try again'));
      mark.mustBeGone();
      server.down = true;
      tester.wait(const Duration(seconds: 20));
      expect(mark.count, 1);
      main.text('Survival does not answer').mustBeGone();
      server.down = false;
      tester.wait(const Duration(seconds: 40));
      mark.mustBeGone();
    });
  }
}
