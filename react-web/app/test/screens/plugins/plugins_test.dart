import 'package:test/test.dart';

import '../../support/screen_tester.dart';

const Map<String, String> _advanced = <String, String>{
  'reactor.mode': 'advanced',
};

ScreenTester _open(
  TestServer server, {
  String address = '/server/s1/plugins',
  double width = 1600,
}) => ScreenTester.open(
  servers: <TestServer>[server],
  address: address,
  kept: _advanced,
  width: width,
);

PageFind _table(ScreenTester tester) => tester.page.role('group', 'Plugins');

List<String> _names(ScreenTester tester) => <String>[
  for (final PageFind row in _table(tester).link().all)
    row.name.split(',').first,
];

void main() {
  test('should lead with the costliest plugin', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    tester.page.text(RegExp(r'^32 plugins, [\d.]+ ms/s$')).mustExist();
    final List<String> names = _names(tester);
    expect(names, hasLength(32));
    expect(names.first, 'Iris');
    _table(tester).text(RegExp(r'^1\d\.\d\d ms/s$')).mustExist();
    tester.page.role('list', 'Cost by kind').text('Events').mustExist();
    // It has more kinds of work than there are colours.
    tester.page.role('list', 'Cost by kind').text('Other').mustExist();
    tester.page.mustBeSound();
  });

  test('should say it of a plugin that is off, and of no other', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    expect(
      <String>[
        for (final PageFind row in _table(tester).link(RegExp('abled')).all)
          row.name.split(', Version').first,
      ],
      <String>['Essentials, Disabled'],
    );
  });

  test('should sort by each column and find by name', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    tester.page.button('Plugin').tap();
    final List<String> names = _names(tester);
    expect(
      names,
      <String>[...names]..sort(
        (String a, String b) => a.toLowerCase().compareTo(b.toLowerCase()),
      ),
    );
    tester.page.field('Search').edit('edit');
    tester.wait();
    expect(_names(tester), <String>['WorldEdit']);
    tester.page.field('Search').edit('nothing like it');
    tester.wait();
    tester.page.text('Nothing contains “nothing like it”').mustExist();
    tester.page.role('main').button('Clear').last.tap();
    tester.wait();
    expect(tester.page.field('Search').isFocused, isTrue);
    expect(_names(tester), hasLength(32));
  });

  test('should keep its details in the address', () {
    final ScreenTester tester = _open(TestServer.named('Survival'));
    _table(tester).link(RegExp('^Iris')).tap();
    tester.wait();
    expect(tester.address, '/server/s1/plugins/Iris');
    final PageFind details = tester.page.role('complementary', 'Iris');
    // The row beside it shows them.
    details.text('4.0.0').mustBeGone();
    details.role('region', 'Cost by kind').text('Tasks').mustExist();
    details.link(RegExp('^Metrics of Iris')).mustExist();
    details.link('Open in the Profiler').tap();
    tester.wait();
    expect(tester.address, startsWith('/server/s1/profiler'));
  });

  test('should put the details away with a second press', () {
    final ScreenTester tester = _open(
      TestServer.named('Survival'),
      address: '/server/s1/plugins/Iris',
    );
    _table(tester).link(RegExp('^Iris')).tap();
    tester.wait();
    expect(tester.address, '/server/s1/plugins');
    tester.page.role('complementary', 'Iris').mustBeGone();
  });

  test('should say when a plugin is not there', () {
    final ScreenTester tester = _open(
      TestServer.named('Survival'),
      address: '/server/s1/plugins/Towny',
    );
    tester.page.text('No plugin named Towny on this server').mustExist();
    _table(tester).link(RegExp('^Iris')).mustExist();
  });

  test('should name the plugin that holds the cost of another', () {
    final ScreenTester tester = _open(
      TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) {
          (answers['owners']! as List<Object?>)
                  .cast<Map<String, Object?>>()
                  .firstWhere(
                    (Map<String, Object?> each) => each['id'] == 'Vault',
                  )['includedIn'] =
              'Iris';
        },
      ),
      address: '/server/s1/plugins/Vault',
    );
    _table(tester).link(RegExp('^Vault.*In Iris')).mustExist();
    tester.page.role('complementary', 'Vault').link('In Iris').tap();
    tester.wait();
    expect(tester.address, '/server/s1/plugins/Iris');
  });

  test('should take the cost from the live values of an older server', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['owners/cost'] = (404, 'not_found');
    final ScreenTester tester = _open(server);
    tester.page.text(RegExp(r'^32 plugins, [\d.]+ ms/s$')).mustExist();
    tester.page.role('list', 'Cost by kind').mustBeGone();
    expect(_table(tester).text(RegExp(r'ms/s$')).count, greaterThan(5));
  });

  test('should offer another try when the list could not be read', () {
    final TestServer server = TestServer.named('Survival');
    server.faults['owners'] = (500, 'broken');
    final ScreenTester tester = _open(server);
    tester.page.text('Could not load the plugins').mustExist();
    server.faults.clear();
    tester.page.button('Try again').tap();
    tester.wait();
    _table(tester).link(RegExp('^Iris')).mustExist();
  });

  test('should show name and cost on a phone', () {
    final ScreenTester tester = _open(TestServer.named('Survival'), width: 390);
    final PageFind iris = _table(tester).link(RegExp('^Iris'));
    iris.text(RegExp(r'^1\d\.\d\d ms/s$')).mustExist();
    tester.page.field('Search').mustExist();
    iris.tap();
    tester.wait();
    tester.page.text('Open in the Profiler').mustExist();
    tester.page.field('Search').mustBeGone();
    tester.page.mustBeSound();

    tester.page.tab('Installed').tap();
    tester.wait();
    iris.tap();
    tester.wait();
    tester.page.text('Open in the Profiler').mustExist();
  });

  test('should speak of mods on a modded server', () {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[
        TestServer.named(
          'Survival',
          change: (Map<String, Object?> answers) =>
              (answers['identity']! as Map<String, Object?>)
                ..['platform'] = 'modded'
                ..['ownerNoun'] = 'mod',
        ),
      ],
      address: '/server/s1/plugins',
      kept: _advanced,
    );
    tester.page.heading(RegExp('^Mods')).mustExist();
    tester.page.role('group', 'Mods').link().first.mustExist();
    tester.page.text(RegExp(r'^\d+ mods')).mustExist();
  });

  test('should ask for the costs only while they show', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = _open(server);
    tester.wait(const Duration(seconds: 11));
    int asked() =>
        server.calls.where((String call) => call == 'GET owners/cost').length;
    expect(asked(), greaterThan(1));
    tester.page.tab('API packs').tap();
    tester.wait();
    final int before = asked();
    tester.wait(const Duration(seconds: 20));
    expect(asked(), before);
  });
}
