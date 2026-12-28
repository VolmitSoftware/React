import 'package:react_web/model/knob.dart';
import 'package:react_web/screens/tuning/knob_field.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const Map<String, String> _advanced = <String, String>{
  'reactor.mode': 'advanced',
};

ScreenTester _open(
  TestServer server, {
  String address = '/server/s1/tuning?tab=config',
  Map<String, String> kept = _advanced,
}) => ScreenTester.open(
  servers: <TestServer>[server],
  address: address,
  kept: kept,
);

PageFind _main(ScreenTester tester) => tester.page.role('main');

void _preset(ScreenTester tester, String name) {
  tester.page.button('Preset').tap();
  tester.page.menuItem(name).tap();
}

void main() {
  test('should show every section of the file with its settings', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    tester.page.text('react.toml').mustExist();
    _main(tester).button('Performance 4 settings').mustExist();
    _main(tester).button('Network 2 settings').mustExist();
    expect(_main(tester).field('Tick Budget').value, '45');
    expect(
      _main(tester).role('combobox', 'Language of the plugin').value,
      'English',
    );
    expect(_main(tester).role('switch', 'Incident Mode').isChecked, isTrue);
    _main(tester).button('Performance 4 settings').tap();
    _main(tester).field('Tick Budget').mustBeGone();
    tester.page.mustBeSound();
  });

  test('should read the file only once its tab opens', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server, address: '/server/s1/tuning');
    expect(server.calls, isNot(contains('GET config')));
    tester.page.tab('Configuration').tap();
    tester.wait();
    expect(server.calls, contains('GET config'));
  });

  test('should save every kind of setting in one request', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _main(tester).role('combobox', 'Language of the plugin').choose('Deutsch');
    _main(tester).field('Tick Budget').edit('40.5');
    _main(tester).field('Sampling Interval').edit('10');
    _main(tester).role('switch', 'Incident Mode').tap();
    expect(server.writes, isEmpty);
    tester.page.button('Save 4 changes').tap();
    tester.wait();
    expect(server.writes, <String>['PUT config']);
    tester.page.button(RegExp('^Save')).mustBeGone();
    expect(
      tester.page.run(
        () => tester.console.server!.config.valueOf('main.language'),
      ),
      'de_DE',
    );
    expect(_main(tester).field('Tick Budget').value, '40.5');
    expect(_main(tester).role('switch', 'Incident Mode').isChecked, isFalse);
  });

  test('should say on a folded section that the server has moved on', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _main(tester).field('Tick Budget').edit('40');
    _main(tester).button('Performance 4 settings').tap();
    _main(tester).text('Changed on server').mustBeGone();
    for (final Map<String, Object?> node
        in (((server.answers['config']! as Map<String, Object?>)['sections']!
                        as List<Object?>)
                    .cast<Map<String, Object?>>()
                    .first['nodes']!
                as List<Object?>)
            .cast<Map<String, Object?>>()) {
      if (node['label'] == 'Tick Budget') node['value'] = 42;
    }
    tester.page.run(() => tester.console.server!.config.load());
    tester.wait();
    _main(tester).button('Performance 4 settings Changed on server').tap();
    _main(tester).text('Changed on server').mustBeGone();
    _main(tester).text('Changed on server to 42').mustExist();
  });

  test('should draw only the setting that is typed into', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    tester.wait();
    final PageBuilds builds = tester.page.buildsDuring(
      () => _main(tester).field('Tick Budget').edit('41'),
    );
    expect(builds.of<KnobField>(), 1);
    expect(_main(tester).field('Tick Budget').value, '41');
  });

  test('should not stage a text that is no number', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _main(tester).field('Sampling Interval').edit('soon');
    _main(tester).text('Enter a whole number.').mustExist();
    tester.page.button(RegExp('^Save')).mustBeGone();
    _main(tester).field('Sampling Interval').edit('15');
    _main(tester).text('Enter a whole number.').mustBeGone();
    tester.page.button('Save 1 change').mustExist();
  });

  test('should keep the edits when the server refuses the file', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['PUT config'] = (400, 'Tick budget is out of range');
    final ScreenTester tester = _open(server);
    _main(tester).field('Tick Budget').edit('9000');
    tester.page.button('Save 1 change').tap();
    tester.wait();
    tester.page.text(RegExp('The changes were not saved')).mustExist();
    _main(tester).text(RegExp('Tick budget is out of range')).mustExist();
    expect(_main(tester).field('Tick Budget').value, '9000');
  });

  test('should find a setting by name, key and section', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    _main(tester).field('Search').edit('socket');
    tester.wait();
    _main(tester).field('Metrics Socket Rate').mustExist();
    _main(tester).field('Tick Budget').mustBeGone();
    _main(tester).field('Search').edit('perform');
    tester.wait();
    _main(tester).field('Tick Budget').mustExist();
    _main(tester).field('Search').edit('zzz');
    tester.wait();
    _main(tester).text('Nothing contains “zzz”').mustExist();
    _main(tester).button('Clear').last.tap();
    tester.wait();
    expect(_main(tester).field('Search').isFocused, isTrue);
    _main(tester).field('Tick Budget').mustExist();
  });

  test('should say when the file has no settings', () {
    final ScreenTester tester = _open(
      TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) =>
            answers['config'] = <String, Object?>{'sections': <Object?>[]},
      ),
    );
    tester.page.text('No configuration sections').mustExist();
  });

  test('should show a list of the file without a field', () {
    final ScreenTester tester = _open(
      TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) =>
            answers['config'] = <String, Object?>{
              'sections': <Object?>[
                <String, Object?>{
                  'name': 'main',
                  'nodes': <Object?>[
                    <String, Object?>{
                      'key': 'worlds',
                      'label': 'Worlds',
                      'type': 'string',
                      'value': <Object?>['world', 'resources'],
                      'options': <Object?>[],
                      'doc': '',
                    },
                  ],
                },
              ],
            },
      ),
    );
    _main(tester).button('Main 1 setting').mustExist();
    _main(tester).text('[world, resources]').mustExist();
    _main(tester).field('Worlds').mustBeGone();
  });

  test('should lead from Simple to the file', () {
    final ScreenTester tester = _open(
      TestServer.named('Survival'),
      address: '/server/s1/tuning',
      kept: const <String, String>{},
    );
    tester.page.tab('Configuration').mustBeGone();
    tester.page.button('Configuration file in Advanced').tap();
    tester.wait();
    expect(tester.page.tab('Configuration').isSelected, isTrue);
    _main(tester).field('Tick Budget').mustExist();
    tester.page.text(RegExp('Advanced')).mustExist();
  });

  group('preset', () {
    test('should say what it changes before it applies', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '/server/s1/tuning');
      _preset(tester, 'Off');
      final PageFind dialog = tester.page.dialog('Apply Off to Survival?');
      expect(dialog.role('listitem').count, 12);
      dialog.text('on now, turns off').first.mustExist();
      tester.page.mustBeSound();
      dialog.button('Cancel').tap();
      tester.wait();
      dialog.mustBeGone();
      expect(server.writes, isEmpty);
    });

    test('should stand behind the dots on a phone', () {
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[TestServer.named('Survival')],
        address: '/server/s1/tuning',
        width: 390,
        hovers: false,
      );
      tester.page.button('Preset').mustBeGone();
      tester.page.button('More actions').tap();
      tester.page.menuItem('Preset').tap();
      tester.page.menuItem('Balanced').tap();
      tester.page.dialog('Apply Balanced to Survival?').mustExist();
    });

    test('should not apply what changes nothing', () {
      final TestServer server = TestServer.named('Survival');
      for (final Map<String, Object?> each
          in (server.answers['features']! as List<Object?>)
              .cast<Map<String, Object?>>()) {
        each['enabled'] = false;
      }
      final ScreenTester tester = _open(server, address: '/server/s1/tuning');
      _preset(tester, 'Off');
      final PageFind dialog = tester.page.dialog('Apply Off to Survival?');
      dialog.text('No feature changes').mustExist();
      dialog.role('listitem').mustBeGone();
      expect(dialog.button(RegExp('^Apply Off')).isDisabled, isTrue);
    });

    test('should apply and show what it has changed', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '/server/s1/tuning');
      _preset(tester, 'Balanced');
      final PageFind dialog = tester.page.dialog();
      dialog.text('View distance settings: Balanced').mustExist();
      dialog.text('No feature changes').mustExist();
      // What the plugin would do, which the sample leaves alone.
      final List<Map<String, Object?>> features =
          (server.answers['features']! as List<Object?>)
              .cast<Map<String, Object?>>();
      features.firstWhere(
        (Map<String, Object?> each) => each['id'] == 'incident-mode',
      )['enabled'] = true;
      dialog.button('Apply Balanced').tap();
      tester.wait();
      dialog.mustBeGone();
      expect(server.writes, <String>['POST config/preset/balanced']);
      tester.page.text('Balanced applied, 1 feature changed').mustExist();
      tester.page.button('Show').tap();
      tester.wait();
      expect(tester.address, '/server/s1/tuning?kind=changed');
      expect(_main(tester).role('switch').all.single.name, 'Incident Mode');
    });

    test('should leave unsaved edits alone', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server);
      _main(tester).field('Tick Budget').edit('37');
      tester.page.tab('Features and tweaks').tap();
      tester.wait();
      _preset(tester, 'High');
      tester.page.dialog().button('Apply High').tap();
      tester.wait();
      expect(server.writes, <String>['POST config/preset/high']);
      tester.page.button('Save 1 change').mustExist();
      tester.page.tab(RegExp('^Configuration')).tap();
      tester.wait();
      expect(_main(tester).field('Tick Budget').value, '37');
    });

    test('should stay open and say why when it fails', () {
      final TestServer server = TestServer.named('Survival');
      server.faults['POST config/preset/light'] = (400, 'Unknown preset');
      final ScreenTester tester = _open(server, address: '/server/s1/tuning');
      _preset(tester, 'Light');
      final PageFind dialog = tester.page.dialog();
      dialog.button('Apply Light').tap();
      tester.wait();
      dialog.role('alert').text(RegExp('Unknown preset')).mustExist();
      server.faults.clear();
      dialog.button('Apply Light').tap();
      tester.wait();
      dialog.mustBeGone();
    });
  });

  test('should save to the server that is open', () {
    final TestServer first = TestServer.named('Survival');
    final TestServer second = TestServer.named('Creative', index: 3);
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[first, second],
      address: '/server/s1/tuning?tab=config',
      kept: _advanced,
    );
    _main(tester).field('Tick Budget').edit('40');
    tester.page.link(RegExp('Creative')).first.tap();
    tester.wait();
    expect(tester.page.tab('Configuration').isSelected, isTrue);
    expect(_main(tester).field('Tick Budget').value, '45');
    _main(tester).field('Tick Budget').edit('30');
    _main(tester).button('Save 1 change').tap();
    tester.wait();
    expect(first.writes, isEmpty);
    expect(second.writes, <String>['PUT config']);
  });

  test('should put values into words', () {
    expect(optionWords('OLDEST_FIRST'), 'Oldest first');
    expect(optionWords('de_DE'), 'Deutsch');
    expect(optionWords('AFK'), 'AFK');
    expect(optionWords('fifo-queue'), 'fifo-queue');
    expect(knobWords(KnobType.boolType, true), 'on');
    expect(knobWords(KnobType.doubleType, 35.0), '35');
    expect(knobWords(KnobType.doubleType, 0.25), '0.25');
    expect(knobWords(KnobType.stringType, ''), 'nothing');
    expect(knobWords(KnobType.enumType, 'OLDEST_FIRST'), 'Oldest first');
  });
}
