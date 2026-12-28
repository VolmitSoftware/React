import 'package:react_web/model/alert_thresholds.dart';
import 'package:react_web/state/alert_store.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

ScreenTester _open({
  String address = '/settings',
  Map<String, String> kept = const <String, String>{},
}) => ScreenTester.open(
  servers: <TestServer>[
    TestServer.named('Survival'),
    TestServer.named('Creative', index: 3),
  ],
  address: address,
  kept: kept,
);

void main() {
  test('should match the system until a person chooses a theme', () {
    final ScreenTester tester = _open();
    final PageFind theme = tester.page.role('radiogroup', 'Theme');
    expect(theme.role('radio', 'Match system').isChecked, isTrue);
    theme.role('radio', 'Dark').tap();
    expect(theme.role('radio', 'Dark').isChecked, isTrue);
    expect(tester.host.kept.read(Preferences.themeKey), 'dark');
    theme.role('radio', 'Match system').tap();
    expect(tester.host.kept.read(Preferences.themeKey), 'system');
  });

  test('should switch the detail and take that back', () {
    final ScreenTester tester = _open();
    final PageFind detail = tester.page.role('radiogroup', 'Detail');
    detail.role('radio', 'Advanced').tap();
    tester.wait();
    expect(tester.host.kept.read(Preferences.modeKey), 'advanced');
    tester.page.button('Undo').tap();
    tester.wait();
    expect(detail.role('radio', 'Simple').isChecked, isTrue);
  });

  test('should follow what another tab has chosen', () {
    final ScreenTester tester = _open();
    tester.host.kept.write(Preferences.themeKey, 'light');
    tester.page.run(tester.console.preferences.reload);
    final PageFind theme = tester.page.role('radiogroup', 'Theme');
    expect(theme.role('radio', 'Light').isChecked, isTrue);
  });

  test('should change the language of the whole page', () {
    final ScreenTester tester = _open();
    tester.page.button('Language, English').tap();
    tester.wait();
    tester.page.focused.edit('deu');
    tester.page.option('Deutsch').tap();
    tester.wait();
    tester.page.heading('Einstellungen').mustExist();
    expect(tester.console.languages.current.code, 'de_DE');
  });

  test('should keep the language when the texts of another do not load', () {
    final ScreenTester tester = _open();
    tester.host.missing.add('languages/de_DE.json');
    tester.page.button('Language, English').tap();
    tester.wait();
    tester.page.option('Deutsch').tap();
    tester.wait();
    tester.page.text('Could not load Deutsch').mustExist();
    tester.page.heading('Settings').mustExist();
    tester.page.button('Language, English').mustExist();
    expect(tester.console.languages.loading, isNull);
  });

  group('limits', () {
    test('should save each on Enter, with the way back beside it', () {
      final ScreenTester tester = _open();
      final PageFind tick = tester.page.role(
        'spinbutton',
        'Tick time, warning above',
      );
      expect(tick.value, '50');
      tick.edit('40');
      expect(tester.console.alerts.limits.msptWarn, 50);
      tick.press('Enter');
      tester.wait();
      expect(tester.console.alerts.limits.msptWarn, 40);
      tester.page.button('Undo').mustBeGone();
      tester.page.button('Reset Tick time, warning above').tap();
      tester.wait();
      expect(tick.value, '50');
      expect(tester.console.alerts.limits.msptWarn, 50);
    });

    test('should save on leaving a field, also with a decimal comma', () {
      final ScreenTester tester = _open();
      tester.page.role('spinbutton', 'Tick time, warning above').edit('42,5');
      tester.page.role('spinbutton', 'TPS, critical below').focus();
      expect(tester.console.alerts.limits.msptWarn, 42.5);
    });

    test('should not take a number from under the typing', () {
      final ScreenTester tester = _open();
      final PageFind tick = tester.page.role(
        'spinbutton',
        'Tick time, warning above',
      );
      void another(int limit) => tester.page.run(
        () => tester.host.writeElsewhere(
          AlertStore.thresholdsKey,
          '{"msptWarn": $limit}',
        ),
      );
      tick.edit('77');
      another(300);
      tester.wait();
      expect(tick.value, '77');
      tick.press('Enter');
      tester.wait();
      expect(tick.value, '77');
      expect(tester.console.alerts.limits.msptWarn, 77);
      tick.edit('78');
      another(200);
      tester.wait();
      tester.page.press('Escape');
      tester.page.role('spinbutton', 'TPS, critical below').focus();
      tester.wait();
      expect(tick.value, '200');
      expect(tester.console.alerts.limits.msptWarn, 200);
    });

    test('should keep a wrong value out without blocking another', () {
      final ScreenTester tester = _open();
      final PageFind heap = tester.page.role(
        'spinbutton',
        'Heap in use, warning above',
      );
      heap.edit('120');
      heap.press('Enter');
      tester.page.text('Enter a number from 0 to 100.').mustExist();
      expect(tester.console.alerts.limits.memoryPressureWarn, 90);
      final PageFind ping = tester.page.role(
        'spinbutton',
        'Ping p95, warning above',
      );
      ping.edit('150');
      ping.press('Enter');
      tester.wait();
      expect(tester.console.alerts.limits.pingP95Warn, 150);
      expect(tester.console.alerts.limits.memoryPressureWarn, 90);
      expect(heap.value, '90');
      ping.edit('fast');
      tester.page.text('Enter a number of 0 or more.').mustExist();
      tester.page.press('Escape');
      expect(ping.value, '150');
    });

    test('should keep the two limits of TPS in order', () {
      final ScreenTester tester = _open();
      final PageFind critical = tester.page.role(
        'spinbutton',
        'TPS, critical below',
      );
      critical.edit('19');
      tester.page.text('Enter a number from 0 to 18.').mustExist();
      tester.page.press('Escape');
      final PageFind warning = tester.page.role(
        'spinbutton',
        'TPS, warning below',
      );
      warning.edit('9');
      tester.page.text('Has to be above 10, the critical limit.').mustExist();
      warning.press('Enter');
      expect(tester.console.alerts.limits.tpsWarn, 18);
    });

    test('should give one its default again, and then all', () {
      final ScreenTester tester = _open(
        kept: <String, String>{
          AlertStore.thresholdsKey:
              '{"tpsWarn": 8, "tpsCrit": 5, "msptWarn": 30}',
        },
      );
      expect(tester.page.button(RegExp('^Reset ')).count, 3);
      tester.page.button('Reset TPS, warning below').tap();
      tester.wait();
      expect(tester.console.alerts.limits.tpsWarn, 18);
      expect(tester.console.alerts.limits.tpsCrit, 5);
      tester.page.role('main').button('More actions').tap();
      tester.wait();
      tester.page.menuItem('Reset limits').tap();
      tester.wait();
      tester.page.text('The limits are back to the defaults').mustExist();
      tester.page.button(RegExp('^Reset ')).mustBeGone();
      expect(
        tester.console.alerts.limits.toJson(),
        AlertThresholds.defaults.toJson(),
      );
      tester.page.button('Undo').first.tap();
      tester.wait();
      expect(tester.console.alerts.limits.msptWarn, 30);
    });

    test('should name a stored value that is past its end', () {
      final ScreenTester tester = _open(
        kept: <String, String>{
          AlertStore.thresholdsKey: '{"tpsWarn": 15, "tpsCrit": 19}',
        },
      );
      tester.page.text('Enter a number from 0 to 15.').mustExist();
    });

    test('should warn by them at once', () {
      final ScreenTester tester = _open();
      tester.wait(const Duration(seconds: 5));
      expect(tester.console.alerts.open, isEmpty);
      final PageFind tick = tester.page.role(
        'spinbutton',
        'Tick time, warning above',
      );
      tick.edit('5');
      tick.press('Enter');
      tester.wait();
      expect(tester.console.alerts.open, hasLength(2));
    });

    test('should show all of them in Simple as well', () {
      final ScreenTester tester = _open();
      expect(tester.page.role('spinbutton').count, 7);
      tester.page.text('Critical from 70').mustExist();
      tester.page.mustBeSound();
    });
  });
}
