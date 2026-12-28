import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const List<String> _some = <String>[
  '[14:05:11 INFO]: Steve joined the game',
  "[14:05:12 WARN]: Can't keep up!",
  '[14:05:14 ERROR]: Could not pass event',
  '    at example.Plugin.onMove(Plugin.java:41)',
  '[14:05:15 INFO]: Saved the game',
];

/// A server whose log has exactly [lines] and then says nothing more.
TestServer _logs(List<String> lines, {String role = 'admin'}) =>
    TestServer.named(
      'Survival',
      role: role,
      change: (Map<String, Object?> answers) => answers['logs'] = lines,
    );

ScreenTester _open(TestServer server, {double width = 1600}) =>
    ScreenTester.open(
      servers: <TestServer>[server],
      address: '/server/s1/console',
      width: width,
      hovers: width > 760,
    );

PageFind _log(ScreenTester tester) => tester.page.role('log');

void main() {
  group('Log', () {
    test('should show the last lines and how many there are', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      tester.page.text(RegExp(r'^1\d\d lines$')).mustExist();
      _log(tester).text(RegExp('joined the game')).mustExist();
      tester.page.mustBeSound();
    });

    test('should narrow to a level and say of how many', () {
      final ScreenTester tester = _open(_logs(_some));
      tester.page.role('radio', 'Warnings and errors').tap();
      tester.page.text('3 of 5 lines').mustExist();
      _log(tester).text(RegExp('joined the game')).mustBeGone();
      _log(tester).text(RegExp("Can't keep up")).mustExist();
      _log(tester).text(RegExp('Plugin.java:41')).mustExist();
    });

    test('should mark what is searched and go from hit to hit', () {
      final ScreenTester tester = _open(_logs(_some));
      tester.page.field('Search log').edit('game');
      tester.wait(const Duration(milliseconds: 100));
      expect(_log(tester).text('game').count, greaterThan(1));
      _log(tester).text(RegExp('keep up')).mustBeGone();
      tester.page.field('Search log').press('Enter');
      expect(tester.page.byId('log-hit').words, contains('Saved'));
      tester.page.field('Search log').press('Enter');
      final String next = tester.page.byId('log-hit').words;
      tester.page.field('Search log').press('Shift+Enter');
      expect(tester.page.byId('log-hit').words, contains('Saved'));
      expect(next, isNot(contains('Saved')));
    });

    test('should say what was not found and show all lines again', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      tester.page.field('Search log').edit('towny');
      tester.page.text('No line contains “towny”').mustExist();
      _log(tester).button('Clear').tap();
      expect(tester.page.field('Search log').value, isEmpty);
      expect(tester.page.field('Search log').isFocused, isTrue);
      _log(tester).text(RegExp('joined the game')).mustExist();
    });

    test('should hold new lines while paused and count them', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      tester.page.button('Pause').tap();
      final String before = _log(tester).words;
      tester.wait(const Duration(seconds: 20));
      expect(_log(tester).words, before);
      tester.page.text(RegExp(r'^Paused, \d+ new$')).mustExist();
      tester.page.button('Resume').tap();
      tester.wait(const Duration(milliseconds: 200));
      expect(_log(tester).words, isNot(before));
      tester.page.button('Pause').mustExist();
    });

    test('should clear the view and bring the lines back', () {
      final ScreenTester tester = _open(_logs(_some));
      final String before = _log(tester).words;
      tester.page.button('More actions').tap();
      tester.page.menuItem('Clear the view').tap();
      expect(_log(tester).words, isNot(contains('Steve')));
      tester.page.button('Undo').tap();
      tester.wait(const Duration(milliseconds: 100));
      expect(_log(tester).words, contains('Steve'));
      expect(before, contains('Steve'));
    });

    test('should copy and save what shows', () {
      final ScreenTester tester = _open(_logs(_some));
      tester.page.role('radio', 'Errors').tap();
      tester.page.button('Copy the shown lines').tap();
      expect(tester.host.copied.single, contains('Could not pass event'));
      expect(tester.host.copied.single, isNot(contains('Steve')));
      tester.page.button('More actions').tap();
      tester.page.menuItem('Save as a file').tap();
      tester.wait();
      expect(tester.host.saved.keys, <String>['Survival.log']);
    });

    test('should count new lines while the person reads older ones', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      tester.page.place(
        'log',
        const BoxArea(0, 0, 900, 600),
        contentHeight: 3000,
      );
      _log(tester).scrollTo(100);
      tester.wait(const Duration(seconds: 12));
      final PageFind end = tester.page.button(
        RegExp(r'^\d+ new lines?, go to the end$'),
      );
      end.tap();
      tester.wait(const Duration(milliseconds: 100));
      end.mustBeGone();
    });

    test('should stay at the end when the page moves the end away', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      void tall(double contentHeight) => tester.page.place(
        'log',
        const BoxArea(0, 0, 900, 600),
        contentHeight: contentHeight,
      );
      tall(3000);
      tester.wait();
      final PageScroll scroll = tester.page.window.scrollOf('log')!;
      expect(scroll.y, 2400);
      // A browser may report a scroll before it reports the new size.
      tester.page.window.onLayout(() => scroll.moveTo(y: 2401));
      tall(3060);
      tester.page
          .button(RegExp('to the end', caseSensitive: false))
          .mustBeGone();
      expect(scroll.y, 2460);
    });

    test('should say that the log is empty', () {
      final ScreenTester tester = _open(_logs(const <String>[]));
      tester.page.text("The server's log is empty").mustExist();
    });

    test('should say which right is missing and keep the actions', () {
      final ScreenTester tester = _open(
        TestServer.named('Survival', role: 'viewer'),
      );
      tester.page
          .text('Reading the console needs the console right')
          .mustExist();
      tester.page.field('Search log').mustBeGone();
      tester.page.text('Collect Garbage').mustExist();
    });

    test('should offer another try when nothing could be read', () {
      final TestServer server = TestServer.named('Survival');
      server.faults['logs'] = (500, 'broken');
      final ScreenTester tester = _open(server);
      tester.wait();
      tester.page.text('Could not load the log').mustExist();
      server.faults.clear();
      tester.page.button('Try again').tap();
      tester.wait();
      _log(tester).text(RegExp('joined the game')).mustExist();
    });

    test('should say from when the lines are once reading fails', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server);
      server.faults['logs'] = (500, 'broken');
      tester.wait(const Duration(seconds: 5));
      _log(tester).text(RegExp('joined the game')).mustExist();
      tester.page.button(RegExp(r'^From 14:30:\d\d, Try again$')).mustExist();
    });
  });

  group('Command', () {
    test('should send without the slash and empty the field', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server);
      tester.page.field('Command').edit('/say hello');
      tester.page.field('Command').press('Enter');
      tester.wait(const Duration(seconds: 3));
      expect(server.writes, <String>['POST console/execute']);
      expect(tester.page.field('Command').value, isEmpty);
      _log(tester).text(RegExp('issued: /say hello')).mustExist();
    });

    test('should walk through the commands of the visit', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      final PageFind field = tester.page.field('Command');
      for (final String command in const <String>['list', 'tps']) {
        field.edit(command);
        field.press('Enter');
        tester.wait();
      }
      field.edit('sa');
      field.press('ArrowUp');
      expect(field.value, 'tps');
      field.press('ArrowUp');
      field.press('ArrowUp');
      expect(field.value, 'list');
      field.press('ArrowDown');
      field.press('ArrowDown');
      expect(field.value, 'sa');
    });

    test('should keep the command and say why it did not run', () {
      final TestServer server = TestServer.named('Survival');
      server.faults['POST console/execute'] = (500, 'broken');
      final ScreenTester tester = _open(server);
      tester.page.field('Command').edit('stop');
      tester.page.role('main').button('Run').tap();
      tester.wait();
      expect(tester.page.field('Command').value, 'stop');
      tester.page.role('alert').mustExist();
      tester.page.field('Command').edit('stop ');
      tester.page.role('alert').mustBeGone();
    });

    test('should disable the row without the right and say why', () {
      final ScreenTester tester = _open(
        TestServer.named('Survival', role: 'viewer'),
      );
      expect(tester.page.field('Command').isDisabled, isTrue);
      tester.page.button(RegExp('^Run, Needs the console right')).mustExist();
    });
  });

  test('should bring the actions back where they were closed', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    final PageFind toggle = tester.page.button('Show or hide the details');
    expect(toggle.isPressed, isTrue);
    toggle.tap();
    tester.wait();
    tester.page.text('Collect Garbage').mustBeGone();
    expect(toggle.isPressed, isFalse);
    toggle.tap();
    tester.wait();
    tester.page.text('Collect Garbage').mustExist();
  });

  test('should open the actions over the log in a window of medium width', () {
    final ScreenTester tester = _open(
      TestServer.named('Survival'),
      width: 1000,
    );
    tester.page.text('Collect Garbage').mustBeGone();
    tester.page.button('Show or hide the details').tap();
    tester.wait();
    tester.page.text('Collect Garbage').mustExist();
    tester.page.mustBeSound();
  });

  test('should show log and actions as tabs on a phone', () {
    final ScreenTester tester = _open(TestServer.named('Survival'), width: 390);
    tester.page.field('Search log').mustExist();
    tester.page.tab('Actions').tap();
    tester.wait();
    tester.page.text('Collect Garbage').mustExist();
    tester.page.field('Search log').mustBeGone();
    tester.page.tab('Log').tap();
    tester.wait();
    tester.page.field('Search log').mustExist();
    tester.page.mustBeSound();
  });
}
