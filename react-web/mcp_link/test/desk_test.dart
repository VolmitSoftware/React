import 'dart:async';

import 'package:fake_async/fake_async.dart';
import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

import 'demo.dart';

void main() {
  Access access = Access.edit;
  bool typing = false;
  setUp(() {
    access = Access.edit;
    typing = false;
  });

  ToolDesk deskFor(FutureOr<Json> Function(ToolCall call) answer) => ToolDesk(
    surface: demo,
    answer: (ToolCall call) async => answer(call),
    access: () => access,
    typing: () => typing,
  );

  const Json name = <String, Object?>{'revision': 'r', 'name': 'x'};

  test('a call reaches the editor without the prefix', () async {
    final ToolDesk desk = deskFor(
      (ToolCall call) => <String, Object?>{
        'tool': call.tool,
        'name': call.text('name'),
        'dry': call.flag('dryRun'),
      },
    );
    expect(await desk.take(1, 'demo_edit', name), <String, Object?>{
      'data': <String, Object?>{'tool': 'edit', 'name': 'x', 'dry': false},
    });
  });

  test('the grant is checked for every call', () async {
    int calls = 0;
    final ToolDesk desk = deskFor(
      (ToolCall call) => <String, Object?>{'calls': calls += 1},
    );
    access = Access.read;
    expect(
      await desk.take(1, 'demo_project', const <String, Object?>{}),
      contains('data'),
    );
    expect(await desk.take(2, 'demo_edit', name), <String, Object?>{
      'error': 'Read-only session. Edit draft is disabled.',
    });
    expect(
      await desk.take(3, 'demo_edit', <String, Object?>{
        ...name,
        'dryRun': true,
      }),
      contains('data'),
    );
    expect(
      await desk.take(4, 'demo_undo', const <String, Object?>{}),
      contains('error'),
    );
    access = Access.off;
    expect(
      await desk.take(5, 'demo_project', const <String, Object?>{}),
      contains('error'),
    );
    expect(calls, 2);
  });

  test('while a person types nothing changes under them', () async {
    int calls = 0;
    final ToolDesk desk = deskFor(
      (ToolCall call) => <String, Object?>{'calls': calls += 1},
    );
    typing = true;
    const Json busy = <String, Object?>{
      'error': 'Finish the current editor action first.',
    };
    expect(await desk.take(1, 'demo_edit', name), busy);
    expect(await desk.take(2, 'demo_open', const <String, Object?>{}), busy);
    expect(
      await desk.take(3, 'demo_edit', <String, Object?>{
        ...name,
        'dryRun': true,
      }),
      contains('data'),
    );
    expect(
      await desk.take(4, 'demo_project', const <String, Object?>{}),
      contains('data'),
    );
    expect(calls, 2);
  });

  test('unknown tools and wrong arguments never reach the editor', () async {
    final ToolDesk desk = deskFor((ToolCall call) => fail('It did.'));
    expect(
      await desk.take(1, 'demo_other', const <String, Object?>{}),
      <String, Object?>{'error': 'Unknown tool.'},
    );
    expect(
      await desk.take(2, 'demo_edit', const <String, Object?>{}),
      <String, Object?>{'error': 'Give revision.'},
    );
  });

  test('a refusal is told, a fault only that it happened', () async {
    final List<Object> faults = <Object>[];
    final ToolDesk desk = ToolDesk(
      surface: demo,
      access: () => access,
      typing: () => typing,
      fault: (Object error, StackTrace trace) => faults.add(error),
      answer: (ToolCall call) async => call.tool == 'project'
          ? throw const Refusal('Open a server first.')
          : throw StateError('secret'),
    );
    expect(
      await desk.take(1, 'demo_project', const <String, Object?>{}),
      <String, Object?>{'error': 'Open a server first.'},
    );
    final Json answer = await desk.take(
      2,
      'demo_undo',
      const <String, Object?>{},
    );
    expect(answer['error'], isNot(contains('secret')));
    expect(faults, hasLength(1));
  });

  test('edits wait for each other, reads do not', () async {
    final List<String> order = <String>[];
    final Completer<void> first = Completer<void>();
    final ToolDesk desk = deskFor((ToolCall call) async {
      order.add('${call.tool} ${call.text('name')}');
      if (call.text('name') == 'a') await first.future;
      return <String, Object?>{};
    });
    final Future<Json> a = desk.take(1, 'demo_edit', <String, Object?>{
      'revision': 'r',
      'name': 'a',
    });
    final Future<Json> b = desk.take(2, 'demo_edit', <String, Object?>{
      'revision': 'r',
      'name': 'b',
    });
    await desk.take(3, 'demo_project', const <String, Object?>{});
    expect(order, unorderedEquals(<String>['edit a', 'project null']));
    first.complete();
    await Future.wait(<Future<Json>>[a, b]);
    expect(order.last, 'edit b');
  });

  test('an edit that was cancelled or lost its grant while it waited does not happen', () async {
    final List<String?> done = <String?>[];
    final Completer<void> first = Completer<void>();
    final ToolDesk desk = deskFor((ToolCall call) async {
      if (call.text('name') == 'a') await first.future;
      call.check();
      done.add(call.text('name'));
      return <String, Object?>{};
    });
    Json named(String text) => <String, Object?>{'revision': 'r', 'name': text};
    final Future<Json> a = desk.take(1, 'demo_edit', named('a'));
    final Future<Json> b = desk.take(2, 'demo_edit', named('b'));
    final Future<Json> c = desk.take(3, 'demo_edit', named('c'));
    desk.cancel(2);
    expect((await b)['error'], startsWith('Request cancelled or timed out.'));
    access = Access.read;
    first.complete();
    expect((await a)['error'], 'Read-only session. Edit draft is disabled.');
    expect((await c)['error'], 'Read-only session. Edit draft is disabled.');
    expect(done, isEmpty);
  });

  test('a call ends after 3 minutes and later edits go on', () {
    fakeAsync((FakeAsync time) {
      final Completer<Json> never = Completer<Json>();
      final ToolDesk desk = deskFor(
        (ToolCall call) => call.tool == 'undo'
            ? never.future
            : <String, Object?>{'done': true},
      );
      Json? late;
      Json? next;
      unawaited(
        desk
            .take(1, 'demo_undo', const <String, Object?>{})
            .then((Json answer) => late = answer),
      );
      unawaited(
        desk.take(2, 'demo_edit', name).then((Json answer) => next = answer),
      );
      time.elapse(const Duration(minutes: 3) - const Duration(seconds: 1));
      expect(<Object?>[late, next], <Object?>[null, null]);
      time.elapse(const Duration(seconds: 1));
      expect(late!['error'], startsWith('Request cancelled or timed out.'));
      expect(next, contains('data'));
    });
  });

  test('an answer over the limit is refused', () async {
    final ToolDesk desk = ToolDesk(
      surface: demo,
      access: () => access,
      typing: () => typing,
      limit: 100,
      answer: (ToolCall call) async => <String, Object?>{
        'text': call.text('name'),
      },
    );
    Json named(String text) => <String, Object?>{'revision': 'r', 'name': text};
    expect(await desk.take(1, 'demo_edit', named('x' * 40)), contains('data'));
    expect(
      (await desk.take(2, 'demo_edit', named('\u00e4' * 60)))['error'],
      contains('Ask for less'),
    );
  });

  test('the end of the connection cancels what is open', () async {
    late ToolCall open;
    final Completer<void> go = Completer<void>();
    final ToolDesk desk = deskFor((ToolCall call) async {
      open = call;
      await go.future;
      call.check();
      return <String, Object?>{};
    });
    final Future<Json> answer = desk.take(
      1,
      'demo_project',
      const <String, Object?>{},
    );
    await pumpEventQueue();
    desk.cancelAll();
    go.complete();
    expect(await answer, contains('error'));
    expect(open.check, throwsA(isA<Refusal>()));
  });
}
