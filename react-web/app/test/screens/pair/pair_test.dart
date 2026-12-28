import 'package:react_web/routes/place.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

/// Nothing is saved, and [servers] can be paired.
ScreenTester _open(
  List<TestServer> servers, {
  String address = '/pair',
  bool advanced = false,
  double width = 1600,
}) => ScreenTester.open(
  servers: servers,
  address: address,
  width: width,
  kept: <String, String>{
    FleetManager.storageKey: '[]',
    if (advanced) Preferences.modeKey: 'advanced',
  },
);

void main() {
  late TestServer survival;
  setUp(() => survival = TestServer.named('Survival'));

  test('should say how to get a link and copy the command', () {
    final ScreenTester tester = _open(<TestServer>[survival], address: '/');
    tester.page.heading('Pair a server').mustExist();
    tester.page.button('Copy /react web pair').tap();
    tester.wait();
    expect(tester.host.copied, <String>['/react web pair']);
    expect(
      tester.page.link('Connection setup').semantics,
      isNotNull,
      reason: tester.page.outline,
    );
    tester.page.mustBeSound();
  });

  test('should keep the command from the left in Hebrew', () {
    final ScreenTester tester = ScreenTester.open(
      host: TestHost(
        servers: <TestServer>[survival],
        address: '/pair',
        languages: const <String>['he-IL'],
      ),
    );
    tester.page.heading('Pair a server').mustBeGone();
    expect(readingOf(tester.page, '/react web pair'), BoxReading.leftToRight);
    tester.page.button(RegExp('/react web pair')).tap();
    tester.wait();
    expect(tester.host.copied, <String>['/react web pair']);
  });

  test('should say why a text is no link', () {
    final ScreenTester tester = _open(<TestServer>[survival]);
    final PageFind field = tester.page.field('Pairing link');
    field.focus();
    tester.page.press('Enter');
    tester.page.text('Paste the link from the console or chat.').mustExist();
    field.edit('https://react.test/pair');
    tester.page.text('Paste the link from the console or chat.').mustBeGone();
    expect(field.widgets<CaretField>().single.semantics.invalid, isFalse);
    tester.page.press('Enter');
    tester.page.text('This is not a pairing link.').mustExist();
    expect(field.description, 'This is not a pairing link.');
    expect(field.widgets<CaretField>().single.semantics.invalid, isTrue);
  });

  test('should take a link that a chat broke into lines', () {
    final ScreenTester tester = _open(<TestServer>[survival]);
    final String link = tester.page.run(survival.link);
    tester.page
        .field('Pairing link')
        .edit('${link.substring(0, 60)}\n ${link.substring(60)}');
    tester.page.heading('Pair Survival').mustExist();
    tester.page.text('See performance, players and incidents').mustExist();
    tester.page.text('Run actions and switch features').mustExist();
    tester.page.text('Works until 14:40, once').mustExist();
    tester.page.text('Operator').mustBeGone();
    expect(tester.page.focused.name, 'Pair');
    tester.page.mustBeSound();
  });

  test('should pair with a link from the address and forget its code', () {
    survival = TestServer.named('Survival', role: 'operator');
    final ScreenTester tester = _open(<TestServer>[survival]);
    final String link = tester.page.run(survival.link);
    final ScreenTester opened = ScreenTester.open(
      servers: <TestServer>[survival],
      address: '/pair#${link.split('#').last}',
      kept: <String, String>{FleetManager.storageKey: '[]'},
    );
    expect(opened.address, '/pair');
    opened.page.heading('Pair Survival').mustExist();
    opened.page.button('Pair').tap();
    opened.wait(const Duration(seconds: 2));
    expect(survival.writes, <String>['POST pair']);
    opened.page.text('Paired with Survival').mustExist();
    expect(opened.address, startsWith('/server/'));
    expect(opened.console.fleet.servers.single.label, 'Survival');
    expect(opened.console.fleet.servers.single.remember, isTrue);
  });

  test('should say when the link in the address is damaged', () {
    ScreenTester opened(String address) =>
        ScreenTester.open(servers: <TestServer>[survival], address: address);
    final ScreenTester plain = opened('/pair');
    plain.page.text('This is not a pairing link.').mustBeGone();
    for (final String left in <String>['RCT2.abc', 'RCT3.', 'hello']) {
      final ScreenTester damaged = opened('/pair#$left');
      damaged.page.text('This is not a pairing link.').mustExist();
      damaged.page.field('Pairing link').mustExist();
      expect(damaged.address, '/pair');
    }
  });

  test('should keep the token only for the tab when it is not to remember', () {
    final ScreenTester tester = _open(<TestServer>[survival]);
    tester.page.field('Pairing link').edit(tester.page.run(survival.link));
    tester.page.role('switch', 'Remember this browser').tap();
    tester.page.button('Pair').tap();
    tester.wait(const Duration(seconds: 2));
    expect(tester.console.fleet.servers.single.remember, isFalse);
    expect(
      tester.host.kept.read(FleetManager.storageKey),
      isNot(contains('bearer')),
    );
  });

  test('should send a link that looks old and let the server judge it', () {
    // The clock of this computer runs an hour ahead.
    final ScreenTester tester = _open(<TestServer>[survival]);
    final String link = tester.page.run(
      () => survival.link(works: const Duration(minutes: -50)),
    );
    tester.page.field('Pairing link').edit(link);
    tester.page.text('Works until 13:40, once').mustExist();
    tester.page.text('This link expired.').mustBeGone();
    tester.page.button('Pair').tap();
    tester.wait();
    expect(survival.writes, <String>['POST pair']);
    tester.page.text('This link expired.').mustExist();
    tester.page.button('Pair').mustBeGone();
    expect(tester.page.field('Pairing link').isFocused, isTrue);
  });

  test('should name the way out of each refusal', () {
    for (final (String code, String title, bool keeps)
        in const <(String, String, bool)>[
          ('pairing_used', 'This link was already used.', false),
          ('pairing_revoked', 'This link was revoked.', false),
          ('rate_limited', 'The server is busy.', true),
          (
            'origin_not_allowed',
            "The server does not accept this page's address.",
            true,
          ),
        ]) {
      final TestServer server = TestServer.named('Survival')
        ..faults['pair'] = (403, code);
      final ScreenTester tester = _open(<TestServer>[server]);
      tester.page.field('Pairing link').edit(tester.page.run(server.link));
      tester.page.button('Pair').tap();
      tester.wait();
      tester.page.text(title).mustExist();
      expect(tester.page.button('Pair').exists, keeps, reason: code);
      expect(tester.page.field('Pairing link').exists, !keeps, reason: code);
      if (code == 'origin_not_allowed') {
        tester.page.button('Copy "https://react.test"').tap();
        tester.wait();
        expect(tester.host.copied, <String>['"https://react.test"']);
      }
    }
  });

  test('should say that a server does not answer and pair on a second try', () {
    survival.down = true;
    final ScreenTester tester = _open(<TestServer>[survival]);
    tester.page.field('Pairing link').edit(tester.page.run(survival.link));
    tester.page.press('Enter');
    tester.wait(const Duration(seconds: 4));
    tester.page.text('The server did not answer.').mustExist();
    expect(tester.page.focused.name, 'Pair');
    survival.down = false;
    tester.page.press('Enter');
    tester.wait(const Duration(seconds: 2));
    expect(tester.address, startsWith('/server/'));
  });

  test('should stay where it is after Cancel, also when it was accepted', () {
    survival.delay = const Duration(seconds: 1);
    final ScreenTester tester = _open(<TestServer>[survival]);
    tester.page.field('Pairing link').edit(tester.page.run(survival.link));
    tester.page.button('Pair').tap();
    tester.wait(const Duration(milliseconds: 200));
    expect(
      tester.page.button(RegExp('^Pairing with Survival')).isDisabled,
      isTrue,
    );
    expect(tester.page.focused.name, 'Cancel');
    tester.page.press('Escape');
    tester.page.field('Pairing link').mustExist();
    tester.wait(const Duration(seconds: 2));
    expect(tester.address, '/pair');
    tester.page.text('Survival is paired').mustExist();
    tester.page.button('Open').tap();
    tester.wait();
    expect(tester.address, startsWith('/server/'));
  });

  test('should not come back to a place that the person left', () {
    survival.delay = const Duration(seconds: 1);
    final ScreenTester tester = _open(<TestServer>[survival]);
    tester.page.field('Pairing link').edit(tester.page.run(survival.link));
    tester.page.button('Pair').tap();
    tester.go(const SettingsPlace());
    tester.wait(const Duration(seconds: 2));
    expect(tester.address, '/settings');
    tester.page.text('Survival is paired').mustExist();
  });

  test('should take a second link that is opened in the same tab', () {
    final TestServer creative = TestServer.named('Creative', index: 3);
    final ScreenTester tester = _open(<TestServer>[survival, creative]);
    tester.page.field('Pairing link').edit(tester.page.run(survival.link));
    tester.page.heading('Pair Survival').mustExist();
    final String code = tester.page.run(creative.link).split('#').last;
    tester.page.run(
      () =>
          (tester.host.history as MemoryHistory).open(Uri.parse('/pair#$code')),
    );
    tester.wait();
    tester.page.heading('Pair Creative').mustExist();
    expect(tester.address, '/pair');
  });

  test('should have the parts of a link and the name in Details', () {
    final ScreenTester tester = _open(<TestServer>[survival]);
    tester.page
        .field('Pairing link')
        .edit(tester.page.run(() => survival.link(label: 'laptop')));
    tester.page.text(survival.profile.fingerprint).mustBeGone();
    tester.page.field('Browser name').mustBeGone();
    tester.page.button('Details').tap();
    tester.page.button('Copy Fingerprint').tap();
    tester.wait();
    expect(tester.host.copied, <String>[survival.profile.fingerprint]);
    tester.page.text('https://${survival.host}').mustExist();
    tester.page.text('laptop').mustExist();
    final PageFind name = tester.page.field('Browser name');
    expect(name.value, 'Chrome on macOS');
    name.edit('Office');
    survival.delay = const Duration(seconds: 1);
    tester.page.button('Pair').tap();
    tester.wait(const Duration(milliseconds: 200));
    expect(name.isDisabled, isTrue);
    tester.wait(const Duration(seconds: 3));
    expect(survival.pairedAs, 'Office');
    tester.page.mustBeSound();
  });

  test('should give an entry whose pairing ended a new one in place', () {
    final TestServer old = TestServer.named('Old', ended: 'token_revoked');
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[old, TestServer.named('Creative', index: 3)],
      address: '/server/s1',
    );
    tester.console.tags.setTags('s1', <String>['eu']);
    tester.wait(const Duration(seconds: 3));
    tester.page.heading('Pair Old').mustExist();
    tester.page.button('Copy /react web pair role=admin').mustExist();
    tester.page.field('Pairing link').edit(tester.page.run(old.link));
    tester.page.button('Pair').tap();
    tester.wait(const Duration(seconds: 3));
    expect(tester.address, '/server/s1');
    tester.page.heading('Now, Old').mustExist();
    expect(tester.console.fleet.servers, hasLength(2));
    expect(tester.console.tags.tagsFor('s1'), <String>['eu']);
  });
}
