import 'package:react_web/host/react_host.dart';
import 'package:react_web/routes/place.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const Map<String, String> _advanced = <String, String>{
  'reactor.mode': 'advanced',
};
const String _list = '/server/s1/plugins?tab=packs';
const String _mover = '$_list&pack=example.adapt-earth-mover';
const String _text = '''
schema = "react.plugin-api/v1"
id = "community.towns"

[[metrics]]
id = "towns"
''';

ScreenTester _open(
  TestServer server, {
  String address = _list,
  Map<String, String> kept = _advanced,
  TestHost? host,
}) => ScreenTester.open(
  servers: <TestServer>[server],
  address: address,
  kept: kept,
  host: host,
);

PageFind _table(ScreenTester tester) => tester.page.role('group', 'API packs');
PageFind _main(ScreenTester tester) => tester.page.role('main');
PageFind _field(ScreenTester tester) => tester.page.field('TOML content');

void main() {
  group('the list', () {
    test('should show every pack with what it does', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      _main(tester).text('2 packs').mustExist();
      final PageFind mover = _table(tester).link(RegExp('^Adapt Earth Mover'));
      mover.text('Working').mustExist();
      mover.text('3 of 3').mustExist();
      tester.page.mustBeSound();
    });

    test('should lead with what does not work', () {
      final ScreenTester tester = _open(
        TestServer.named('Survival', health: ServerHealth.critical),
      );
      tester.page.tab('API packs 2 API packs with a problem').mustExist();
      _main(tester).text('2 with a problem').mustExist();
      _table(tester).text('community-broken.toml').mustExist();
      _table(tester).text('Unknown key root.legacyMode').mustExist();
      _table(tester).text('Partly working').mustExist();
      tester.page.mustBeSound();
    });

    test('should show the metrics of a pack in Advanced', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      _table(tester).button(RegExp('^Contents, Adapt Earth Mover')).tap();
      final PageFind metrics = tester.page.role(
        'group',
        'Metrics of Adapt Earth Mover',
      );
      metrics.text('plugin-api-example-execution-ops').mustExist();
      expect(metrics.text('Available').count, 3);
    });

    test('should show no metrics in Simple', () {
      final ScreenTester tester = _open(
        TestServer.named('Survival'),
        kept: const <String, String>{},
      );
      _table(tester).link(RegExp('^Adapt Earth Mover')).mustExist();
      _table(tester).button(RegExp('Adapt Earth Mover')).mustBeGone();
    });

    test('should lead to the first pack when there is none', () {
      final ScreenTester tester = _open(
        TestServer.named(
          'Survival',
          change: (Map<String, Object?> answers) =>
              answers['plugin-api-packs'] = <String, Object?>{
                'folder': '/plugins/React/plugin-apis',
                'packs': <Object?>[],
                'errors': <Object?>[],
              },
        ),
      );
      tester.page.text('No packs installed').mustExist();
      _main(tester).button('New pack').last.tap();
      tester.wait();
      expect(tester.address, '$_list&pack=new');
    });

    test('should copy the folder of the server', () {
      final ScreenTester tester = _open(TestServer.named('Survival'));
      tester.page.button('More actions').tap();
      tester.page.menuItem('Copy folder path').tap();
      tester.wait();
      expect(tester.host.copied.single, contains('plugins/React/plugin-apis'));
    });

    test('should delete a pack only after a yes', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server);
      void ask() {
        _table(tester).link(RegExp('^Adapt Earth Mover')).secondaryTap();
        tester.page.menuItem('Delete').tap();
        tester.wait();
      }

      ask();
      tester.page
          .dialog('Delete example.adapt-earth-mover from Survival?')
          .button('Cancel')
          .tap();
      tester.wait();
      expect(server.writes, isEmpty);
      ask();
      tester.page.dialog().button('Delete').tap();
      tester.wait();
      expect(server.writes, <String>[
        'DELETE plugin-api-packs/example.adapt-earth-mover',
      ]);
      _table(tester).link(RegExp('^Adapt Earth Mover')).mustBeGone();
      tester.page.text('Deleted example.adapt-earth-mover').mustExist();
    });

    test('should offer another try when a pack could not be deleted', () {
      final TestServer server = TestServer.named('Survival');
      const String path = 'DELETE plugin-api-packs/example.adapt-earth-mover';
      server.faults[path] = (500, 'broken');
      final ScreenTester tester = _open(server);
      _table(tester).link(RegExp('^Adapt Earth Mover')).secondaryTap();
      tester.page.menuItem('Delete').tap();
      tester.wait();
      tester.page.dialog().button('Delete').tap();
      tester.wait();
      tester.page
          .text('example.adapt-earth-mover could not be deleted')
          .mustExist();
      server.faults.clear();
      tester.page.button('Try again').tap();
      tester.wait();
      _table(tester).link(RegExp('^Adapt Earth Mover')).mustBeGone();
    });

    test('should show nothing and ask nothing without the right', () {
      final TestServer server = TestServer.named('Survival', role: 'operator');
      final ScreenTester tester = _open(server);
      tester.page.text('API packs need the Admin role').mustExist();
      _main(tester).button('New pack').mustBeGone();
      expect(server.calls, isNot(contains('GET plugin-api-packs')));
    });
  });

  group('the text', () {
    test('should show a pack with its facts', () {
      final ScreenTester tester = _open(
        TestServer.named('Survival'),
        address: _mover,
      );
      _main(tester).text('Adapt Earth Mover').mustExist();
      _main(tester).text('Adapt 2.4.0').mustExist();
      _main(tester).text('adapt-ability-ops.toml').mustExist();
      expect(_field(tester).value, contains('targetPlugin = "Adapt"'));
      expect(_main(tester).button('Save').isDisabled, isTrue);
      tester.page.mustBeSound();
    });

    test('should install a new pack and stay with it', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '$_list&pack=new');
      expect(_main(tester).button('Install pack').isDisabled, isTrue);
      _field(tester).edit(_text);
      _main(tester).button('Install pack').tap();
      tester.wait();
      expect(server.writes, <String>[
        'POST plugin-api-packs/validate',
        'PUT plugin-api-packs/community.towns',
      ]);
      expect(tester.address, '$_list&pack=community.towns');
      expect(_field(tester).value, _text);
      expect(_main(tester).button('Save').isDisabled, isTrue);
      tester.page.text('Installed community.towns').mustExist();
    });

    test('should lead to the pack after saving by keyboard', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '$_list&pack=new');
      _field(tester).edit(_text);
      tester.page.press('Mod+S');
      tester.wait(const Duration(seconds: 3));
      expect(server.writes, contains('PUT plugin-api-packs/community.towns'));
      expect(tester.address, '$_list&pack=community.towns');
    });

    test('should check without saving', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '$_list&pack=new');
      _main(tester).button('Check').tap();
      tester.wait();
      expect(server.writes, <String>['POST plugin-api-packs/validate']);
      _main(tester).text('Valid, 1 metric').mustExist();
      _field(tester).edit('schema = "x"');
      _main(tester).text('Valid, 1 metric').mustBeGone();
      _main(tester).button('Check').tap();
      tester.wait();
      _main(tester).text('Missing schema, id or [[metrics]]').mustExist();
      expect(
        _field(tester).description,
        contains('Missing schema, id or [[metrics]]'),
      );
      expect(
        _field(tester).widgets<CaretField>().single.semantics.invalid,
        isTrue,
      );
    });

    test('should lead to the line that is wrong', () {
      final TestServer server = TestServer.named('Survival');
      server.faults['POST plugin-api-packs/validate'] = (
        400,
        'Unknown key root.legacyMode',
      );
      final ScreenTester tester = _open(server, address: '$_list&pack=new');
      _field(tester).edit('$_text\n# end');
      _field(tester).edit(
        _text.replaceFirst('[[metrics]]', 'legacyMode = 1\n\n[[metrics]]'),
      );
      _main(tester).button('Install pack').tap();
      tester.wait();
      _main(tester).text('Unknown key root.legacyMode').mustExist();
      _main(tester).button('Go to line 4').mustExist();
      expect(server.writes, <String>['POST plugin-api-packs/validate']);
      expect(tester.address, '$_list&pack=new');
      expect(_field(tester).value, contains('legacyMode'));
    });

    test('should keep the text of a pack while others are open', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: _mover);
      final String text = '${_field(tester).value}# note\n';
      _field(tester).edit(text);
      _main(tester).text('Not saved').mustExist();
      tester.go(const PacksPlace('s1'));
      _table(tester).text('Not saved').mustExist();
      _table(tester).link(RegExp('^PlaceholderAPI Server')).tap();
      tester.wait();
      expect(_field(tester).value, contains('placeholderapi'));
      tester.go(const PacksPlace('s1', pack: 'example.adapt-earth-mover'));
      expect(_field(tester).value, text);
    });

    test('should give up the text of one pack and take that back', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: _mover);
      void discard() {
        tester.page.button('More actions').tap();
        tester.page.menuItem('Discard').tap();
        tester.wait();
      }

      final String saved = _field(tester).value;
      tester.page.button('More actions').tap();
      tester.page.menuItem('Discard').mustBeGone();
      tester.page.press('Escape');
      tester.go(const PacksPlace('s1', pack: 'new'));
      _field(tester).edit(_text);
      tester.go(const PacksPlace('s1', pack: 'example.adapt-earth-mover'));
      _field(tester).edit('$saved# note\n');
      discard();
      expect(_field(tester).value, saved);
      expect(_main(tester).button('Save').isDisabled, isTrue);
      tester.page.button('Undo').tap();
      expect(_field(tester).value, '$saved# note\n');
      discard();
      tester.go(const PacksPlace('s1', pack: 'new'));
      expect(_field(tester).value, _text);
      expect(server.writes, isEmpty);
    });

    test('should name what a changed id does', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: _mover);
      _field(tester).edit(_text);
      _main(tester).button('Install as a second pack').mustExist();
      _field(tester).edit(
        _text.replaceFirst('community.towns', 'example.placeholderapi-server'),
      );
      _main(tester).button('Replace example.placeholderapi-server').tap();
      tester.wait();
      final PageFind dialog = tester.page.dialog(
        'Replace example.placeholderapi-server on Survival?',
      );
      dialog.button('Cancel').tap();
      tester.wait();
      expect(server.writes, isEmpty);
      _main(tester).button('Replace example.placeholderapi-server').tap();
      tester.wait();
      dialog.button('Replace example.placeholderapi-server').tap();
      tester.wait();
      expect(
        server.writes.last,
        'PUT plugin-api-packs/example.placeholderapi-server',
      );
      expect(tester.address, '$_list&pack=example.placeholderapi-server');
    });

    test('should take a text from a file and save a copy', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '$_list&pack=new');
      tester.host.picks = PickedText(
        'towns.toml',
        _text.replaceAll('\n', '\r\n'),
      );
      tester.page.button('More actions').tap();
      tester.page.menuItem('Open a file').tap();
      tester.wait();
      expect(_field(tester).value, _text);
      tester.page.button('More actions').tap();
      tester.page.menuItem('Save a copy').tap();
      tester.wait();
      expect(tester.host.saved.keys, <String>['community.towns.toml']);
    });

    test('should lead back to the list after deleting the open pack', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: _mover);
      tester.page.button('More actions').tap();
      tester.page.menuItem('Delete').tap();
      tester.wait();
      tester.page.dialog().button('Delete').tap();
      tester.wait();
      expect(tester.address, _list);
      _main(tester).text('1 pack').mustExist();
    });

    test('should say when a pack is not on the server', () {
      final ScreenTester tester = _open(
        TestServer.named('Survival'),
        address: '$_list&pack=towns',
      );
      tester.page.text('No pack named towns on this server').mustExist();
      _main(tester).button('API packs').tap();
      tester.wait();
      expect(tester.address, _list);
    });

    test('should leave a text alone when Tuning is saved', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '$_list&pack=new');
      _field(tester).edit(_text);
      tester.go(const TuningPlace('s1', tab: TuningTab.worlds));
      _main(tester).button('Discard').mustBeGone();
      tester.page.field('Budget, world').edit('34');
      _main(tester).button('Save 1 change').tap();
      tester.wait();
      expect(server.writes, <String>['PUT worlds/world']);
      tester.page.field('Budget, world').edit('36');
      _main(tester).button('Discard').tap();
      tester.go(const PacksPlace('s1', pack: PacksPlace.newPack));
      expect(_field(tester).value, _text);
    });

    test('should have the key that saves', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = _open(server, address: '$_list&pack=new');
      _field(tester).edit(_text);
      tester.page.press('Control+s');
      tester.wait();
      expect(server.writes, contains('PUT plugin-api-packs/community.towns'));
    });

    test('should install on the server that is open', () {
      final TestServer first = TestServer.named('Survival');
      final TestServer second = TestServer.named('Creative', index: 3);
      final ScreenTester tester = ScreenTester.open(
        servers: <TestServer>[first, second],
        address: '$_list&pack=new',
        kept: _advanced,
      );
      _field(tester).edit(_text);
      tester.go(PacksPlace(second.id, pack: PacksPlace.newPack));
      expect(_field(tester).value, isNot(_text));
      _field(tester).edit(_text);
      _main(tester).button('Install pack').tap();
      tester.wait();
      expect(first.writes, isEmpty);
      expect(second.writes, contains('PUT plugin-api-packs/community.towns'));
    });
  });
}
