import 'package:react_web/frame/place_view.dart';
import 'package:react_web/frame/stage.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/preferences.dart';
import 'package:react_web/state/server_session.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  ScreenTester open({
    List<String> languages = const <String>['en-US'],
    bool prefersDark = false,
    Map<String, String> kept = const <String, String>{},
  }) => ScreenTester.open(
    host: TestHost(
      servers: <TestServer>[
        TestServer.named('Survival'),
        TestServer.named('Creative', index: 3),
      ],
      address: '/server/s1',
      languages: languages,
      prefersDark: prefersDark,
      kept: kept,
    ),
  );

  group('Theme', () {
    test('should follow the computer until a person chooses', () {
      final ScreenTester tester = open(prefersDark: true);
      expect(tester.host.description!.dark, isTrue);
      tester.page.run(() => tester.host.turn(dark: false));
      expect(tester.host.description!.dark, isFalse);
      tester.page.run(
        () => tester.console.preferences.theme = ThemeChoice.dark,
      );
      expect(tester.host.description!.dark, isTrue);
      tester.page.run(() => tester.host.turn(dark: false));
      expect(tester.host.description!.dark, isTrue);
    });
  });

  group('Language', () {
    test('should start in the language of the browser', () {
      final ScreenTester tester = open(languages: <String>['he-IL', 'en']);
      expect(tester.host.description!.rightToLeft, isTrue);
      expect(tester.host.description!.languageTag, 'he-IL');
      tester.page.heading('Now, Survival').mustBeGone();
      tester.page.mustBeSound();
    });

    test('should change every text without losing the place', () {
      final ScreenTester tester = open();
      tester.page.run(() => tester.console.languages.choose('de_DE').ignore());
      tester.wait();
      expect(tester.host.description!.languageTag, 'de-DE');
      expect(tester.address, '/server/s1');
      tester.page.role('navigation', 'Server').mustExist();
      expect(tester.host.description!.title, contains('Jetzt'));
    });

    test('should stay and say so when the texts do not arrive', () {
      final ScreenTester tester = open();
      tester.page.run(() => tester.console.languages.choose('xx_XX').ignore());
      tester.wait();
      expect(tester.console.languages.current.code, 'en_US');
      expect(tester.console.languages.loading, isNull);
    });
  });

  group('Another tab', () {
    test('should bring its servers, theme and language here', () {
      final ScreenTester tester = open();
      final TestServer events = TestServer.named('Events', index: 6);
      tester.host.servers.add(events);
      tester.page.run(() {
        final String list = tester.host.kept.read(FleetManager.storageKey)!;
        tester.host
          ..writeElsewhere(
            FleetManager.storageKey,
            '${list.substring(0, list.length - 1)},'
            '${events.savedText}]',
          )
          ..writeElsewhere(Preferences.themeKey, 'dark');
      });
      tester.wait(const Duration(seconds: 3));
      expect(
        <String>[
          for (final ServerSession each in tester.console.fleet.sessions)
            each.label,
        ],
        <String>['Survival', 'Creative', 'Events'],
      );
      expect(tester.host.description!.dark, isTrue);
      expect(tester.console.live.server('s7')!.snapshot, isNotNull);
    });

    test('should take away what it forgot, and the place with it', () {
      final ScreenTester tester = open();
      tester.page.run(
        () => tester.host.writeElsewhere(
          FleetManager.storageKey,
          '[${tester.host.servers.last.savedText}]',
        ),
      );
      tester.wait();
      expect(tester.address, '/server/s1');
      tester.page.role('main').link('Servers').mustExist();
      expect(tester.console.stage.server, isNull);
    });
  });

  test('should keep what a place holds until its server is forgotten', () {
    final ScreenTester tester = open();
    PlaceModel shown() => (tester.console.stage.shown as ShownPlace).model;
    final PlaceModel first = shown();
    tester.go(const MapPlace('s1'));
    tester.go(const NowPlace('s1'));
    expect(shown(), same(first));
    tester.page.run(() => tester.console.pairings.forget('s1'));
    expect(first.disposed, isTrue);
  });
}
