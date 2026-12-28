import 'package:mcp_link/mcp_link.dart';
import 'package:react_web/model/world_settings.dart';
import 'package:react_web/state/server_session.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

const String _crowd = 'tweaks/entity-crowd-prevention';
const String _most = 'maxEntitiesPerClusterCrowd';
const String _named = 'protectNamedEntities';

ScreenTester _open({
  List<TestServer>? servers,
  String address = '/',
  Access access = Access.edit,
}) => ScreenTester.open(
  servers: servers ?? <TestServer>[TestServer.named('Survival')],
  address: address,
)..allow(access);

ServerSession _server(ScreenTester page) => page.console.fleet.sessions.first;

Json _changes(List<Json> changes, String revision, {bool dryRun = false}) =>
    <String, Object?>{
      'revision': revision,
      'changes': changes,
      if (dryRun) 'dryRun': true,
    };

Json _set(String path, String key, Object? value) => <String, Object?>{
  'path': path,
  'key': key,
  'value': value,
};

Json _reset(String path, String key) => <String, Object?>{
  'path': path,
  'key': key,
  'reset': true,
};

Json _first(Json answer) =>
    (answer['changes']! as List<Object?>).first! as Json;

Json _setting(ScreenTester page, String path, String key) =>
    (page.call('read', <String, Object?>{'path': path})['settings']!
            as List<Object?>)
        .cast<Json>()
        .firstWhere((Json each) => each['key'] == key);

String _wrong(ScreenTester page, List<Json> changes) =>
    page.refusal('edit', _changes(changes, page.revision));

void main() {
  group('reading', () {
    test('lists every kind with paths that read takes', () {
      final ScreenTester page = _open();
      for (final String kind in <String>[
        'features',
        'tweaks',
        'worlds',
        'config',
        'packs',
      ]) {
        final Json listed = page.call('list', <String, Object?>{
          'kind': kind,
          'limit': 1,
        });
        final Json entry = (listed['items']! as List<Object?>).single! as Json;
        final Json read = page.call('read', <String, Object?>{
          'path': entry['path'],
        });
        expect(read['name'], entry['name'], reason: kind);
        expect(read['settings'], hasLength(entry['settings']! as int));
      }
    });

    test('gives a schema of the values', () {
      final Json answer = _open().call('schema', <String, Object?>{
        'path': _crowd,
      });
      final Json values = (answer['schema']! as Json)['properties']! as Json;
      expect((values[_most]! as Json)['type'], 'integer');
      expect((values[_named]! as Json)['type'], 'boolean');
      expect((values[_named]! as Json)['description'], contains('named'));
    });

    test('says where to look when a path is wrong', () {
      expect(
        _open().refusal('read', <String, Object?>{'path': 'tweaks/none'}),
        contains('react_list'),
      );
    });

    test('hides the value of a secret and never sets it', () {
      final ScreenTester page = _open(
        servers: <TestServer>[
          TestServer.named(
            'Survival',
            change: (Map<String, Object?> answers) {
              final Json section =
                  ((answers['config']! as Json)['sections']! as List<Object?>)
                          .first!
                      as Json;
              (section['nodes']! as List<Object?>).add(<String, Object?>{
                'key': 'main.networkSecret',
                'label': 'Network Secret',
                'type': 'string',
                'value': 'hunter2',
              });
            },
          ),
        ],
      );
      final Json hidden = _setting(
        page,
        'config/Performance',
        'main.networkSecret',
      );
      expect(hidden['secret'], isTrue);
      expect('$hidden', isNot(contains('hunter2')));
      expect(
        _wrong(page, <Json>[
          _set('config/Performance', 'main.networkSecret', 'x'),
        ]),
        contains('secret'),
      );
    });

    test('names what a proxy does not have', () {
      final ScreenTester page = _open(
        servers: <TestServer>[TestServer.proxy('Proxy')],
      );
      expect(
        page.refusal('list', <String, Object?>{'kind': 'features'}),
        contains('is a proxy and has no settings'),
      );
    });

    test('gives the reason when the server does not answer', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester page = _open(servers: <TestServer>[server]);
      server.faults['tweaks'] = (500, 'internal_error');
      expect(
        page.refusal('list', <String, Object?>{'kind': 'tweaks'}),
        isNot(contains('The page failed')),
      );
    });
  });

  group('an edit', () {
    test('waits with the unsaved changes and sends nothing', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester page = _open(servers: <TestServer>[server]);
      final String before = page.revision;
      final Json answer = page.edit(_crowd, _most, 7);

      expect(answer['revision'], isNot(before));
      expect(answer['unsaved'], 1);
      expect(_first(answer)['after'], 7);
      expect(
        _server(page).tweaks.editOf('entity-crowd-prevention', _most)?.value,
        7,
      );
      expect(_setting(page, _crowd, _most)['server'], isNot(7));
      expect(server.writes, isEmpty);
      expect(
        page.page.text('A program prepared 1 change for Survival').exists,
        isTrue,
      );
    });

    test('is one step for undo and redo', () {
      final ScreenTester page = _open();
      final String before = page.revision;
      final Json answer = page.call(
        'edit',
        _changes(<Json>[
          _set(_crowd, _most, 7),
          _set(_crowd, _named, false),
        ], before),
      );
      expect(answer['unsaved'], 2);

      final Json back = page.call('undo', <String, Object?>{
        'revision': answer['revision'],
      });
      expect(back['revision'], before);
      expect(_server(page).edits.count, 0);
      expect(
        page.page.text('A program prepared 2 changes for Survival').exists,
        isFalse,
      );

      final Json again = page.call('redo', <String, Object?>{
        'revision': before,
      });
      expect(again['revision'], answer['revision']);
      expect(_server(page).edits.count, 2);
    });

    test('puts back what the person had typed', () {
      final ScreenTester page = _open();
      page.call('list', <String, Object?>{'kind': 'tweaks'});
      page.page.run(
        () =>
            _server(page).tweaks
                .stageKnob('entity-crowd-prevention', _most, 99),
      );
      final Json answer = page.edit(_crowd, _most, 7);
      expect(_first(answer)['before'], 99);
      page.call('undo', <String, Object?>{'revision': answer['revision']});
      expect(
        _server(page).tweaks.editOf('entity-crowd-prevention', _most)?.value,
        99,
      );
    });

    test('is refused once something has changed since the revision', () {
      final ScreenTester page = _open();
      final String old = page.revision;
      final Json answer = page.edit(_crowd, _most, 7);
      expect(
        page.refusal('edit', _changes(<Json>[_set(_crowd, _most, 8)], old)),
        'Stale revision. Read the project again.',
      );
      page.page.run(
        () =>
            _server(page).tweaks
                .stageKnob('entity-crowd-prevention', _named, false),
      );
      expect(
        page.refusal('undo', <String, Object?>{'revision': answer['revision']}),
        'Stale revision. Read the project again.',
      );
      expect(
        page.refusal('undo', <String, Object?>{'revision': page.revision}),
        'No matching edit for this revision.',
      );
    });

    test('stages nothing when one of the changes is wrong', () {
      final ScreenTester page = _open();
      expect(
        _wrong(page, <Json>[
          _set(_crowd, _most, 7),
          _set(_crowd, _named, 'yes'),
        ]),
        contains(_named),
      );
      expect(_server(page).edits.count, 0);
    });

    test('says which value fits', () {
      final ScreenTester page = _open();
      expect(
        _wrong(page, <Json>[_set(_crowd, _most, 1.5)]),
        contains('whole number'),
      );
      expect(
        _wrong(page, <Json>[_set(_crowd, _most, null)]),
        contains('whole number'),
      );
      expect(
        _wrong(page, <Json>[_set('config/Performance', 'main.language', 'xx')]),
        contains('en_US, de_DE'),
      );
      expect(
        _wrong(page, <Json>[_set('config/Performance', 'tick-budget-ms', '4')]),
        contains('a number'),
      );
      expect(_wrong(page, <Json>[_set(_crowd, 'most', 1)]), contains(_most));
      expect(
        _wrong(page, <Json>[_set(_crowd, _most, 1), _set(_crowd, _most, 2)]),
        contains('twice'),
      );
      expect(
        _wrong(page, <Json>[
          <String, Object?>{'path': _crowd, 'key': _most},
        ]),
        contains('value or reset'),
      );
    });

    test('leaves the switch of a feature to the person', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester page = _open(servers: <TestServer>[server]);
      expect(
        _wrong(page, <Json>[_set(_crowd, 'enabled', false)]),
        contains('The person switches'),
      );
      expect(server.writes, isEmpty);
    });

    test('takes an unsaved change back with reset', () {
      final ScreenTester page = _open();
      page.edit(_crowd, _most, 7);
      final Json answer = page.call(
        'edit',
        _changes(<Json>[_reset(_crowd, _most)], page.revision),
      );
      expect(answer['unsaved'], 0);
      expect(_first(answer)['after'], _first(answer)['server']);
    });

    test('changes nothing with the value of the server', () {
      final ScreenTester page = _open();
      final Object? now = _setting(page, _crowd, _most)['value'];
      final String before = page.revision;
      expect(page.edit(_crowd, _most, now)['revision'], before);
      expect(
        page.refusal('undo', <String, Object?>{'revision': before}),
        'No matching edit for this revision.',
      );
    });

    test('only says what would change with dryRun', () {
      final ScreenTester page = _open(access: Access.read);
      final String before = page.revision;
      final Json answer = page.edit(_crowd, _most, 7, dryRun: true);
      expect(answer['dryRun'], isTrue);
      expect(answer['revision'], before);
      expect(_first(answer)['after'], 7);
      expect(_server(page).edits.count, 0);
      expect(
        page.refusal('edit', _changes(<Json>[_set(_crowd, _most, 7)], before)),
        'Read-only session. Edit draft is disabled.',
      );
    });

    test('waits while the person types', () {
      final ScreenTester page = _open();
      page.host.link.typing = true;
      expect(
        page.refusal(
          'edit',
          _changes(<Json>[_set(_crowd, _most, 7)], page.revision),
        ),
        'Finish the current editor action first.',
      );
    });

    test('is refused for a pairing without the right', () {
      final ScreenTester viewer = _open(
        servers: <TestServer>[TestServer.named('Survival', role: 'viewer')],
      );
      expect(
        _wrong(viewer, <Json>[_set(_crowd, _most, 7)]),
        'Needs the Operator role (Survival).',
      );
      final ScreenTester operator = _open(
        servers: <TestServer>[TestServer.named('Survival', role: 'operator')],
      );
      expect(
        _wrong(operator, <Json>[
          _set('config/Performance', 'sampling-interval', 40),
        ]),
        'Needs the Admin role (Survival).',
      );
    });

    test('keeps the limits of a world in their order', () {
      final ScreenTester page = _open();
      expect(
        _wrong(page, <Json>[_set('worlds/world', 'budget', 60)]),
        contains('panic has to be above budget, 60 ms'),
      );
      expect(
        _wrong(page, <Json>[_set('worlds/world', 'release', -1)]),
        contains('0 or more'),
      );
      page.call(
        'edit',
        _changes(<Json>[
          _set('worlds/world', 'budget', 60),
          _set('worlds/world', 'panic', 80),
        ], page.revision),
      );
      expect(_server(page).worlds.editOf('world', WorldLimit.panic)?.value, 80);
    });

    test('prepares the text of a new pack, which the server checks', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester page = _open(servers: <TestServer>[server]);
      final String text = '${_setting(page, 'packs/new', 'text')['value']}';
      page.edit('packs/new', 'text', '$text\n# mine');
      expect(_server(page).drafts.textOf('new'), endsWith('# mine'));
      final Json checked = page.call('validate');
      expect(_first(checked)['path'], 'packs/new');
      expect(_first(checked)['valid'], isA<bool>());
      expect(
        server.writes.where((String call) => !call.contains('validate')),
        isEmpty,
      );
    });
  });

  group('the message about an edit', () {
    test('takes the edit back', () {
      final ScreenTester page = _open();
      final String before = page.revision;
      page.edit(_crowd, _most, 7);
      page.page.button('Undo').tap();
      page.wait();
      expect(page.revision, before);
      expect(
        page.call('redo', <String, Object?>{'revision': before})['unsaved'],
        1,
      );
    });

    test('leaves what the person has changed since', () {
      final ScreenTester page = _open();
      page.call(
        'edit',
        _changes(<Json>[
          _set(_crowd, _most, 7),
          _set(_crowd, _named, false),
        ], page.revision),
      );
      page.page.run(
        () =>
            _server(page).tweaks.stageKnob('entity-crowd-prevention', _most, 8),
      );
      page.page.button('Undo').tap();
      page.wait();
      expect(
        _server(page).tweaks.editOf('entity-crowd-prevention', _most)?.value,
        8,
      );
      expect(
        _server(page).tweaks.editOf('entity-crowd-prevention', _named),
        isNull,
      );
    });
  });

  test('validate names every unsaved change and who can save it', () {
    final ScreenTester page = _open();
    expect(page.call('validate')['personCanSave'], isFalse);
    page.edit(_crowd, _most, 7);
    final Json answer = page.call('validate');
    expect(_first(answer)['key'], _most);
    expect(_first(answer)['value'], 7);
    expect(answer['problems'], 0);
    expect(answer['personCanSave'], isTrue);
  });

  test('the revision is the same for the same unsaved changes', () {
    final ScreenTester page = _open();
    final String clean = page.revision;
    final Object? first = page.edit(_crowd, _most, 7)['revision'];
    page.page.run(
      () => _server(page).tweaks.unstageKnob('entity-crowd-prevention', _most),
    );
    expect(page.revision, clean);
    page.page.run(
      () => _server(page).tweaks.stageKnob('entity-crowd-prevention', _most, 7),
    );
    expect(page.revision, first);
  });

  group('the server', () {
    final List<TestServer> two = <TestServer>[
      TestServer.named('Survival'),
      TestServer.named('Creative', index: 3),
    ];

    test('is the one on screen, else it has to be named', () {
      final ScreenTester page = _open(servers: two);
      expect(
        page.refusal('list', <String, Object?>{'kind': 'tweaks'}),
        'Name a server: Survival, Creative.',
      );
      page.edit(_crowd, _most, 7, server: 'creative');
      expect(page.console.fleet.sessions.last.edits.count, 1);

      final ScreenTester shown = _open(
        servers: two,
        address: '/server/${two.last.id}',
      );
      final Json answer = shown.call('list', <String, Object?>{
        'kind': 'tweaks',
      });
      expect((answer['server']! as Json)['name'], 'Creative');
      expect(
        shown.refusal('list', <String, Object?>{
          'kind': 'tweaks',
          'server': 'Nowhere',
        }),
        contains('Survival, Creative'),
      );
    });
  });
}
