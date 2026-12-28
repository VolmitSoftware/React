import 'dart:convert';

import 'package:arcane_ui/workbench.dart';
import 'package:react_web/frame/place_header.dart';
import 'package:react_web/host/react_host.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/screens/servers/servers_table.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/preferences.dart';
import 'package:react_web/state/server_tags_store.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';
import '../../support/test_server_key.dart';

const Duration _answers = Duration(seconds: 5);

ScreenTester _open(
  List<TestServer> servers, {
  String address = '/fleet',
  bool advanced = false,
  Map<String, List<String>> tags = const <String, List<String>>{},
  double width = 1600,
  bool hovers = true,
}) {
  final ScreenTester tester = ScreenTester.open(
    servers: servers,
    address: address,
    width: width,
    hovers: hovers,
    kept: <String, String>{
      if (advanced) Preferences.modeKey: 'advanced',
      if (tags.isNotEmpty) ServerTagsStore.storageKey: jsonEncode(tags),
    },
  );
  tester.wait(_answers);
  return tester;
}

extension on ScreenTester {
  PageFind get table => page.role('main').role('group', 'Servers');

  /// The names in the table from the top.
  List<String> get order => <String>[
    for (final PageFind row in table.link().all) row.name.split(',').first,
  ];

  PageFind row(String name) => table.link(RegExp('^$name,'));

  /// Opens the menu of a row and takes [item] in it.
  void choose(String name, String item) {
    row(name).hover();
    table.button(RegExp('^More actions, $name')).tap();
    wait();
    page.menuItem(item).tap();
    wait();
  }
}

void main() {
  late TestServerKey key;
  setUpAll(() async => key = await TestServerKey.create());

  test('should know a pairing that another tab kept for itself', () {
    final TestServer survival = TestServer.named('Survival');
    final ServerCredential elsewhere = survival.credential
        .copyWith(remember: false)
        .withoutBearer();
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[survival],
      address: '/fleet',
      kept: <String, String>{
        FleetManager.storageKey: jsonEncode(<Object?>[elsewhere.toJson()]),
      },
    );
    tester.wait(_answers);
    expect(tester.row('Survival').name, 'Survival, Problem Pairing ended');
  });

  test('should put the servers first that need a person', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival', health: ServerHealth.critical),
      TestServer.named('Minigames', index: 1)..down = true,
      TestServer.named('Archive', index: 4),
      TestServer.named('Old', index: 5, ended: 'token_revoked'),
    ]);
    expect(tester.order, <String>[
      'Old',
      'Minigames',
      'Survival',
      'Archive',
      'Creative',
    ]);
    expect(tester.row('Survival').name, contains('Low TPS +'));
    expect(tester.row('Minigames').name, contains('Not reachable'));
    expect(tester.row('Old').name, contains('Pairing ended'));
    expect(tester.row('Creative').name, contains('Healthy'));
    tester.page.role('main').text('5 servers').mustExist();
    tester.page.mustBeSound();
  });

  test('should open a server at its worst problem', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival', health: ServerHealth.critical),
    ]);
    tester.row('Survival').tap();
    tester.wait();
    expect(tester.address, '/server/s1?problem=ticks-per-second');
    tester.go(const ServersPlace());
    tester.row('Creative').tap();
    tester.wait();
    expect(tester.address, '/server/s4');
  });

  test('should narrow the table by a count, until nothing is left', () {
    final TestServer minigames = TestServer.named('Minigames', index: 1)
      ..down = true;
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival', health: ServerHealth.critical),
      minigames,
    ]);
    tester.page.button('1 not reachable').tap();
    expect(tester.order, <String>['Minigames']);
    expect(tester.page.button('1 not reachable').isPressed, isTrue);
    tester.page.button('1 critical').tap();
    expect(tester.order, <String>['Survival']);
    tester.page.button('1 critical').tap();
    expect(tester.order, hasLength(3));

    tester.page.button('1 not reachable').tap();
    minigames.down = false;
    tester.wait(const Duration(seconds: 40));
    tester.page.button('1 not reachable').mustBeGone();
    expect(tester.order, hasLength(3));
  });

  test('should count a server that was paired twice once', () {
    final TestServer survival = TestServer.named('Survival');
    final ServerCredential second = ServerCredential.fromJson(<String, Object?>{
      ...survival.credential.toJson(),
      'id': 'again',
    });
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[survival, TestServer.named('Creative', index: 3)],
      address: '/fleet',
      kept: <String, String>{
        FleetManager.storageKey: jsonEncode(<Object?>[
          survival.credential.toJson(),
          second.toJson(),
          TestServer.named('Creative', index: 3).credential.toJson(),
        ]),
      },
    );
    tester.wait(_answers);
    expect(tester.order, hasLength(3));
    tester.page.role('main').text('2 servers').mustExist();
  });

  test('should sort by a head and turn the order', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival', health: ServerHealth.critical),
      TestServer.named('Archive', index: 4),
    ]);
    tester.page.button('Server').tap();
    expect(tester.order, <String>['Archive', 'Creative', 'Survival']);
    tester.page.button('Server, ascending').tap();
    expect(tester.order, <String>['Survival', 'Creative', 'Archive']);
    expect(tester.page.button('Server, descending').isPressed, isTrue);
  });

  test('should filter by a tag that stands in the address', () {
    final ScreenTester tester = _open(
      <TestServer>[
        TestServer.named('Creative', index: 3),
        TestServer.named('Survival'),
      ],
      tags: const <String, List<String>>{
        's1': <String>['eu', 'main'],
        's4': <String>['us'],
      },
    );
    tester.page.role('combobox', 'Tag').choose('eu');
    tester.wait();
    expect(tester.address, '/fleet?tag=eu');
    expect(tester.order, <String>['Survival']);
    tester.page.role('main').text('1 server').mustExist();

    tester.go(const ServersPlace(tag: 'gone'));
    tester.page.text('No server has the tag “gone”').mustExist();
    tester.page.button('Show all').tap();
    tester.wait();
    expect(tester.address, '/fleet');
    expect(tester.order, hasLength(2));
  });

  test('should offer no tags where no server has one', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival'),
    ]);
    tester.page.role('combobox', 'Tag').mustBeGone();
    tester.page.role('combobox', 'Compare').mustExist();
  });

  test('should have the open details again when it comes back', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival'),
    ], address: '/fleet?edit=s1');
    final PageFind details = tester.page.role('complementary').field('Name');
    details.mustExist();
    tester.page.tab(RegExp('^Alerts')).tap();
    tester.wait();
    details.mustBeGone();
    tester.page.tab('Servers').tap();
    tester.wait();
    expect(details.value, 'Survival');
    expect(tester.address, '/fleet?edit=s1');
    tester.go(const NowPlace('s1'));
    tester.page.link('All servers').tap();
    tester.wait();
    details.mustExist();

    tester.page.press('Escape');
    tester.wait();
    details.mustBeGone();
    tester.go(const NowPlace('s1'));
    tester.page.link('All servers').tap();
    tester.wait();
    details.mustBeGone();
    expect(tester.address, '/fleet');
  });

  test('should show the details again for another press on Edit', () {
    final ScreenTester tester = _open(
      <TestServer>[
        TestServer.named('Creative', index: 3),
        TestServer.named('Survival'),
      ],
      address: '/fleet?edit=s1',
      width: 390,
      hovers: false,
    );
    final PageFind name = tester.page.role('main').field('Name');
    void leave() {
      tester.page.tab('Servers').tap();
      tester.wait();
      name.mustBeGone();
      tester.page.tab('Details').mustExist();
    }

    name.mustExist();
    leave();
    tester.row('Survival').focus();
    tester.table.button(RegExp('^Edit')).last.tap();
    tester.wait();
    expect(name.value, 'Survival');

    leave();
    tester.page.button('All servers, Show servers').tap();
    tester.wait();
    tester.page.role('navigation')
      ..link(RegExp('^Survival')).mustExist()
      ..button('Edit, Survival').mustBeGone();
  });

  test('should forget a server, and bring it back with its tags', () {
    final ScreenTester tester = _open(
      <TestServer>[
        TestServer.named('Creative', index: 3),
        TestServer.named('Survival'),
      ],
      tags: const <String, List<String>>{
        's1': <String>['eu'],
      },
    );
    final String token = tester.console.fleet.sessionFor('s1')!.tokenId;
    tester.choose('Survival', 'Forget server');
    expect(tester.order, <String>['Creative']);
    tester.page.text('Forgot Survival').mustExist();
    expect(
      tester.host.kept.read(ServerTagsStore.storageKey),
      isNot(contains('eu')),
    );
    tester.page.button('Undo').tap();
    tester.wait(_answers);
    expect(tester.order, hasLength(2));
    expect(tester.console.fleet.servers.last.id, 's1');
    expect(tester.console.fleet.sessionFor('s1')!.tokenId, token);
    expect(tester.console.tags.tagsFor('s1'), <String>['eu']);
  });

  test('should end the pairing on the server once Undo has gone', () {
    final TestServer survival = TestServer.named('Survival');
    final TestServer hidden = TestServer.named(
      'Hidden',
      index: 2,
      relayKey: key,
    );
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      survival,
      hidden,
    ]);
    for (final TestServer server in <TestServer>[survival, hidden]) {
      final String name = server.profile.label;
      tester.choose(name, 'Forget server');
      tester.wait(const Duration(seconds: 8));
      expect(server.writes, isEmpty, reason: name);
      tester.wait(const Duration(seconds: 4));
      tester.page.button('Undo').mustBeGone();
      expect(server.writes, <String>['DELETE token'], reason: name);
      expect(server.answers, isNotEmpty);
    }
    expect(tester.order, <String>['Creative']);
  });

  test('should not end a pairing that Undo has brought back', () {
    final TestServer survival = TestServer.named('Survival');
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      survival,
    ]);
    tester.choose('Survival', 'Forget server');
    tester.page.button('Undo').tap();
    tester.wait(const Duration(seconds: 15));
    expect(survival.writes, isEmpty);
    expect(tester.order, hasLength(2));
  });

  test('should not tag a server that was forgotten since', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival'),
    ], address: '/fleet?edit=s1');
    final PageFind tags = tester.page.field('Tags');
    tags.edit('eu');
    tags.press('Enter');
    tags.edit('eu, main');
    tags.press('Enter');
    tester.wait();
    tester.page.role('complementary').button('Forget server').tap();
    tester.wait();
    tester.page.button('Undo').last.tap();
    tester.wait();
    expect(tester.console.tags.tagsFor('s1'), isEmpty);
  });

  test('should bring acknowledged alerts back with a forgotten server', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival', health: ServerHealth.critical),
    ]);
    tester.page.run(
      () => tester.console.acknowledge(tester.console.alerts.of('s1')),
    );
    tester.wait();
    expect(tester.console.alerts.open, isEmpty);
    tester.choose('Survival', 'Forget server');
    tester.page.button('Undo').first.tap();
    tester.wait(_answers);
    expect(tester.console.alerts.open, isEmpty);
    expect(tester.console.alerts.acknowledged, isNotEmpty);
  });

  test('should forget a proxy together with the servers behind it', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.proxy(
        'Lobby',
        members: <TestServer>[
          TestServer.named('Skyblock', index: 1),
          TestServer.named('Events', index: 2),
        ],
      ),
    ]);
    tester.wait(_answers);
    expect(tester.order, hasLength(4));
    expect(tester.row('Lobby').name, contains('servers online'));
    tester.choose('Lobby', 'Forget server');
    expect(tester.order, <String>['Creative']);
    tester.page.text('Forgot Lobby and 2 servers behind it').mustExist();
    tester.page.button('Undo').tap();
    tester.wait(_answers);
    expect(tester.order, hasLength(4));
  });

  test('should lead to pairing where the last server is forgotten', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Survival'),
    ], address: '/fleet');
    tester.choose('Survival', 'Forget server');
    tester.page.heading('Pair a server').mustExist();
    tester.page.button('Undo').tap();
    tester.wait();
    expect(tester.order, <String>['Survival']);
  });

  test('should lead to a new pairing from an ended one', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Old', index: 5, ended: 'token_revoked'),
    ]);
    tester.row('Old').hover();
    tester.table.button('Pair again, Old').tap();
    tester.wait();
    expect(tester.address, '/pair?server=s6');
    tester.page.heading('Pair Old').mustExist();
    tester.page.button('Copy /react web pair role=admin').mustExist();
  });

  test('should keep the files of connections for Advanced', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival'),
    ]);
    tester.page.button('More actions').mustBeGone();
  });

  group('connections', () {
    late ScreenTester tester;
    setUp(
      () => tester = _open(
        <TestServer>[
          TestServer.named('Creative', index: 3),
          TestServer.named('Survival'),
        ],
        advanced: true,
        tags: const <String, List<String>>{
          's1': <String>['eu'],
        },
      ),
    );

    void take(String item) {
      tester.page.role('main').button('More actions').tap();
      tester.wait();
      tester.page.menuItem(item).tap();
      tester.wait();
    }

    test('should save them with their tokens', () {
      take('Export connections (contains access tokens)');
      tester.page.text('Exported 2 servers').mustExist();
      final String file = utf8.decode(
        tester.host.saved['reactor-fleet-2-servers.json']!,
      );
      expect(file, contains('"kind":"reactor-fleet"'));
      expect(
        file,
        contains(tester.console.fleet.sessionFor('s1')!.credential.bearer),
      );
      tester.host.saves = false;
      take('Export connections (contains access tokens)');
      tester.page
          .text('Could not save reactor-fleet-2-servers.json')
          .mustExist();
    });

    test('should put a file in place of the list and take that back', () {
      final TestServer other = TestServer.named('Archive', index: 4);
      tester.host.picks = PickedText(
        'fleet.json',
        jsonEncode(<String, Object?>{
          'kind': 'reactor-fleet',
          'version': 1,
          'servers': <Object?>[other.credential.toJson(), 'broken'],
        }),
      );
      take('Import connections');
      expect(tester.order, <String>['Archive']);
      tester.page.text('Imported 1 server in place of 2').mustExist();
      tester.page.text('1 entry could not be read').mustExist();
      tester.page.button('Undo').tap();
      tester.wait(_answers);
      expect(tester.order, <String>['Creative', 'Survival']);
      expect(tester.console.tags.tagsFor('s1'), <String>['eu']);
    });

    test('should change nothing for a file that is none', () {
      tester.host.picks = const PickedText('notes.json', 'hello');
      take('Import connections');
      tester.page.text('Invalid JSON').mustExist();
      expect(tester.order, hasLength(2));
      tester.host.picks = null;
      take('Import connections');
      expect(tester.order, hasLength(2));
    });

    test('should forget all servers and take that back', () {
      take('Forget 2 servers');
      tester.page.heading('Pair a server').mustExist();
      tester.page.text('Forgot 2 servers').mustExist();
      tester.page.button('Undo').tap();
      tester.wait(_answers);
      expect(tester.order, <String>['Creative', 'Survival']);
      expect(tester.console.tags.tagsFor('s1'), <String>['eu']);
    });
  });

  test('should take the first servers from a file', () {
    final ScreenTester tester = _open(const <TestServer>[], advanced: true);
    tester.host.picks = PickedText(
      'fleet.json',
      jsonEncode(<String, Object?>{
        'kind': 'reactor-fleet',
        'version': 1,
        'servers': <Object?>[
          TestServer.named('Creative', index: 3).credential.toJson(),
          TestServer.named('Survival').credential.toJson(),
        ],
      }),
    );
    tester.page.role('main').button('More actions').tap();
    tester.wait();
    tester.page.menuItem('Import connections').tap();
    tester.wait();
    tester.page.text('Imported 2 servers').mustExist();
    expect(tester.order, hasLength(2));
    tester.page.button('Undo').tap();
    tester.wait();
    tester.page.heading('Pair a server').mustExist();
  });

  test('should show role and path in Advanced', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3, role: 'viewer'),
      TestServer.named('Survival'),
    ], advanced: true);
    expect(tester.row('Creative').name, contains('Role Viewer, Path Direct'));
    expect(tester.row('Survival').name, contains('Role Admin'));
  });

  test('should show the counts and the menu of a row on a phone', () {
    final ScreenTester tester = _open(
      <TestServer>[
        TestServer.named('Creative', index: 3),
        TestServer.named('Survival', health: ServerHealth.critical),
      ],
      width: 390,
      hovers: false,
    );
    tester.page.button('1 critical').tap();
    expect(tester.order, <String>['Survival']);
    tester.table.button(RegExp('^More actions, Survival')).tap();
    tester.wait();
    tester.page.menuItem('Pair again').mustExist();
    tester.page.mustBeSound();
  });

  test('should draw only its rows for new values', () {
    final ScreenTester tester = _open(<TestServer>[
      TestServer.named('Creative', index: 3),
      TestServer.named('Survival'),
    ]);
    tester.wait(const Duration(seconds: 10));
    final PageBuilds builds = tester.page.buildsDuring(
      () => tester.wait(const Duration(seconds: 2)),
    );
    expect(builds.of<PlaceHeader>(), 0);
    expect(builds.of<ServersTable>(), 0);
    // Two in the side column and two in the table.
    expect(builds.of<WorkRow>(), 4);
  });

  test('should bring the details up on a phone, and the list back', () {
    final ScreenTester tester = _open(
      <TestServer>[
        TestServer.named('Creative', index: 3),
        TestServer.named('Survival'),
      ],
      width: 390,
      hovers: false,
    );
    tester.table.button('Edit, Creative').tap();
    tester.wait();
    expect(tester.page.field('Name').value, 'Creative');
    tester.page.tab('Servers').tap();
    tester.wait();
    expect(tester.order, hasLength(2));
  });
}
