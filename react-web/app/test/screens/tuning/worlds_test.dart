import 'package:react_web/model/world_settings.dart';
import 'package:react_web/screens/tuning/worlds_model.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

ScreenTester _open(
  TestServer server, {
  Map<String, String> kept = const <String, String>{},
  double width = 1600,
}) => ScreenTester.open(
  servers: <TestServer>[server],
  address: '/server/s1/tuning?tab=worlds',
  kept: kept,
  width: width,
);

PageFind _worlds(ScreenTester tester) => tester.page.role('group', 'Worlds');

void main() {
  test('should show the limits of every world', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    tester.page.text('5 worlds').mustExist();
    expect(tester.page.field('Budget, world').value, '32');
    expect(tester.page.field('Panic, world').value, '48');
    expect(tester.page.field('Release, world').value, '28');
    expect(tester.page.field('Budget, resources').value, '14');
    expect(_worlds(tester).text('Normal').count, 5);
    tester.page.mustBeSound();
  });

  test('should save the limits of a world together', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    tester.page.field('Budget, world').edit('34');
    tester.page.field('Panic, world').edit('50');
    tester.page.field('Budget, resources').edit('16');
    expect(server.writes, isEmpty);
    tester.page.button('Save 3 changes').tap();
    tester.wait();
    expect(server.writes, <String>['PUT worlds/world', 'PUT worlds/resources']);
    expect(tester.page.field('Budget, world').value, '34');
    tester.page.button(RegExp('^Save')).mustBeGone();
  });

  test('should hold back limits that contradict each other', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    tester.page.field('Budget, world').edit('60');
    _worlds(tester).text('Has to be above the budget, 60 ms.').mustExist();
    expect(
      tester.page.role('group', 'Panic, world').description,
      'Has to be above the budget, 60 ms.',
    );
    const String why = 'The limits of world do not fit together.';
    final PageFind save = tester.page.button('Save 1 change, $why');
    expect(save.isDisabled, isTrue);
    expect(tester.host.warns, isTrue);
    tester.page.press('Mod+S');
    tester.wait();
    expect(server.writes, isEmpty);
    tester.page.text(why).mustExist();
    tester.page.field('Panic, world').edit('70');
    _worlds(tester).text(RegExp('Has to be')).mustBeGone();
    tester.page.button('Save 2 changes').tap();
    tester.wait();
    expect(server.writes, <String>['PUT worlds/world']);
  });

  test('should give up one limit', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    tester.page.field('Budget, world').edit('60');
    _worlds(tester).button(RegExp('^Undo')).tap();
    expect(tester.page.field('Budget, world').value, '32');
    _worlds(tester).text(RegExp('Has to be')).mustBeGone();
  });

  test('should keep a limit the server refused', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['PUT worlds/world'] = (400, 'World is unloading');
    final ScreenTester tester = _open(server);
    tester.page.field('Budget, world').edit('34');
    tester.page.field('Budget, resources').edit('16');
    tester.page.button('Save 2 changes').tap();
    tester.wait();
    expect(tester.page.field('Budget, world').value, '34');
    _worlds(tester).text(RegExp('World is unloading')).first.mustExist();
    tester.page.button('Save 1 change').mustExist();
  });

  test('should say when the limits do nothing and change that', () {
    final TestServer server = TestServer.named(
      'Survival',
      change: (Map<String, Object?> answers) {
        (answers['features']! as List<Object?>)
                .cast<Map<String, Object?>>()
                .firstWhere(
                  (Map<String, Object?> each) =>
                      each['id'] == WorldsModel.limitsFeature,
                )['enabled'] =
            false;
      },
    );
    final ScreenTester tester = _open(server);
    tester.page
        .text('World limits do nothing while Per World Tick Budget is off.')
        .mustExist();
    expect(_worlds(tester).text('Not watched').count, 5);
    tester.page.button('Turn it on').tap();
    tester.wait();
    expect(server.writes, <String>['PUT features/per-world-tick-budget']);
    expect(_worlds(tester).text('Normal').count, 5);
  });

  test('should lead to the defaults and to the slowest world', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    tester.page.button('Per World Tick Budget').tap();
    tester.wait();
    expect(Uri.parse(tester.address).queryParameters, <String, String>{
      'q': 'Per World Tick Budget',
    });
    expect(tester.page.button('Per World Tick Budget').isExpanded, isTrue);
    tester.page.tab('Worlds').tap();
    tester.wait();
    tester.page.link(RegExp('^slowest')).tap();
    tester.wait();
    expect(tester.address, startsWith('/server/s1/metrics'));
  });

  test('should stay usable on a phone', () {
    final ScreenTester tester = _open(TestServer.named('Survival'), width: 390);
    tester.page.field('Budget, world').edit('33');
    tester.page.button('Save 1 change').mustExist();
    tester.page.mustBeSound();
  });

  test('should say when a server has no worlds', () {
    final ScreenTester tester = _open(
      TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) =>
            answers['worlds'] = <Object?>[],
      ),
    );
    tester.page.text('No worlds').mustExist();
  });

  test('should save to the server that is open', () {
    final TestServer first = TestServer.named('Survival');
    final TestServer second = TestServer.named('Creative', index: 3);
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[first, second],
      address: '/server/s1/tuning?tab=worlds',
    );
    tester.page.field('Budget, world').edit('34');
    tester.page.link(RegExp('Creative')).first.tap();
    tester.wait();
    expect(tester.page.field('Budget, world').value, '32');
    tester.page.field('Budget, world').edit('30');
    tester.page.role('main').button('Save 1 change').tap();
    tester.wait();
    expect(first.writes, isEmpty);
    expect(second.writes, <String>['PUT worlds/world']);
  });

  test('should want release under budget under panic', () {
    const WorldSettings world = WorldSettings(
      key: 'minecraft:world',
      name: 'world',
      pressureMode: PressureMode.normal,
      budgetMs: 32,
      panicMs: 48,
      releaseMs: 28,
    );
    expect(world.fault, isNull);
    expect(world.copyWith(panicMs: 32).fault, (
      limit: WorldLimit.panic,
      budget: 32.0,
    ));
    expect(world.copyWith(releaseMs: 32).fault, (
      limit: WorldLimit.release,
      budget: 32.0,
    ));
  });
}
