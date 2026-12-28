import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

List<Json> _all(Json answer, String name) =>
    (answer[name]! as List<Object?>).cast<Json>();

ScreenTester _open([TestServer? server]) =>
    ScreenTester.open(
        servers: <TestServer>[
          server ??
              TestServer.named(
                'Skyblock',
                index: 1,
                health: ServerHealth.critical,
              ),
        ],
      )
      ..allow(Access.read)
      ..wait(const Duration(seconds: 3));

void main() {
  group('plugins', () {
    test('come with their cost, costliest first', () {
      final ScreenTester page = _open();
      final Json answer = page.call('plugins', <String, Object?>{'limit': 5});
      final List<num> costs = <num>[
        for (final Json each in _all(answer, 'items'))
          each['msPerSecond']! as num,
      ];
      expect(
        costs,
        orderedEquals(costs.toList()..sort((num a, num b) => b.compareTo(a))),
      );
      expect(_all(answer, 'items').first['work'], isNotEmpty);
      final Object? id = _all(answer, 'items').first['id'];
      expect(page.call('plugins', <String, Object?>{'id': id})['total'], 1);
    });

    test('have their live cost on a server without the split', () {
      final TestServer server = TestServer.named('Survival');
      server.faults['owners/cost'] = (404, 'not_found');
      final Json first = _all(_open(server).call('plugins'), 'items').first;
      expect(first['msPerSecond'], greaterThan(0));
      expect(first.containsKey('work'), isFalse);
    });
  });

  group('the profile', () {
    test('shows each view of the running one', () {
      final ScreenTester page = _open();
      expect(
        _all(page.call('profile'), 'plugins').first['percent'],
        isA<num>(),
      );
      final Json methods = page.call('profile', <String, Object?>{
        'view': 'methods',
        'plugin': 'MythicMobs',
        'limit': 3,
      });
      expect(_all(methods, 'methods'), hasLength(3));
      expect(_all(methods, 'methods').first['plugin'], 'MythicMobs');
      final Json root = _all(
        page.call('profile', <String, Object?>{'view': 'tree', 'depth': 2}),
        'threads',
      ).first;
      expect(root['method'], 'Server thread');
      expect(_all(root, 'calls').first.containsKey('calls'), isFalse);
      expect(
        _all(
          page.call('profile', <String, Object?>{'view': 'threads'}),
          'threads',
        ),
        isNotEmpty,
      );
    });

    test('reads a saved one', () {
      final ScreenTester page = _open();
      final List<Json> saved = _all(
        page.call('profile', <String, Object?>{'view': 'saved'}),
        'snapshots',
      );
      final Object? id = saved.firstWhere(
        (Json each) => each['kind'] == 'profile',
      )['id'];
      final Json tree = page.call('profile', <String, Object?>{
        'view': 'tree',
        'snapshot': id,
        'plugin': 'Iris',
        'leastPercent': 0,
      });
      expect('${tree['threads']}', contains('Iris'));
      expect('${tree['threads']}', isNot(contains('MythicMobs')));
      expect(
        page.refusal('profile', <String, Object?>{
          'snapshot': saved.firstWhere(
            (Json each) => each['kind'] == 'heatmap',
          )['id'],
        }),
        contains('holds no profile'),
      );
    });

    test('never starts the profiler and says who does', () {
      final TestServer server = TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) {
          answers['profiler'] = <String, Object?>{
            'running': false,
            'samples': 0,
          };
        },
      );
      final Json answer = _open(server).call('profile');
      expect(answer['note'], contains('The person starts it'));
      expect(server.writes, isEmpty);
    });
  });

  group('the log', () {
    TestServer loud() => TestServer.named(
      'Survival',
      change: (Map<String, Object?> answers) {
        answers['logs'] = <Object?>[
          '[10:00:00 INFO]: Pair at https://react.test/pair#RCT3.eyJhIjoiYiJ9',
          '[10:00:01 INFO]: tok_0123456789abcdef.SSSSSSSS was paired',
          '[10:00:02 ERROR]: Could not pass event',
          'java.lang.NullPointerException',
          '[10:00:03 INFO]: Done',
        ];
      },
    );

    test('blacks pairing codes out', () {
      final Json answer = _open(loud()).call('log');
      expect('$answer', isNot(contains('RCT3')));
      expect('$answer', isNot(contains('tok_')));
      expect('$answer', isNot(contains('SSSS')));
      expect(_all(answer, 'lines').first['text'], contains('[hidden]'));
    });

    test('keeps a stack trace with its line', () {
      final Json answer = _open(loud())
          .call('log', <String, Object?>{'level': 'error'});
      // The recording puts the time of now over the start of every line.
      expect(_all(answer, 'lines').map((Json each) => each['text']), <Matcher>[
        endsWith('ERROR]: Could not pass event'),
        endsWith('java.lang.NullPointerException'),
      ]);
    });

    test('goes on after the last line of before', () {
      final ScreenTester page = _open(loud());
      final Object? last = page.call('log')['last'];
      expect(last, isA<int>());
      final Json next = page.call('log', <String, Object?>{'after': last});
      expect(next['lines'], isEmpty);
    });

    test('needs the right to read it', () {
      expect(
        _open(TestServer.named('Survival', role: 'viewer')).refusal('log'),
        contains('Needs the console right'),
      );
    });
  });
}
