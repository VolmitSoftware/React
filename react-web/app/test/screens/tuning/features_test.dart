import 'package:mcp_link/mcp_link.dart' show Access;
import 'package:react_web/routes/place.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const Map<String, String> _advanced = <String, String>{
  'reactor.mode': 'advanced',
};

ScreenTester _open(
  TestServer server, {
  String address = '/server/s1/tuning',
  Map<String, String> kept = _advanced,
  double width = 1600,
}) => ScreenTester.open(
  servers: <TestServer>[server],
  address: address,
  kept: kept,
  width: width,
);

PageFind _list(ScreenTester tester) =>
    tester.page.role('group', 'Features and tweaks');

PageFind _switch(ScreenTester tester, String name) =>
    tester.page.role('switch', name);

/// The rows in their order, categories included.
List<String> _rows(ScreenTester tester) => <String>[
  for (final PageFind row in _list(tester).button().all) row.name,
];

void _bulk(ScreenTester tester, Pattern choice) {
  tester.page.button('More actions').tap();
  tester.page.menuItem(choice).tap();
}

void main() {
  test('should show features and tweaks by category, the rest last', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    final List<String> rows = _rows(tester);
    expect(rows.first, 'Diagnostics');
    expect(rows.sublist(rows.indexOf('Other')), <String>[
      'Other',
      'Furnace Brew Batching',
      'Shorthands',
    ]);
    expect(
      rows.indexOf('Entity Bubbler'),
      greaterThan(rows.indexOf('Entities')),
    );
    expect(rows.indexOf('Entity Bubbler'), lessThan(rows.indexOf('Hoppers')));
    tester.page.text('57 of 70 on').mustExist();
    _list(tester).text('19 of 19').mustExist();
    tester.page.mustBeSound();
  });

  test('should show the switch before the answer and offer to undo it', () {
    final TestServer server = TestServer.named('Survival')
      ..delay = const Duration(seconds: 2);
    final ScreenTester tester = _open(server);
    tester.wait(const Duration(seconds: 6));
    _switch(tester, 'Mob Stacking').tap();
    expect(_switch(tester, 'Mob Stacking').isChecked, isFalse);
    tester.page.text('Mob Stacking is off').mustBeGone();
    tester.wait(const Duration(seconds: 3));
    tester.page.text('Mob Stacking is off').mustExist();
    tester.page.text('56 of 70 on').mustExist();
    tester.page.button('Undo').tap();
    expect(_switch(tester, 'Mob Stacking').isChecked, isTrue);
    tester.wait(const Duration(seconds: 3));
    expect(server.writes, <String>[
      'PUT features/mob-stacking',
      'PUT features/mob-stacking',
    ]);
    tester.page.text('57 of 70 on').mustExist();
  });

  test('should put a switch back and say why when the server refuses', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['PUT features/mob-stacking'] = (409, 'Blocked by a preset');
    final ScreenTester tester = _open(server);
    _switch(tester, 'Mob Stacking').tap();
    tester.wait();
    expect(_switch(tester, 'Mob Stacking').isChecked, isTrue);
    tester.page.text('Mob Stacking could not be switched').mustExist();
    tester.page
        .text(RegExp('The request conflicts with server state'))
        .mustExist();
  });

  test('should open the settings of a row in Advanced', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    final PageFind row = _list(tester).button('Mob Stacking');
    expect(row.isExpanded, isFalse);
    row.tap();
    expect(row.isExpanded, isTrue);
    expect(tester.page.field('Max Stack Size').value, '10');
    expect(_list(tester).button('Entity Bubbler').semantics.expanded, isNull);
    tester.page.mustBeSound();
  });

  test('should show switches but no settings in Simple', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server, kept: const <String, String>{});
    final PageFind row = _list(tester).button('Mob Stacking');
    expect(row.semantics.expanded, isNull);
    row.tap();
    tester.wait();
    tester.page.field('Max Stack Size').mustBeGone();
    expect(server.writes, <String>['PUT features/mob-stacking']);
    tester.page.tab('Configuration').mustBeGone();
  });

  test('should show the settings of a feature with an edit in Simple', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server, kept: const <String, String>{});
    tester.allow(Access.edit);
    final Object? key =
        (tester.call('read', <String, Object?>{
                  'path': 'features/mob-stacking',
                })['settings']!
                as List<Object?>)
            .cast<Map<String, Object?>>()
            .firstWhere(
              (Map<String, Object?> each) => each['name'] == 'Max Stack Size',
            )['key'];
    tester.edit('features/mob-stacking', '$key', 20);
    tester.wait();
    _list(tester).button('Mob Stacking').tap();
    expect(tester.page.field('Max Stack Size').value, '20');
    expect(server.writes, isEmpty);
  });

  test('should switch by keyboard', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _list(tester).button('Mob Stacking').focus();
    tester.page.press('Space');
    tester.wait();
    expect(_switch(tester, 'Mob Stacking').isChecked, isFalse);
    expect(server.writes, <String>['PUT features/mob-stacking']);
    tester.page.press('Enter');
    expect(_list(tester).button('Mob Stacking').isExpanded, isTrue);
  });

  test('should keep a row that no longer passes the filter', () {
    final ScreenTester tester = _open(
      TestServer.named('Survival'),
      address: '/server/s1/tuning?kind=off',
    );
    _switch(tester, 'Mob Stacking').mustBeGone();
    _switch(tester, 'Incident Mode').tap();
    tester.wait();
    expect(_switch(tester, 'Incident Mode').isChecked, isTrue);
    tester.page.role('combobox', 'Filter').choose('On');
    tester.wait();
    tester.page.role('combobox', 'Filter').choose('Off');
    tester.wait();
    _switch(tester, 'Incident Mode').mustBeGone();
  });

  test('should filter by kind, name and what was changed', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    final PageFind filter = tester.page.role('combobox', 'Filter');
    filter.choose('Tweaks');
    tester.wait();
    _switch(tester, 'Entity Bubbler').mustExist();
    _switch(tester, 'Mob Stacking').mustBeGone();
    filter.choose('Governors');
    tester.wait();
    _switch(tester, 'Pathfinder Budget').mustExist();
    _switch(tester, 'Mob Stacking').mustBeGone();
    filter.choose('Everything');
    tester.page.field('Search').edit('stack');
    tester.wait();
    expect(_rows(tester), <String>[
      'Entities',
      'Experience Orb Merge',
      'Item Super Stacker',
      'Mob Stacking',
    ]);
    expect(tester.address, '/server/s1/tuning?q=stack');
    _switch(tester, 'Mob Stacking').tap();
    tester.wait();
    tester.page.field('Search').edit('');
    filter.choose('Changed');
    tester.wait();
    expect(_rows(tester), <String>['Entities', 'Mob Stacking']);
  });

  test('should say when nothing matches and lead back', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    tester.page.field('Search').edit('no such thing');
    tester.wait();
    tester.page.text('Nothing contains “no such thing”').mustExist();
    tester.page.role('main').button('Clear').last.tap();
    tester.wait();
    expect(tester.page.field('Search').value, '');
    expect(tester.page.field('Search').isFocused, isTrue);
    _switch(tester, 'Mob Stacking').mustExist();
  });

  test('should say when a server has none', () {
    final ScreenTester tester = _open(
      TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) {
          answers['features'] = <Object?>[];
          answers['tweaks'] = <Object?>[];
        },
      ),
    );
    tester.page.text('No features').mustExist();
  });

  test('should offer another try when nothing could be read', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['features'] = (500, 'broken');
    server.faults['tweaks'] = (500, 'broken');
    final ScreenTester tester = _open(server);
    tester.page.text('Could not load the features').mustExist();
    server.faults.clear();
    tester.page.button('Try again').tap();
    tester.wait();
    _switch(tester, 'Mob Stacking').mustExist();
  });

  test('should turn off what shows and put each back as it was', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(
      server,
      address: '/server/s1/tuning?kind=off',
    );
    _switch(tester, 'Incident Mode').tap();
    // Until its own Undo has gone.
    tester.wait(const Duration(seconds: 20));
    server.calls.clear();
    _bulk(tester, 'Turn off 1 of the 13 shown');
    tester.wait();
    tester.page.text('Turned off 1').mustExist();
    expect(server.writes, <String>['PUT features/incident-mode']);
    tester.page.button('Undo').tap();
    tester.wait();
    expect(_switch(tester, 'Incident Mode').isChecked, isTrue);
    // The one that was off before stays off.
    expect(server.writes, <String>[
      'PUT features/incident-mode',
      'PUT features/incident-mode',
    ]);
  });

  test('should stop between two switches and undo only those it made', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(
      server,
      address: '/server/s1/tuning?kind=tweaks',
    );
    server.delay = const Duration(seconds: 1);
    _bulk(tester, 'Turn off the 19 shown');
    tester.wait(const Duration(milliseconds: 2500));
    tester.page.text('Turning off 3 of 19').mustExist();
    tester.page.button('Stop').tap();
    tester.wait(const Duration(seconds: 3));
    tester.page.text('Turned off 3').mustExist();
    expect(server.writes, hasLength(3));
    server.delay = Duration.zero;
    tester.page.button('Undo').tap();
    tester.wait();
    expect(server.writes, hasLength(6));
    expect(server.writes.toSet(), hasLength(3));
    tester.page.text('57 of 70 on').mustExist();
  });

  test('should say how many of several switches failed', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['PUT tweaks/fast-fire'] = (409, 'Not now');
    final ScreenTester tester = _open(
      server,
      address: '/server/s1/tuning?kind=tweaks',
    );
    _bulk(tester, 'Turn off the 19 shown');
    tester.wait();
    tester.page.text('Turned off 18, 1 failed').mustExist();
    expect(_switch(tester, 'Fast Fire').isChecked, isTrue);
    server.calls.clear();
    tester.page.button('Undo').tap();
    tester.wait();
    expect(server.writes, hasLength(18));
    expect(server.writes, isNot(contains('PUT tweaks/fast-fire')));
  });

  test('should save the edits of features and tweaks with one press', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    tester.page.button(RegExp('^Save')).mustBeGone();
    _list(tester).button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('20');
    tester.page.button('Save 1 change').mustExist();
    _list(tester).button('Mob Stacking').tap();
    _list(tester).text('1 changed').mustExist();
    tester.page.field('Search').edit('crowd prevention');
    tester.wait();
    _list(tester).button('Entity Crowd Prevention').tap();
    tester.page.field('Max Entities Per Cluster Crowd').edit('12');
    expect(server.writes, isEmpty);
    tester.page.button('Save 2 changes').mustExist();
    tester.page.role('contentinfo').button('2 unsaved changes').mustBeGone();
    tester.go(NowPlace(tester.console.fleet.servers.single.id));
    tester.page.role('contentinfo').button('2 unsaved changes').tap();
    tester.wait();
    tester.page.press('Mod+S');
    tester.wait();
    expect(server.writes, <String>[
      'PUT features/mob-stacking/config',
      'PUT tweaks/entity-crowd-prevention/config',
    ]);
    tester.page.text('Saved 2 changes').mustExist();
    tester.page.button(RegExp('^Save')).mustBeGone();
  });

  test('should send the edits once, however often it is asked to', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _list(tester).button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('20');
    server.delay = const Duration(milliseconds: 1500);
    for (int press = 0; press < 3; press++) {
      tester.page.press('Mod+S');
      tester.wait(const Duration(milliseconds: 100));
    }
    expect(tester.page.button('Discard').isDisabled, isTrue);
    // The strip of another place has the same button.
    tester.go(const MetricsPlace('s1'));
    tester.wait(const Duration(milliseconds: 250));
    tester.page.button('Save').tap();
    tester.wait(const Duration(seconds: 2));
    expect(server.writes, <String>['PUT features/mob-stacking/config']);
    tester.page.text('Saved 1 change').mustExist();
    tester.go(const TuningPlace('s1'));
    expect(tester.page.field('Max Stack Size').value, '20');
    tester.page.button(RegExp('^Save')).mustBeGone();
  });

  test('should keep an edit that failed, with its reason', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['PUT features/mob-stacking/config'] = (400, 'Too large');
    final ScreenTester tester = _open(server);
    _list(tester).button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('9000');
    _list(tester).button('Minecart Tether').tap();
    tester.page.field('Max Block Distance').edit('16');
    tester.page.button('Save 2 changes').tap();
    tester.wait();
    tester.page.text(RegExp('Saved 1 of 2 changes')).mustExist();
    expect(tester.page.field('Max Stack Size').value, '9000');
    _list(tester).text(RegExp('Too large')).mustExist();
    tester.page.button('Save 1 change').mustExist();
    server.faults.clear();
    tester.page.button('Save 1 change').tap();
    tester.wait();
    tester.page.button(RegExp('^Save')).mustBeGone();
    _list(tester).text(RegExp('Too large')).mustBeGone();
  });

  test('should give up all edits and take that back', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _list(tester).button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('20');
    tester.page.button('Discard').tap();
    expect(tester.page.field('Max Stack Size').value, '10');
    tester.page.button('Undo').last.tap();
    expect(tester.page.field('Max Stack Size').value, '20');
    expect(server.writes, isEmpty);
  });

  test('should give up one edit with the button of its row', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    _list(tester).button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('20');
    _list(tester).button(RegExp('^Undo')).tap();
    expect(tester.page.field('Max Stack Size').value, '10');
    tester.page.button(RegExp('^Save')).mustBeGone();
  });

  test('should say when the server changed a setting under an edit', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _list(tester).button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('20');
    final Map<String, Object?> item =
        (server.answers['features']! as List<Object?>)
            .cast<Map<String, Object?>>()
            .firstWhere(
              (Map<String, Object?> each) => each['id'] == 'mob-stacking',
            );
    (item['knobs']! as List<Object?>).cast<Map<String, Object?>>().firstWhere(
      (Map<String, Object?> each) => each['key'] == 'maxStackSize',
    )['value'] = 14;
    tester.page.run(() => tester.console.server!.features.load());
    tester.wait();
    _list(tester).text('Changed on server to 14').mustExist();
    expect(tester.page.field('Max Stack Size').value, '20');
    _list(tester).button('Mob Stacking').tap();
    _list(tester).text('Changed on server').mustExist();
    _list(tester).text('1 changed').mustExist();
    _list(tester).button('Entities').tap();
    _list(tester).button('Mob Stacking').mustBeGone();
    _list(tester).text('Changed on server').mustExist();
    _list(tester).button('Entities').tap();
    _list(tester).button('Mob Stacking').tap();
    _list(tester).button('Take it').tap();
    expect(tester.page.field('Max Stack Size').value, '14');
    _list(tester).text('Changed on server to 14').mustBeGone();
  });

  test('should write to the server that is open', () {
    final TestServer first = TestServer.named('Survival');
    final TestServer second = TestServer.named('Creative', index: 3);
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[first, second],
      address: '/server/s1/tuning',
      kept: _advanced,
    );
    _list(tester).button('Mob Stacking').tap();
    tester.page.field('Max Stack Size').edit('20');
    tester.page.link(RegExp('Creative')).first.tap();
    tester.wait();
    expect(tester.address, '/server/${second.id}/tuning');
    tester.page.role('main').button(RegExp('^Save')).mustBeGone();
    tester.page.text('1 change on Survival is not saved.').mustExist();
    _switch(tester, 'Mob Stacking').tap();
    tester.wait();
    expect(first.writes, isEmpty);
    expect(second.writes, <String>['PUT features/mob-stacking']);
    tester.page.link(RegExp('Survival')).first.tap();
    tester.wait();
    tester.page.button('Save 1 change').tap();
    tester.wait();
    expect(first.writes, <String>['PUT features/mob-stacking/config']);
  });
}
