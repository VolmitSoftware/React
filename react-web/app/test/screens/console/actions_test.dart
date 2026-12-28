import 'package:react_web/state/use_counts.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

ScreenTester _open(
  TestServer server, {
  String address = '/server/s1/console',
  Map<String, String> kept = const <String, String>{},
}) => ScreenTester.open(
  servers: <TestServer>[server],
  address: address,
  kept: kept,
);

PageFind _list(ScreenTester tester) => tester.page.role('group', 'Actions');

PageFind _run(ScreenTester tester, String action) =>
    tester.page.button('Run $action on Survival');

void main() {
  test('should run a plain action at once and show what came of it', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _run(tester, 'Collect Garbage').tap();
    tester.wait(const Duration(milliseconds: 200));
    expect(server.writes, <String>['POST actions/collect-garbage/execute']);
    tester.page.dialog().mustBeGone();
    final PageFind runs = tester.page.role('group', 'Recent runs');
    runs.text('Queued').mustExist();
    tester.wait(const Duration(milliseconds: 600));
    runs.text('Running').mustExist();
    tester.wait(const Duration(seconds: 3));
    runs.text('Done').mustExist();
    runs.text('Collect Garbage finished').mustBeGone();
    runs.button(RegExp('^Collect Garbage')).tap();
    tester.page.text('Collect Garbage finished').mustExist();
    tester.page.mustBeSound();
  });

  test('should ask for values and send them', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _run(tester, 'Capture Profile').tap();
    final PageFind dialog = tester.page.dialog('Capture Profile on Survival');
    dialog.text(RegExp('^Captures an on-demand')).mustExist();
    expect(dialog.field('Duration').value, '30');
    dialog.field('Duration').edit('45');
    tester.page.mustBeSound();
    dialog.button('Run').tap();
    tester.wait();
    dialog.mustBeGone();
    expect(server.writes, <String>['POST actions/capture-profile/execute']);
    expect(
      tester.console.server!.actions.recent.single.values,
      <String, Object?>{'seconds': 45},
    );
  });

  test('should ask before a destructive action runs', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _run(tester, 'Purge Entities').tap();
    final PageFind dialog = tester.page.dialog(
      'Run Purge Entities on Survival?',
    );
    dialog.button('Cancel').tap();
    tester.wait();
    dialog.mustBeGone();
    expect(server.writes, isEmpty);
    _run(tester, 'Purge Entities').tap();
    dialog.button('Run').tap();
    tester.wait();
    expect(server.writes, <String>['POST actions/purge-entities/execute']);
  });

  test('should block a run while a required value is missing or wrong', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _run(tester, 'Purge Entities').tap();
    final PageFind dialog = tester.page.dialog();
    dialog.field('Radius').edit('');
    expect(dialog.button('Run').isDisabled, isTrue);
    dialog.text('Required').mustExist();
    dialog.field('Radius').edit('far');
    dialog.text('Enter a whole number.').mustExist();
    expect(dialog.button('Run').isDisabled, isTrue);
    dialog.field('Radius').edit('12');
    expect(dialog.button('Run').isDisabled, isFalse);
  });

  test('should keep the dialog and its values after a refusal', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['POST actions/capture-profile/execute'] = (
      409,
      'A profile is being captured already',
    );
    final ScreenTester tester = _open(server);
    _run(tester, 'Capture Profile').tap();
    final PageFind dialog = tester.page.dialog();
    dialog.field('Duration').edit('45');
    dialog.button('Run').tap();
    tester.wait();
    dialog.text('A profile is being captured already').mustExist();
    expect(dialog.field('Duration').value, '45');
    server.faults.clear();
    dialog.button('Run').tap();
    tester.wait();
    dialog.mustBeGone();
  });

  test('should disable Run in the dialog when the connection drops', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _run(tester, 'Capture Profile').tap();
    server.down = true;
    tester.wait(const Duration(seconds: 30));
    tester.page.dialog().button('Run, No live connection').mustExist();
    expect(server.writes, isEmpty);
  });

  test('should run again with the same values', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    _run(tester, 'Capture Profile').tap();
    tester.page.dialog().field('Duration').edit('45');
    tester.page.dialog().button('Run').tap();
    tester.wait(const Duration(seconds: 4));
    tester.page.button('Run Capture Profile again').tap();
    expect(tester.page.dialog().field('Duration').value, '45');
  });

  test('should lead with the most used and hold the order for the visit', () {
    final ScreenTester tester = _open(
      TestServer.named('Survival'),
      kept: <String, String>{UseCounts.storageKey: '{"purge-chunks":3}'},
    );
    List<String> names() => <String>[
      for (final PageFind row in _list(tester).button().all)
        if (!row.name.startsWith('Run ')) row.name,
    ];
    final List<String> before = names();
    expect(before.first, 'Purge Chunks');
    for (int run = 0; run < 4; run++) {
      _run(tester, 'Collect Garbage').tap();
      tester.wait();
    }
    expect(names(), before);
    tester.page.link('Tuning').tap();
    tester.wait();
    tester.page.link(RegExp('^Console')).tap();
    tester.wait();
    expect(names().first, 'Collect Garbage');
  });

  test('should open the action of the address once', () {
    final ScreenTester tester = _open(
      TestServer.named('Survival'),
      address: '/server/s1/console?action=collect-garbage',
    );
    tester.wait();
    final PageFind dialog = tester.page.dialog('Collect Garbage on Survival');
    dialog.mustExist();
    expect(tester.address, '/server/s1/console');
    tester.page.press('Escape');
    tester.wait();
    dialog.mustBeGone();
  });

  test('should lead a role that may not run it to the row', () {
    final TestServer server = TestServer.named('Survival', role: 'operator');
    final ScreenTester tester = _open(
      server,
      address: '/server/s1/console?action=purge-entities',
    );
    tester.wait();
    tester.page.dialog().mustBeGone();
    expect(tester.page.focused.name, 'Purge Entities');
    expect(server.writes, isEmpty);
  });

  test('should offer another try when the list could not be read', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['actions'] = (500, 'broken');
    final ScreenTester tester = _open(server);
    tester.page.text('Could not load the actions').mustExist();
    server.faults.clear();
    tester.page.button('Try again').tap();
    tester.wait();
    tester.page.text('Collect Garbage').mustExist();
  });

  test('should say when a server offers none', () {
    final ScreenTester tester = _open(
      TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) =>
            answers['actions'] = <Object?>[],
      ),
    );
    tester.page.text('No actions available').mustExist();
  });
}
