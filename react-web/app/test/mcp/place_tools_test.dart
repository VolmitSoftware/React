import 'package:mcp_link/mcp_link.dart';
import 'package:react_web/mcp/surface.dart';
import 'package:react_web/routes/place.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

List<Json> _all(Json answer, String name) =>
    (answer[name]! as List<Object?>).cast<Json>();

ScreenTester _open({
  List<TestServer>? servers,
  Access access = Access.edit,
  String address = '/',
}) =>
    ScreenTester.open(
        servers: servers ?? <TestServer>[TestServer.named('Survival')],
        address: address,
      )
      ..allow(access)
      ..wait(const Duration(seconds: 3));

void main() {
  test('project names the servers, the view and the grant', () {
    final ScreenTester page = _open(
      servers: <TestServer>[
        TestServer.named('Survival'),
        TestServer.proxy(
          'Proxy',
          members: <TestServer>[TestServer.named('Lobby', index: 2)],
        ),
      ],
      access: Access.read,
      address: '/server/s1/metrics?metric=tick-time',
    );
    final Json answer = page.call('project');
    expect(answer['access'], 'read');
    final List<Json> servers = _all(answer, 'servers');
    expect(servers.map((Json each) => each['name']), <String>[
      'Survival',
      'Proxy',
      'Lobby',
    ]);
    expect(servers.first['state'], 'healthy');
    expect(servers.first['role'], 'admin');
    expect(servers[1]['proxy'], isTrue);
    expect(servers.last['behind'], 'Proxy');
    final Json view = answer['view']! as Json;
    expect(view['name'], 'metrics');
    expect(view['metric'], 'tick-time');
    expect((view['server']! as Json)['name'], 'Survival');
  });

  test('nothing is paired', () {
    final ScreenTester page = _open(servers: const <TestServer>[]);
    expect(page.call('project')['servers'], isEmpty);
    expect(page.refusal('health'), contains('No server is paired'));
  });

  group('open', () {
    test('shows each view that views names', () {
      final ScreenTester page = _open();
      for (final Json each in _all(page.call('views'), 'views')) {
        final Json answer = page.call('open', <String, Object?>{
          'view': each['name'],
        });
        expect((answer['view']! as Json)['name'], each['name']);
        expect(
          (answer['view']! as Json).containsKey('showsNothing'),
          isFalse,
          reason: '${each['name']}',
        );
      }
      expect(
        _all(page.call('views'), 'views').map((Json each) => each['name']),
        viewNames,
      );
    });

    test('picks something in the view', () {
      final ScreenTester page = _open();
      page.call('open', <String, Object?>{
        'view': 'tuning',
        'path': 'tweaks/hopper-limit',
      });
      expect(
        page.console.route.place,
        const TuningPlace('s1', kind: 'tweaks', query: 'Hopper Limit'),
      );
      page.call('open', <String, Object?>{
        'view': 'map',
        'world': 'world_nether',
        'x': 100,
        'z': -200,
      });
      expect(page.address, contains('world_nether'));
      page.call('open', <String, Object?>{
        'view': 'packs',
        'path': 'packs/new',
      });
      expect(page.address, contains('pack=new'));
      page.call('open', <String, Object?>{'view': 'plugins', 'plugin': 'Iris'});
      expect(page.address, endsWith('/plugins/Iris'));
    });

    test('says what is wrong with its arguments', () {
      final ScreenTester page = _open();
      expect(
        page.refusal('open', <String, Object?>{
          'view': 'alerts',
          'metric': 'tick-time',
        }),
        contains('alerts does not take metric'),
      );
      expect(
        page.refusal('open', <String, Object?>{
          'view': 'metrics',
          'metric': 'none',
        }),
        contains('react_catalog'),
      );
      expect(
        page.refusal('open', <String, Object?>{
          'view': 'tuning',
          'path': 'packs/new',
        }),
        contains('is in packs'),
      );
      expect(
        page.refusal('open', <String, Object?>{
          'view': 'now',
          'problem': 'none',
        }),
        contains('react_health'),
      );
      expect(
        page.refusal('open', <String, Object?>{
          'view': 'plugins',
          'plugin': 'none',
        }),
        contains('react_plugins'),
      );
    });

    test('needs Edit draft, and leaves an open dialog alone', () {
      expect(
        _open(access: Access.read)
            .refusal('open', <String, Object?>{'view': 'alerts'}),
        'Read-only session. Edit draft is disabled.',
      );
      final ScreenTester page = _open();
      page.page.run(
        () => page.console.messages.layer.open(
          (void Function() _) => const SizedBox(),
        ),
      );
      expect(
        page.refusal('open', <String, Object?>{'view': 'alerts'}),
        'Finish the current editor action first.',
      );
    });
  });

  test('the catalog has names that the other tools take', () {
    final ScreenTester page = _open();
    Json first(String kind) => _all(
      page.call('catalog', <String, Object?>{'kind': kind}),
      'items',
    ).first;
    page
      ..call('metrics', <String, Object?>{
        'ids': <Object?>[first('metrics')['id']],
      })
      ..call('map', <String, Object?>{
        'map': first('maps')['id'],
        'world': first('worlds')['name'],
      });
    expect(first('actions')['name'], isNotEmpty);
  });

  test('search finds settings, metrics and plugins by every word', () {
    final ScreenTester page = _open();
    Set<Object?> kinds(String query) => <Object?>{
      for (final Json each in _all(
        page.call('search', <String, Object?>{'query': query}),
        'items',
      ))
        each['kind'],
    };
    expect(kinds('hopper'), containsAll(<String>['features', 'setting']));
    expect(kinds('tick time'), contains('metric'));
    expect(kinds('iris'), contains('plugin'));
    expect(kinds('no-such-thing'), isEmpty);
    expect(
      _all(
        page.call('search', <String, Object?>{'query': 'tick BUDGET'}),
        'items',
      ).map((Json each) => each['key']),
      contains('tick-budget-ms'),
    );
  });

  test('search says what it could not look at', () {
    final ScreenTester page = _open(
      servers: <TestServer>[TestServer.named('Survival', role: 'operator')],
    );
    final Json answer = page.call('search', <String, Object?>{
      'query': 'hopper',
    });
    expect(
      (answer['notSearched']! as Json)['packs'],
      contains('Needs the Admin role'),
    );
  });
}
