import 'package:react_web/frame/search_index.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

SearchHit _hit(
  String name, {
  SearchGroup group = SearchGroup.metrics,
  String words = '',
  HitServer? on,
}) => SearchHit(
  id: '$name ${on?.id}',
  group: group,
  name: name,
  words: words,
  on: on,
  place: const AlertsPlace(),
);

void main() {
  group('search', () {
    test('should need every word, and put names before other matches', () {
      final List<SearchPart> parts = search(<SearchHit>[
        _hit('Tick rate', words: 'time'),
        _hit('Tick time'),
        _hit('Ping'),
      ], 'time TICK');
      expect(parts.single.group, SearchGroup.metrics);
      expect(
        <String>[for (final SearchHit hit in parts.single.hits) hit.name],
        <String>['Tick time', 'Tick rate'],
      );
    });

    test('should let the name of the server narrow what is on it', () {
      const HitServer survival = (id: 's1', name: 'Survival');
      const HitServer creative = (id: 's2', name: 'Creative');
      final List<SearchHit> hits = <SearchHit>[
        _hit('TPS', on: survival),
        _hit('TPS', on: creative),
      ];
      expect(search(hits, 'tps').single.total, 2);
      expect(search(hits, 'tps creative').single.hits.single.on, creative);
      expect(search(hits, 'creative'), isEmpty);
    });

    test('should shorten a long group until all of it is asked for', () {
      final List<SearchHit> hits = <SearchHit>[
        for (int index = 0; index < 20; index++) _hit('Tick $index'),
      ];
      final SearchPart part = search(hits, 'tick').single;
      expect(part.hits, hasLength(kSearchGroupLimit));
      expect(part.total, 20);
      expect(
        search(
          hits,
          'tick',
          whole: <SearchGroup>{SearchGroup.metrics},
        ).single.hits,
        hasLength(20),
      );
    });

    test('should read a place on the map from two or three numbers', () {
      expect(spotOf('120, -340'), (x: 120, z: -340));
      expect(spotOf(' 120 64 -340 '), (x: 120, z: -340));
      expect(spotOf('120'), isNull);
      expect(spotOf('tick 120 30'), isNull);
    });
  });

  group('The dialog', () {
    ScreenTester open({String address = '/server/s1'}) {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[
          TestServer.named('Survival'),
          TestServer.named('Creative', index: 3),
        ],
        address: address,
      );
      tester.wait(const Duration(seconds: 3));
      tester.page.press('Mod+k');
      tester.wait();
      return tester;
    }

    void type(ScreenTester tester, String words) {
      tester.page.dialog('Search').field('Search').type(words);
      tester.wait();
    }

    test('should open the first match with Enter', () {
      final ScreenTester tester = open();
      type(tester, 'tick time');
      tester.page.press('Enter');
      tester.wait();
      expect(tester.address, '/server/s1/metrics?metric=tick-time');
      tester.page.dialog('Search').mustBeGone();
    });

    test('should go into the list with the arrow and open what has it', () {
      final ScreenTester tester = open();
      type(tester, 'tick');
      tester.page.press('ArrowDown');
      tester.page.press('ArrowDown');
      final String name = tester.page.focused.name;
      expect(name, contains('Tick'));
      tester.page.press('Enter');
      tester.wait();
      expect(tester.address, startsWith('/server/s1/metrics?metric='));
    });

    test('should offer first what was opened before', () {
      final ScreenTester tester = open();
      type(tester, 'map');
      tester.page.press('Enter');
      tester.wait();
      tester.page.press('Mod+k');
      tester.wait();
      final PageFind dialog = tester.page.dialog('Search');
      dialog.heading('Last opened').mustExist();
      expect(dialog.link().first.name, contains('Map'));
    });

    test('should name the server once, over its places', () {
      final ScreenTester tester = open();
      final PageFind dialog = tester.page.dialog('Search');
      dialog.heading('Survival').mustExist();
      dialog.link('Map').mustExist();
      dialog.text(RegExp('Creative')).mustBeGone();
    });

    test('should find places, metrics and actions of every server', () {
      final ScreenTester tester = open(address: '/alerts');
      final PageFind dialog = tester.page.dialog('Search');
      dialog.link(RegExp('^Map')).mustBeGone();
      type(tester, 'map');
      dialog.link('Map Survival').mustExist();
      dialog.link('Map Creative').mustExist();
      tester.page.press('Escape');
      type(tester, 'collect garbage creative');
      expect(dialog.button(RegExp('Collect Garbage')).count, 1);
      tester.page.press('Escape');
      type(tester, 'tps creative');
      tester.page.press('Enter');
      tester.wait();
      expect(tester.address, '/server/s4/metrics?metric=ticks-per-second');
    });

    test('should close with its button', () {
      final ScreenTester tester = open();
      tester.page.dialog('Search').button('Close').tap();
      tester.wait();
      tester.page.dialog('Search').mustBeGone();
    });

    test('should keep to the place when it opens another server', () {
      final ScreenTester tester = open(address: '/server/s1/console');
      type(tester, 'creative');
      tester.page.press('Enter');
      tester.wait();
      expect(tester.address, '/server/s4/console');
    });

    test('should lead to a point of the map', () {
      final ScreenTester tester = open();
      type(tester, '120, -340');
      tester.page.press('Enter');
      tester.wait();
      expect(tester.address, startsWith('/server/s1/map?'));
      expect(tester.address, contains('x=120&z=-340'));
    });

    test('should change a setting and offer to take it back', () {
      final ScreenTester tester = open();
      expect(tester.console.preferences.theme, ThemeChoice.system);
      type(tester, 'theme dark');
      tester.page.press('Enter');
      tester.wait();
      expect(tester.console.preferences.theme, ThemeChoice.dark);
      tester.page.button('Undo').tap();
      tester.wait();
      expect(tester.console.preferences.theme, ThemeChoice.system);
    });

    test('should say that nothing matches', () {
      final ScreenTester tester = open();
      type(tester, 'zzz');
      tester.page.dialog('Search').text(RegExp('zzz')).mustExist();
      tester.page.press('Enter');
      tester.wait();
      expect(tester.address, '/server/s1');
    });

    test('should empty the field first and then close with Escape', () {
      final ScreenTester tester = open();
      type(tester, 'tick');
      tester.page.press('Escape');
      tester.wait();
      expect(tester.page.dialog('Search').field('Search').value, '');
      tester.page.press('Escape');
      tester.wait();
      tester.page.dialog('Search').mustBeGone();
    });
  });
}
