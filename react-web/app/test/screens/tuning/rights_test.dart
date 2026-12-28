import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const String _tuning = '/server/s1/tuning';
const String _packs = '/server/s1/plugins?tab=packs';

/// Every control that writes something: what it is, where, what it needs, its
/// role and its name, and the start of the row that it stands in.
typedef _Control = (
  String what,
  String address,
  _Right right,
  String role,
  String name,
  String? row,
);

enum _Right { operate, administer }

const List<_Control> _controls = <_Control>[
  (
    'a feature',
    _tuning,
    _Right.operate,
    'switch',
    'Mob Stacking',
    'Mob Stacking',
  ),
  (
    'a governor',
    _tuning,
    _Right.operate,
    'switch',
    'Pathfinder Budget',
    'Pathfinder Budget',
  ),
  (
    'a tweak',
    _tuning,
    _Right.operate,
    'switch',
    'Entity Bubbler',
    'Entity Bubbler',
  ),
  ('a preset', _tuning, _Right.administer, 'button', 'Preset', null),
  (
    'the budget of a world',
    '$_tuning?tab=worlds',
    _Right.operate,
    'spinbutton',
    'Budget, world',
    null,
  ),
  (
    'a number of the configuration',
    '$_tuning?tab=config',
    _Right.administer,
    'spinbutton',
    'Tick Budget',
    null,
  ),
  (
    'a switch of the configuration',
    '$_tuning?tab=config',
    _Right.administer,
    'switch',
    'Incident Mode',
    null,
  ),
  (
    'a harmless action',
    '/server/s1/console',
    _Right.operate,
    'button',
    'Run Collect Garbage on Survival',
    'Collect Garbage',
  ),
  (
    'an action that destroys',
    '/server/s1/console',
    _Right.administer,
    'button',
    'Run Purge Entities on Survival',
    'Purge Entities',
  ),
];

bool _may(String role, _Right right) => switch (role) {
  'admin' => true,
  'operator' => right == _Right.operate,
  _ => false,
};

ScreenTester _open(TestServer server, String address) => ScreenTester.open(
  servers: <TestServer>[server],
  address: address,
  kept: const <String, String>{'reactor.mode': 'advanced'},
);

const String _noConnection = 'No live connection';
const String _operator = 'Needs the Operator role';
const String _admin = 'Needs the Admin role';

/// What stands around a resting control has the reason in its name.
PageFind _resting(PageSearch page, String name, String reason) =>
    page.button('$name, $reason').first;

PageFind? _rowOf(PageSearch page, String? name) => switch (name) {
  final String name => <PageFind>[
    page.role('group', RegExp('^$name')),
    page.button(RegExp('^$name')),
  ].firstWhere((PageFind found) => found.exists).first,
  null => null,
};

void main() {
  for (final String role in const <String>['viewer', 'operator', 'admin']) {
    for (final (
          String what,
          String at,
          _Right right,
          String kind,
          String name,
          String? row,
        )
        in _controls) {
      final bool may = _may(role, right);
      test('should ${may ? 'give' : 'keep'} $what ${may ? 'to' : 'from'} the '
          '$role', () {
        final TestServer server = TestServer.named('Survival', role: role);
        final ScreenTester tester = _open(server, at);
        if (may) {
          expect(tester.page.role(kind, name).isDisabled, isFalse);
        } else {
          final String reason = right == _Right.operate ? _operator : _admin;
          mustBeOff(
            tester.page,
            _resting(tester.page, name, reason),
            reason,
            row: _rowOf(tester.page, row),
          );
        }
        expect(server.writes, isEmpty);
      });
    }
  }

  for (final (String what, String at, _, String kind, String name, String? row)
      in _controls) {
    test('should keep $what off without a connection', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, at);
      expect(tester.page.role(kind, name).isDisabled, isFalse);
      server.down = true;
      tester.wait(const Duration(seconds: 30));
      mustBeOff(
        tester.page,
        _resting(tester.page, name, _noConnection),
        _noConnection,
        row: _rowOf(tester.page, row),
      );
      expect(server.writes, isEmpty);
    });
  }

  test('should open the settings of a feature read only for a viewer', () {
    final TestServer server = TestServer.named('Survival', role: 'viewer');
    final ScreenTester tester = _open(server, _tuning);
    tester.page.text('read only').mustExist();
    tester.page.button('Mob Stacking').tap();
    mustBeOff(
      tester.page,
      _resting(tester.page, 'Max Stack Size', _operator),
      _operator,
    );
    tester.page.button('Mob Stacking').focus();
    tester.page.press('Space');
    tester.wait();
    expect(server.writes, isEmpty);
  });

  test('should keep the switches of all shown from a viewer', () {
    final TestServer server = TestServer.named('Survival', role: 'viewer');
    final ScreenTester tester = _open(server, '$_tuning?kind=tweaks');
    tester.page.button('More actions').tap();
    tester.wait();
    for (final String all in const <String>['Turn on', 'Turn off']) {
      final PageFind entry = tester.page.menuItem(RegExp('^$all'));
      expect(entry.isDisabled, isTrue);
      expect(entry.words, contains(_operator));
    }
  });

  test('should keep edits and not save them without a connection', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server, _tuning);
    tester.page.button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('20');
    server.down = true;
    tester.wait(const Duration(seconds: 30));
    mustBeOff(
      tester.page,
      _resting(tester.page, 'Save 1 change', _noConnection),
      _noConnection,
    );
    tester.page.press('Mod+S');
    tester.wait();
    expect(server.writes, isEmpty);
    tester.page.text(RegExp('The changes were not saved')).mustExist();
    server.down = false;
    tester.wait(const Duration(minutes: 2));
    expect(tester.page.field('Max Stack Size').value, '20');
  });

  test('should change no pack without a connection', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server, '$_packs&pack=new');
    tester.page.field('TOML content').edit('schema = "x"');
    server.down = true;
    tester.wait(const Duration(seconds: 30));
    // The field of the pack keeps the Tab key until then.
    tester.page.press('Escape');
    final PageFind main = tester.page.role('main');
    for (final String name in const <String>['Check', 'Install pack']) {
      mustBeOff(
        tester.page,
        _resting(main, name, _noConnection),
        _noConnection,
      );
    }
    tester.page.press('Mod+S');
    tester.wait();
    expect(server.writes, isEmpty);
    expect(tester.page.field('TOML content').value, 'schema = "x"');
  });

  for (final String role in const <String>['viewer', 'operator']) {
    test('should keep the packs from the $role', () {
      final TestServer server = TestServer.named('Survival', role: role);
      final ScreenTester tester = _open(
        server,
        '$_packs&pack=example.adapt-earth-mover',
      );
      tester.page.text('API packs need the Admin role').mustExist();
      tester.page.field('TOML content').mustBeGone();
      expect(server.calls, isNot(contains('GET plugin-api-packs')));
    });
  }
}
