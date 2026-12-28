import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const Duration _answers = Duration(seconds: 5);

ScreenTester _open(
  List<TestServer> servers, {
  String address = '/fleet?edit=s1',
  bool advanced = false,
}) {
  final ScreenTester tester = ScreenTester.open(
    servers: servers,
    address: address,
    kept: <String, String>{if (advanced) Preferences.modeKey: 'advanced'},
  );
  tester.wait(_answers);
  return tester;
}

void main() {
  late TestServer survival;
  late TestServer creative;
  setUp(() {
    survival = TestServer.named('Survival', role: 'operator');
    creative = TestServer.named('Creative', index: 3);
  });

  test('should rename on Enter, everywhere at once, and take it back', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    final PageFind name = tester.page.field('Name');
    expect(name.value, 'Survival');
    name.edit('Survival 2');
    name.press('Enter');
    tester.wait();
    tester.page.text('Renamed to Survival 2').mustExist();
    tester.page
        .role('navigation', 'Servers')
        .link(RegExp('Survival 2'))
        .mustExist();
    tester.page.role('main').link(RegExp('^Survival 2,')).mustExist();
    tester.page.button('Undo').tap();
    tester.wait();
    expect(tester.page.field('Name').value, 'Survival');
    expect(tester.console.fleet.sessionFor('s1')!.label, 'Survival');
  });

  test('should save a name on leaving, but none without a letter', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.page.field('Name').edit('  ');
    tester.page.field('Tags').focus();
    tester.wait();
    tester.page.text('Enter a name.').mustExist();
    final PageFind name = tester.page.field('Name');
    expect(name.description, 'Enter a name.');
    expect(name.widgets<CaretField>().single.semantics.invalid, isTrue);
    expect(tester.console.fleet.sessionFor('s1')!.label, 'Survival');
    tester.page.field('Name').edit(' Main ');
    tester.page.text('Enter a name.').mustBeGone();
    expect(name.widgets<CaretField>().single.semantics.invalid, isFalse);
    tester.page.field('Tags').focus();
    tester.wait();
    expect(tester.console.fleet.sessionFor('s1')!.label, 'Main');
  });

  test('should put the saved text back on Escape', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.page.field('Name').edit('Wrong');
    tester.page.press('Escape');
    expect(tester.page.field('Name').value, 'Survival');
    expect(tester.address, '/fleet?edit=s1');
  });

  test('should not take a name from under the typing', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    void another(String name) => tester.page.run(
      () => tester.host.writeElsewhere(
        FleetManager.storageKey,
        tester.host.kept
            .read(FleetManager.storageKey)!
            .replaceFirst(RegExp('"label":"[^"]*"'), '"label":"$name"'),
      ),
    );
    final PageFind name = tester.page.field('Name');
    name.edit('From one');
    another('From two');
    tester.wait();
    expect(tester.console.fleet.sessionFor('s1')!.label, 'From two');
    expect(name.value, 'From one');
    tester.page.press('Escape');
    expect(name.value, 'From two');
    name.edit('From one');
    another('From three');
    tester.page.field('Tags').focus();
    tester.wait();
    expect(tester.console.fleet.sessionFor('s1')!.label, 'From one');
    another('From four');
    tester.wait();
    expect(name.value, 'From four');
  });

  test('should save tags in order and without repeats', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.page.field('Tags').edit('main, eu ,, main');
    tester.page.field('Tags').press('Enter');
    tester.wait();
    expect(tester.console.tags.tagsFor('s1'), <String>['eu', 'main']);
    expect(tester.page.field('Tags').value, 'eu, main');
    tester.page.role('combobox', 'Tag').mustExist();
    tester.page.button('Undo').tap();
    tester.wait();
    expect(tester.console.tags.tagsFor('s1'), isEmpty);
    tester.page.role('combobox', 'Tag').mustBeGone();
  });

  test('should say what the browser knows of the server', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    final PageFind dock = tester.page.role('complementary');
    dock.text('http://s1.test:9696').mustExist();
    dock.text('Direct').mustExist();
    dock.text(RegExp('^Paper')).mustExist();
    dock.text('Operator').mustExist();
    dock.text('Run actions and switch features').mustExist();
    dock.button('Copy Fingerprint').mustBeGone();
    dock.text('Pairing ends').mustExist();
    dock.text(RegExp(r'^\d{4}-\d\d-\d\d unless used$')).mustExist();
    tester.page.mustBeSound();
  });

  test('should say that a pairing has ended', () {
    survival.ended = 'token_revoked';
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.wait(_answers);
    final PageFind dock = tester.page.role('complementary');
    dock.text('Ended').mustExist();
    dock.text('Pairing ends').mustBeGone();
    dock.button('Pair again').mustExist();
  });

  test('should show the fingerprint in Advanced', () {
    final ScreenTester tester = _open(<TestServer>[
      survival,
      creative,
    ], advanced: true);
    tester.page.button('Copy Fingerprint').tap();
    tester.wait();
    expect(tester.host.copied, <String>[survival.profile.fingerprint]);
  });

  test('should try a silent server again', () {
    survival.down = true;
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.page.role('complementary').button('Try now').mustExist();
    tester.wait(const Duration(seconds: 60));
    survival.down = false;
    survival.calls.clear();
    tester.page.role('complementary').button('Try now').tap();
    tester.wait(const Duration(seconds: 2));
    expect(survival.calls, isNotEmpty);
    tester.page.role('complementary').button('Try now').mustBeGone();
  });

  test('should close with the server that it was about', () {
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.page.role('complementary').button('Forget server').tap();
    tester.wait();
    expect(tester.address, '/fleet');
    tester.page.field('Name').mustBeGone();
    tester.page.button('Undo').tap();
    tester.wait(_answers);
    tester.page.role('main').link(RegExp('^Survival,')).mustExist();
  });

  test('should be the same over the footer of a server', () {
    final ScreenTester tester = _open(<TestServer>[
      survival,
      creative,
    ], address: '/server/s1/console');
    tester.page.role('contentinfo').button('Online').tap();
    tester.wait();
    tester.page.field('Name').edit('Main');
    tester.page.field('Name').press('Enter');
    tester.wait();
    expect(tester.console.fleet.sessionFor('s1')!.label, 'Main');
    tester.page.button('Forget server').tap();
    tester.wait();
    expect(tester.address, '/fleet');
  });
}
