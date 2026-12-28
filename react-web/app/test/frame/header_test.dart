import 'package:arcane_ui/workbench.dart';
import 'package:react_web/frame/place_header.dart';
import 'package:react_web/frame/place_view.dart';
import 'package:react_web/routes/place.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  final List<String> done = <String>[];
  setUp(done.clear);

  HeaderView view({String? reason, bool busy = false, bool saves = false}) =>
      HeaderView(
        title: 'Packs',
        back: const NowPlace('s1'),
        tabs: const <HeaderTab>[
          HeaderTab('all', 'All'),
          HeaderTab('new', 'New', count: 3, countLabel: '3 new packs'),
        ],
        tab: 'all',
        onTab: done.add,
        secondary: HeaderAction(
          'Compare',
          onPressed: () => done.add('compare'),
        ),
        primary: HeaderAction(
          'Save',
          onPressed: () => done.add('save'),
          reason: reason,
          busy: busy,
        ),
        saves: saves,
        tools: <HeaderAction>[
          HeaderAction(
            'Refresh',
            icon: ArcaneIcon.refreshCw,
            onPressed: () => done.add('refresh'),
          ),
          HeaderAction(
            'Pin',
            icon: ArcaneIcon.pin,
            pressed: true,
            onPressed: () => done.add('pin'),
          ),
        ],
        more: <ArcaneMenuItem>[
          MenuItemAction(label: 'Export', onSelect: () => done.add('export')),
        ],
      );

  ScreenTester open(HeaderView view, {double width = 1600, String? dock}) {
    final bool phone = width < WorkSize.narrow;
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[TestServer.named('Survival')],
      address: '/server/s1',
      width: width,
      hovers: !phone,
    );
    tester.showPart(
      PlaceHeader(
        view,
        server: tester.console.stage.server,
        phone: phone,
        dock: dock,
        onDock: dock == null ? null : (bool shows) => done.add('dock $shows'),
      ),
    );
    tester.wait();
    return tester;
  }

  test('should have one heading with the place and its server', () {
    final ScreenTester tester = open(view());
    expect(tester.page.heading().count, 1);
    tester.page.heading('Packs, Survival').mustExist();
    tester.page.link('Back').mustExist();
    tester.page.mustBeSound();
  });

  test('should switch tabs and say what a count is of', () {
    final ScreenTester tester = open(view());
    final PageFind tab = tester.page.tab(RegExp('^New'));
    expect(tab.name, contains('3 new packs'));
    tab.tap();
    expect(done, <String>['new']);
  });

  test('should run every action, wherever it stands', () {
    final ScreenTester tester = open(view());
    tester.page.button('Save').tap();
    tester.page.button('Compare').tap();
    tester.page.button('Refresh').tap();
    expect(tester.page.button('Pin').isPressed, isTrue);
    tester.page.button('More actions').tap();
    tester.page.menuItem('Export').tap();
    expect(done, <String>['save', 'compare', 'refresh', 'export']);
  });

  test('should say why the main action rests, also to the keyboard', () {
    final ScreenTester tester = open(view(reason: 'Needs the Admin role'));
    final PageFind save = tester.page.button('Save, Needs the Admin role');
    expect(save.isDisabled, isTrue);
    tabTo(tester.page, save);
    tester.page.press('Enter');
    expect(done, isEmpty);
  });

  test('should not run twice what is still at work', () {
    final ScreenTester tester = open(view(busy: true));
    expect(tester.page.button('Save').isDisabled, isTrue);
  });

  test('should put the tabs in a band and the rest in the menu on a phone', () {
    final ScreenTester tester = open(view(), width: 390, dock: 'Details');
    tester.page.button('Save').mustExist();
    tester.page.button('Compare').mustBeGone();
    tester.page.button('More actions').tap();
    tester.wait();
    tester.page.menuItem('Compare').mustExist();
    tester.page.role('menuitemcheckbox', 'Pin').mustExist();
    tester.page.menuItem('Export').tap();
    tester.wait();
    tester.page.tab('Details').tap();
    expect(done, <String>['export', 'dock true']);
  });

  test('should leave saving to the bar over the footer on a phone', () {
    final ScreenTester tester = open(view(saves: true), width: 390);
    tester.page.button('Save').mustBeGone();
  });
}
