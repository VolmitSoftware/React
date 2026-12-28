import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

List<Json> _all(Json answer, String name) =>
    (answer[name]! as List<Object?>).cast<Json>();

ScreenTester _open([List<TestServer>? servers, String? address]) {
  final ScreenTester page = ScreenTester.open(
    servers:
        servers ??
        <TestServer>[
          TestServer.named('Skyblock', index: 1, health: ServerHealth.critical),
        ],
    address: address ?? '/',
  )..allow(Access.read);
  page.wait(const Duration(seconds: 6));
  return page;
}

void main() {
  group('health', () {
    test('names the problems with their reading, limit, cause and place', () {
      final Json answer = _open().call('health');
      expect(answer['state'], 'critical');
      expect((answer['score']! as Json)['value'], 72);
      final Json worst = _all(answer, 'problems').first;
      expect(worst['severity'], 'critical');
      expect(worst['metric'], isNotEmpty);
      expect(worst['reading'], isNotEmpty);
      expect(worst['limit'], isA<num>());
      expect(worst['cause'], isNotEmpty);
      expect((worst['place']! as Json)['world'], 'world');
      expect(_all(answer, 'earlier'), isNotEmpty);
    });

    test('tells everything about one problem', () {
      final ScreenTester page = _open();
      final Object? id = _all(page.call('health'), 'problems').first['id'];
      final Json problem =
          page.call('health', <String, Object?>{'problem': id})['problem']!
              as Json;
      expect(problem['id'], id);
      expect(problem['events'], isNotEmpty);
      expect(problem['done'], isNotEmpty);
      expect(
        page.refusal('health', <String, Object?>{'problem': 'none'}),
        contains('react_health'),
      );
    });

    test('lists the servers behind a proxy without their addresses', () {
      final ScreenTester page = _open(<TestServer>[
        TestServer.proxy(
          'Proxy',
          members: <TestServer>[TestServer.named('Lobby', index: 2)],
        ),
      ]);
      final Json answer = page.call('health', <String, Object?>{
        'server': 'Proxy',
      });
      expect(_all(answer, 'behind').first['name'], 'Lobby');
      expect('$answer', isNot(matches(r'\d+\.\d+\.\d+\.\d+')));
      expect('$answer', isNot(contains('address')));
    });

    test('says how things stand with a server that does not answer', () {
      final ScreenTester page = _open(<TestServer>[
        TestServer.named('Survival')..down = true,
      ]);
      page.wait(const Duration(seconds: 30));
      expect(page.call('health')['state'], 'noAnswer');
      expect(page.refusal('metrics'), contains('has sent no values yet'));
    });
  });

  group('metrics', () {
    test('has the values as the page writes them', () {
      final ScreenTester page = _open();
      final Json memory = _all(
        page.call('metrics', <String, Object?>{'group': 'memory'}),
        'metrics',
      ).firstWhere((Json each) => each['id'] == 'memory-used');
      expect(memory['unit'], 'GB');
      expect(memory['value'], inInclusiveRange(1, 64));
      final Json ticks = _all(
        page.call('metrics', <String, Object?>{
          'ids': <String>['ticks-per-second'],
        }),
        'metrics',
      ).single;
      expect(ticks['state'], 'critical');
    });

    test('has no more points than asked for, in the same unit', () {
      final ScreenTester page = _open();
      final Json answer = page.call('metrics', <String, Object?>{
        'ids': <String>['tick-time', 'memory-used'],
        'range': '24h',
        'points': 12,
      });
      for (final Json series in _all(answer, 'series')) {
        final List<List<Object?>> points = (series['points']! as List<Object?>)
            .cast<List<Object?>>();
        expect(points.length, inInclusiveRange(6, 12));
        for (final List<Object?> point in points) {
          expect(
            point[1],
            inInclusiveRange(point[2]! as num, point[3]! as num),
          );
          expect(point[3], lessThanOrEqualTo(series['highest']! as num));
        }
      }
      expect(_all(answer, 'series').last['unit'], 'GB');
    });

    test('fills the points of a range that the server stores finely', () {
      final Json series = _all(
        _open().call('metrics', <String, Object?>{
          'ids': <String>['tick-time'],
          'range': '1h',
          'points': 30,
        }),
        'series',
      ).single;
      expect(series['points'], hasLength(inInclusiveRange(15, 30)));
    });

    test('reads the last minutes from the page itself', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester page = _open(<TestServer>[server]);
      server.calls.clear();
      final Json series = _all(
        page.call('metrics', <String, Object?>{
          'ids': <String>['tick-time'],
          'range': 'live',
        }),
        'series',
      ).single;
      expect(series['points'], hasLength(greaterThan(2)));
      expect(
        server.calls.where((String call) => call.contains('history')),
        isEmpty,
      );
    });

    test('goes back to the first value with all', () {
      final Json series = _all(
        _open().call('metrics', <String, Object?>{
          'ids': <String>['tick-time'],
          'range': 'all',
        }),
        'series',
      ).single;
      final List<List<Object?>> points = (series['points']! as List<Object?>)
          .cast<List<Object?>>();
      expect(
        (points.last.first! as num) - (points.first.first! as num),
        greaterThan(const Duration(days: 7).inMilliseconds),
      );
    });

    test('says which ids there are', () {
      final ScreenTester page = _open();
      expect(
        page.refusal('metrics', <String, Object?>{
          'ids': <String>['none'],
        }),
        contains('react_catalog'),
      );
      expect(
        page.refusal('metrics', <String, Object?>{'range': '1h'}),
        contains('1 to 6 ids'),
      );
    });
  });

  group('the map', () {
    test('has the hottest cells in blocks and a picture', () {
      final Json answer = _open().call('map');
      expect(answer['world'], 'world');
      final List<Json> hottest = _all(answer, 'hottest');
      expect(hottest.first['score'], answer['highest']);
      expect((hottest.first['toX']! as int) - (hottest.first['x']! as int), 15);
      expect(answer['png'], isA<String>());
    });

    test('takes another place, and leaves the picture out', () {
      final Json answer = _open().call('map', <String, Object?>{
        'map': 'redstone-activity-heatmap',
        'world': 'world_nether',
        'x': 0,
        'z': 0,
        'radius': 4,
        'picture': false,
      });
      expect(answer['world'], 'world_nether');
      expect((answer['from']! as Json)['x'], lessThan(0));
      expect(answer.containsKey('png'), isFalse);
    });

    test('names the worlds when one is wrong', () {
      final ScreenTester page = _open();
      expect(
        page.refusal('map', <String, Object?>{'world': 'moon'}),
        contains('world_nether'),
      );
      expect(
        page.refusal('map', <String, Object?>{'x': 5}),
        'x and z go together.',
      );
    });

    test('is not there on a proxy', () {
      expect(
        _open(<TestServer>[TestServer.proxy('Proxy')]).refusal('map'),
        contains('is a proxy'),
      );
    });
  });
}
