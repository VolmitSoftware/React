import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

void main() {
  final Json doc = <String, Object?>{
    'a/b': <String, Object?>{'m~n': 1},
    'list': <Object?>[
      1,
      <String, Object?>{'x': 2},
    ],
    'text': 'hello',
  };

  Matcher refuses(String sentence) => throwsA(
    isA<Refusal>().having(
      (Refusal refusal) => refusal.message,
      'message',
      sentence,
    ),
  );

  test('a pointer reads what it names', () {
    expect(readAt(doc, ''), same(doc));
    expect(readAt(doc, '/a~1b/m~0n'), 1);
    expect(readAt(doc, '/list/1/x'), 2);
    expect(pointerOf(<Object>['a/b', 'm~n', 0]), '/a~1b/m~0n/0');
  });

  test('a wrong pointer says what is wrong', () {
    expect(
      () => readAt(doc, 'list'),
      refuses('Use a JSON Pointer beginning with /.'),
    );
    expect(
      () => readAt(doc, '/a~2'),
      refuses('Use a JSON Pointer beginning with /.'),
    );
    expect(() => readAt(doc, '/list/2'), refuses('Invalid list index 2.'));
    expect(() => readAt(doc, '/list/01'), refuses('Invalid list index 01.'));
    expect(() => readAt(doc, '/list/-'), refuses('Invalid list index -.'));
    expect(() => readAt(doc, '/nothing'), refuses('Missing field nothing.'));
    expect(() => readAt(doc, '/text/0'), refuses('Missing field 0.'));
  });

  test('a change gives a new document and leaves the old one', () {
    final Json next = changeAt(doc, 'replace', '/list/1/x', value: 3)! as Json;
    expect(readAt(next, '/list/1/x'), 3);
    expect(readAt(doc, '/list/1/x'), 2);
    expect(next['a/b'], same(doc['a/b']));
  });

  test('add, replace and remove in objects and lists', () {
    expect(readAt(changeAt(doc, 'add', '/new', value: null), '/new'), isNull);
    expect(
      readAt(changeAt(doc, 'add', '/list/-', value: 9), '/list'),
      <Object?>[
        1,
        <String, Object?>{'x': 2},
        9,
      ],
    );
    expect(readAt(changeAt(doc, 'add', '/list/0', value: 0), '/list/1'), 1);
    expect(readAt(changeAt(doc, 'remove', '/list/0'), '/list'), <Object?>[
      <String, Object?>{'x': 2},
    ]);
    expect(
      (changeAt(doc, 'remove', '/text')! as Json).containsKey('text'),
      isFalse,
    );
    expect(readAt(changeAt(doc, 'add', '/text', value: 'x'), '/text'), 'x');
  });

  test('a change that cannot be made is refused', () {
    expect(
      () => changeAt(doc, 'replace', '', value: 1),
      refuses('Use write for the whole document.'),
    );
    expect(
      () => changeAt(doc, 'replace', '/nothing', value: 1),
      refuses('Missing key nothing.'),
    );
    expect(
      () => changeAt(doc, 'remove', '/nothing'),
      refuses('Missing key nothing.'),
    );
    expect(
      () => changeAt(doc, 'replace', '/list/-', value: 1),
      refuses('Invalid list index -.'),
    );
    expect(
      () => changeAt(doc, 'add', '/list/3', value: 1),
      refuses('Invalid list index 3.'),
    );
    expect(
      () => changeAt(doc, 'add', '/text/0', value: 1),
      refuses('Choose a key in an object or list.'),
    );
    expect(
      () => changeAt(doc, 'move', '/text'),
      refuses('Unknown edit operation.'),
    );
  });
}
