import 'package:arcane_ui/workbench.dart';
import 'package:react_web/state/notifier.dart';
import 'package:react_web/ui/ui.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

final class _World extends Notifier {
  _World(this.name, this._load, {this.kind = 'Overworld'});

  final String name;
  final String kind;
  double _load;

  double get load => _load;

  set load(double next) {
    _load = next;
    notifyListeners();
  }
}

void main() {
  late _World nether;
  late _World end;
  late _World home;
  late List<String> done;

  setUp(() {
    home = _World('Home', 10);
    nether = _World('Nether', 40, kind: 'Nether');
    end = _World('End', 25, kind: 'The End');
    done = <String>[];
  });

  final List<TableColumn<_World>> columns = <TableColumn<_World>>[
    TableColumn<_World>(
      'name',
      'World',
      text: (_World world) => world.name,
      order: (_World world) => world.name,
      width: 160,
      share: 1,
    ),
    TableColumn<_World>(
      'load',
      'Load',
      text: (_World world) => '${world.load.round()}%',
      order: (_World world) => world.load,
      priority: 1,
      width: 80,
      end: true,
    ),
    TableColumn<_World>(
      'kind',
      'Kind',
      text: (_World world) => world.kind,
      priority: 2,
      width: 120,
      tip: 'Where the players are',
    ),
  ];

  ScreenTester open({double width = 1600, bool hovers = true}) =>
      ScreenTester.open(address: '/pair', width: width, hovers: hovers);

  WorkTable<_World> table({
    TableSort? sort = const TableSort('load', descending: true),
    String? active,
    Object? arrangedBy,
    List<RowTool> tools = const <RowTool>[],
    List<_World>? rows,
  }) => WorkTable<_World>(
    id: 'worlds',
    label: 'Worlds',
    columns: columns,
    rows: rows ?? <_World>[home, nether, end],
    keyOf: (_World world) => world.name,
    follows: (_World world) => <Watchable>[world],
    sort: sort,
    onSort: (TableSort next) =>
        done.add('${next.column} ${next.descending ? 'down' : 'up'}'),
    active: active,
    arrangedBy: arrangedBy,
    onOpen: (_World world) => done.add('open ${world.name}'),
    tools: tools.isEmpty ? null : (_World _) => tools,
    empty: const WorkEmpty(title: 'No worlds'),
  );

  /// The three worlds from top to bottom.
  String order(ScreenTester tester) {
    final String screen = tester.page.screen;
    final List<String> names = <String>[
      for (final String name in <String>['Home', 'Nether', 'End'])
        if (screen.contains(RegExp('^$name', multiLine: true))) name,
    ];
    int place(String name) => screen.indexOf(RegExp('^$name', multiLine: true));
    names.sort((String a, String b) => place(a).compareTo(place(b)));
    return names.join(' ');
  }

  test('should name a row by its columns', () {
    final ScreenTester tester = open()..showPart(table());
    expect(
      tester.page.button(RegExp('^Nether')).name,
      'Nether, Load 40%, Kind Nether',
    );
    tester.page.mustBeSound();
  });

  test('should sort by the head that is pressed', () {
    final ScreenTester tester = open()..showPart(table());
    expect(order(tester), 'Nether End Home');
    final PageFind load = tester.page.button('Load, descending');
    expect(load.isPressed, isTrue);
    load.tap();
    tester.page.button('World').tap();
    expect(done, <String>['load up', 'name up']);
    tester.showPart(table(sort: const TableSort('name')));
    expect(order(tester), 'End Home Nether');
  });

  test('should begin with the largest number on a head of numbers', () {
    final ScreenTester tester = open()
      ..showPart(table(sort: const TableSort('name')));
    tester.page.button('Load').tap();
    tester.page.button('World, ascending').tap();
    expect(done, <String>['load down', 'name down']);
  });

  test('should follow the values while nobody is in it', () {
    final ScreenTester tester = open()..showPart(table());
    tester.page.run(() => home.load = 90);
    expect(order(tester), 'Home Nether End');
    expect(
      tester.page.button(RegExp('^Home')).name,
      startsWith('Home, Load 90%'),
    );
  });

  test('should lead Tab to the first row until a person was in it', () {
    final ScreenTester tester = open()..showPart(table());
    tester.page.run(() => end.load = 90);
    expect(order(tester), 'End Nether Home');
    tester.page.text('Kind').focus();
    tester.page.press('Tab');
    expect(tester.page.button(RegExp('^End')).isFocused, isTrue);
    tester.page.press('ArrowDown');
    expect(tester.page.button(RegExp('^Nether')).isFocused, isTrue);
    tester.page.button('Load, descending').focus();
    tester.showPart(table(sort: const TableSort('name')));
    expect(order(tester), 'End Home Nether');
    tester.page.text('Kind').focus();
    tester.page.press('Tab');
    expect(tester.page.button(RegExp('^Nether')).isFocused, isTrue);
  });

  test('should move no row under the pointer', () {
    final ScreenTester tester = open()..showPart(table());
    tester.page.button(RegExp('^End')).hover();
    tester.page.run(() => home.load = 90);
    expect(order(tester), 'Nether End Home');
    expect(
      tester.page.button(RegExp('^Home')).name,
      startsWith('Home, Load 90%'),
    );
    tester.page.leave();
    expect(order(tester), 'Home Nether End');
  });

  test('should order at once for another filter, also under the pointer', () {
    final ScreenTester tester = open()..showPart(table(arrangedBy: ''));
    tester.page.button(RegExp('^End')).hover();
    tester.page.run(() => home.load = 90);
    tester.showPart(table(arrangedBy: 'e'));
    expect(order(tester), 'Home Nether End');
  });

  test('should build only the row that changed', () {
    final ScreenTester tester = open()..showPart(table());
    final PageBuilds builds = tester.page.buildsDuring(
      () => tester.page.run(() => nether.load = 41),
    );
    expect(builds.of<WorkRow>(), 1);
    expect(builds.of<WorkTable<_World>>(), 0);
  });

  test('should open a row and mark the open one', () {
    final ScreenTester tester = open()..showPart(table(active: 'End'));
    tester.page.button(RegExp('^Nether')).tap();
    expect(done, <String>['open Nether']);
  });

  test('should drop columns by priority where the room gets narrow', () {
    final ScreenTester tester = open()..showPart(table());
    tester.page.place('worlds', const BoxArea(0, 0, 300, 400));
    expect(tester.page.screen, isNot(contains('The End')));
    expect(tester.page.screen, contains('25%'));
    tester.page.place('worlds', const BoxArea(0, 0, 500, 400));
    expect(tester.page.screen, contains('The End'));
  });

  test('should show every value in two lines on a phone', () {
    final ScreenTester tester = open(width: 390, hovers: false)
      ..showPart(table());
    expect(tester.page.screen, contains('The End'));
    expect(tester.page.screen, contains('25%'));
    tester.page.button('Load, descending').mustBeGone();
    tester.page.mustBeSound();
  });

  test('should sort by a menu on a phone, where no head shows', () {
    final ScreenTester tester = open(width: 390, hovers: false)
      ..showPart(table());
    final PageFind menu = tester.page.button('Sort by, Load, descending');
    PageFind choice(String name) => tester.page.role('menuitemradio', name);
    menu.tap();
    expect(choice('Load').isChecked, isTrue);
    expect(choice('Descending').isChecked, isTrue);
    choice('Kind').mustBeGone();
    choice('World').tap();
    menu.tap();
    choice('Ascending').tap();
    expect(done, <String>['name up', 'load up']);
    tester.showPart(table(rows: <_World>[home]));
    menu.mustBeGone();
  });

  test('should say more about a column to the keyboard and to a finger', () {
    final ScreenTester tester = open()..showPart(table());
    final PageFind head = tester.page.role('note', 'Kind');
    tabTo(tester.page, head);
    tester.wait();
    tester.page.text('Where the players are').mustExist();
    final ScreenTester finger = open(hovers: false)..showPart(table());
    finger.page.text('Where the players are').mustBeGone();
    finger.page.role('note', 'Kind').tap();
    finger.wait();
    finger.page.text('Where the players are').mustExist();
  });

  group('tools', () {
    final RowTool pin = RowTool(
      'Pin',
      icon: ArcaneIcon.pin,
      onPressed: () => done.add('pin'),
    );
    const RowTool clear = RowTool(
      'Clear',
      more: true,
      reason: 'Needs the Admin role',
    );

    ScreenTester show(List<RowTool> tools) {
      final ScreenTester tester = open()
        ..showPart(table(rows: <_World>[home], tools: tools));
      tester.page.button(RegExp('^Home')).hover();
      return tester;
    }

    test('should stand on the row and in its menu', () {
      final ScreenTester tester = show(<RowTool>[
        pin,
        RowTool('Copy', more: true, onPressed: () => done.add('copy')),
        clear,
      ]);
      tester.page.button('Pin, Home').tap();
      tester.page.button(RegExp('^More actions')).tap();
      expect(tester.page.role('menuitem', RegExp('^Clear')).isDisabled, isTrue);
      expect(tester.page.screen, contains('Needs the Admin role'));
      tester.page.role('menuitem', 'Copy').tap();
      expect(done, <String>['pin', 'copy']);
    });

    test('should say why when the whole menu is off', () {
      final ScreenTester tester = show(<RowTool>[pin, clear]);
      tester.page.button(RegExp('^More actions')).tap();
      final PageFind entry = tester.page.menuItem(RegExp('^Clear'));
      expect(entry.isDisabled, isTrue);
      expect(entry.words, contains('Needs the Admin role'));
    });
  });

  test('should say so when there is no row', () {
    final ScreenTester tester = open()..showPart(table(rows: <_World>[]));
    tester.page.text('No worlds').mustExist();
    tester.page.button('World').mustBeGone();
  });

  test('should fold a group by its name', () {
    final ScreenTester tester = open();
    WorkTable<_World> grouped({required bool open}) =>
        WorkTable<_World>.grouped(
          id: 'worlds',
          label: 'Worlds',
          columns: columns,
          groups: <TableGroup<_World>>[
            TableGroup<_World>(
              id: 'busy',
              label: 'Busy',
              count: 1,
              rows: <_World>[nether],
              open: open,
              onToggle: (bool next) => done.add('busy $next'),
            ),
            TableGroup<_World>(
              id: 'calm',
              label: 'Calm',
              rows: <_World>[home, end],
            ),
          ],
          keyOf: (_World world) => world.name,
        );
    tester.showPart(grouped(open: true));
    expect(order(tester), 'Nether Home End');
    tester.page.byId('worlds-head-busy').tap();
    expect(done, <String>['busy false']);
    tester.showPart(grouped(open: false));
    expect(tester.page.screen, isNot(contains('40%')));
    expect(tester.page.screen, contains('10%'));
  });

  test('should build only the rows in sight of a long table', () {
    final ScreenTester tester = open()
      ..showPart(
        table(
          rows: <_World>[
            for (int index = 0; index < 400; index++)
              _World('World $index', index.toDouble()),
          ],
        ),
      );
    expect(tester.page.builds.of<WorkRow>(), lessThan(120));
    tester.page.button(RegExp(r'^World 399,')).mustExist();
  });

  test('should keep what stands under the rows of a long table', () {
    final ScreenTester tester = open()
      ..showPart(
        WorkTable<_World>(
          id: 'worlds',
          label: 'Worlds',
          columns: columns,
          rows: <_World>[
            for (int index = 0; index < WorkTable.longFrom + 1; index++)
              _World('World $index', index.toDouble()),
          ],
          keyOf: (_World world) => world.name,
          under: (_World world) =>
              world.load == 60 ? const TextRun('Broken') : null,
        ),
      );
    tester.page.text('Broken').mustExist();
  });

  test('should follow the values of a long table', () {
    final List<_World> many = <_World>[
      for (int index = 0; index < 400; index++) _World('World $index', 10),
    ];
    final ScreenTester tester = open()
      ..showPart(table(rows: many, sort: const TableSort('name')));
    tester.page.run(() => many.first.load = 60);
    tester.wait();
    tester.page.button('World 0, Load 60%, Kind Overworld').mustExist();
    tester.page.text('60%').mustExist();
  });
}
