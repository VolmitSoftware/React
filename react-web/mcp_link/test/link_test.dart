import 'dart:convert';

import 'package:fake_async/fake_async.dart';
import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

import 'demo.dart';
import 'fake_host.dart';

const Duration second = Duration(seconds: 1);

void main() {
  late FakeHost host;
  late McpLink link;
  late List<LinkState> states;

  void run(void Function(FakeAsync time) body, {ToolAnswer? answer}) =>
      fakeAsync((FakeAsync time) {
        host = FakeHost();
        link = McpLink(
          surface: demo,
          host: host,
          answer:
              answer ??
              (ToolCall call) async => <String, Object?>{'tool': call.tool},
        );
        states = <LinkState>[];
        link.listen(() {
          if (states.lastOrNull != link.state) states.add(link.state);
        });
        body(time);
        link.dispose();
        expect(time.nonPeriodicTimerCount, 0);
      });

  void connect(FakeAsync time, {Access access = Access.edit}) {
    link.choose(access);
    time.flushMicrotasks();
    host.sockets.last.shake(host.key!);
    time.flushMicrotasks();
    expect(link.state, LinkState.connected);
  }

  test('nothing connects before access is on', () {
    run((FakeAsync time) {
      time.elapse(const Duration(hours: 1));
      host.personReturned();
      time.elapse(second);
      expect(link.state, LinkState.off);
      expect(host.sockets, isEmpty);
      expect(host.key, isNull);
    });
  });

  test(
    'the page proves the key before the program does, and never sends it',
    () {
      run((FakeAsync time) {
        connect(time);
        final FakeSocket socket = host.sockets.single;
        expect(socket.address, Uri.parse('ws://127.0.0.1:28464/mcp'));
        expect(
          <Object?>[for (final Json message in socket.sent) message['type']],
          <String>['hello', 'proof', 'ready'],
        );
        expect(socket.sent[0], <String, Object?>{
          'type': 'hello',
          'link': 1,
          'role': 'page',
          'nonce': socket.sent[0]['nonce'],
        });
        expect(isSecret(socket.sent[0]['nonce']), isTrue);
        expect(
          socket.sent[1]['proof'],
          proofOf(
            key: host.key!,
            editor: 'demo',
            role: 'page',
            theirs: socket.nonce,
            own: socket.sent[0]['nonce']! as String,
          ),
        );
        expect(socket.sent[2], <String, Object?>{
          'type': 'ready',
          'surface': demo.mark,
        });
        expect(jsonEncode(socket.sent), isNot(contains(host.key!)));
      });
    },
  );

  test(
    'a program without the key hears the greeting and one proof, and no more',
    () {
      run((FakeAsync time) {
        link.choose(Access.edit);
        time.flushMicrotasks();
        final FakeSocket socket = host.sockets.single..shake(newSecret());
        expect(socket.closed, isTrue);
        expect(link.state, LinkState.stranger);
        expect(
          <Object?>[for (final Json message in socket.sent) message['type']],
          <String>['hello', 'proof'],
        );
        socket.say(<String, Object?>{
          'type': 'call',
          'id': 1,
          'tool': 'demo_project',
          'arguments': <String, Object?>{},
        });
        time.flushMicrotasks();
        expect(socket.sent, hasLength(2));
      });
    },
  );

  test('a proof for another role is no proof', () {
    run((FakeAsync time) {
      link.choose(Access.edit);
      time.flushMicrotasks();
      host.sockets.single.shake(host.key!, role: 'page');
      expect(host.sockets.single.closed, isTrue);
      expect(link.state, LinkState.stranger);
    });
  });

  test('a call before the welcome ends the connection', () {
    run((FakeAsync time) {
      link.choose(Access.edit);
      time.flushMicrotasks();
      final FakeSocket socket = host.sockets.single;
      socket.events.opened();
      socket.say(<String, Object?>{
        'type': 'call',
        'id': 1,
        'tool': 'demo_project',
        'arguments': <String, Object?>{},
      });
      expect(socket.closed, isTrue);
      expect(link.state, LinkState.stranger);
    });
  });

  test('a program that opens and says nothing is left after 10 seconds', () {
    run((FakeAsync time) {
      link.choose(Access.read);
      time.flushMicrotasks();
      host.sockets.single.events.opened();
      time.elapse(second * 9);
      expect(host.sockets.single.closed, isFalse);
      time.elapse(second);
      expect(host.sockets.single.closed, isTrue);
      expect(link.state, LinkState.stranger);
    });
  });

  test('a call is answered with its number', () {
    run((FakeAsync time) {
      connect(time);
      final FakeSocket socket = host.sockets.single;
      socket.say(<String, Object?>{
        'type': 'call',
        'id': 7,
        'tool': 'demo_project',
        'arguments': <String, Object?>{},
      });
      time.flushMicrotasks();
      expect(socket.sent.last, <String, Object?>{
        'type': 'answer',
        'id': 7,
        'data': <String, Object?>{'tool': 'project'},
      });
    });
  });

  test('nonsense from the program is passed over', () {
    run((FakeAsync time) {
      connect(time);
      final FakeSocket socket = host.sockets.single;
      final int before = socket.sent.length;
      socket.events.heard('{');
      socket.events.heard('[]');
      socket.say(<String, Object?>{'type': 'call', 'id': 'x'});
      socket.say(<String, Object?>{'type': 'other'});
      time.flushMicrotasks();
      expect(socket.sent, hasLength(before));
      expect(link.state, LinkState.connected);
    });
  });

  test('a change from read to edit keeps the connection', () {
    run((FakeAsync time) {
      connect(time, access: Access.read);
      link.choose(Access.edit);
      time.flushMicrotasks();
      expect(link.state, LinkState.connected);
      expect(host.sockets, hasLength(1));
      expect(link.access, Access.edit);
    });
  });

  test('off ends the connection and an open edit', () {
    final List<String> done = <String>[];
    run(
      (FakeAsync time) {
        connect(time);
        host.sockets.single.say(<String, Object?>{
          'type': 'call',
          'id': 1,
          'tool': 'demo_undo',
          'arguments': <String, Object?>{},
        });
        time.flushMicrotasks();
        link.choose(Access.off);
        expect(link.state, LinkState.off);
        expect(host.sockets.single.closed, isTrue);
        time.elapse(const Duration(minutes: 1));
        expect(done, isEmpty);
        expect(host.sockets, hasLength(1));
      },
      answer: (ToolCall call) async {
        await Future<void>.delayed(second);
        call.check();
        done.add(call.tool);
        return const <String, Object?>{};
      },
    );
  });

  test(
    'without a program it tries less and less often and rests after 10 minutes',
    () {
      run((FakeAsync time) {
        final List<int> at = <int>[];
        link.choose(Access.edit);
        for (int now = 0; now < 1200; now += 1) {
          time.flushMicrotasks();
          if (host.sockets.isNotEmpty && !host.sockets.last.closed) {
            at.add(now);
            host.sockets.last.end();
          }
          time.elapse(second);
        }
        expect(at.take(8), <int>[0, 3, 9, 21, 45, 93, 153, 213]);
        expect(at.last, lessThan(600));
        expect(at.length, lessThan(16));
        expect(link.state, LinkState.resting);

        host.personReturned();
        time.flushMicrotasks();
        expect(link.state, LinkState.waiting);
        expect(host.sockets, hasLength(at.length + 1));
      });
    },
  );

  test(
    'however often the person returns or presses, attempts are 3 seconds apart',
    () {
      run((FakeAsync time) {
        link.choose(Access.edit);
        time.flushMicrotasks();
        host.sockets.last.end();
        for (int press = 0; press < 20; press += 1) {
          host.personReturned();
          link.tryNow();
          time.flushMicrotasks();
        }
        expect(host.sockets, hasLength(1));
        time.elapse(second * 3);
        expect(host.sockets, hasLength(2));
      });
    },
  );

  test('a connection that ends is made again', () {
    run((FakeAsync time) {
      connect(time);
      time.elapse(const Duration(minutes: 30));
      host.sockets.single.end();
      expect(link.state, LinkState.waiting);
      time.elapse(second * 3);
      expect(host.sockets, hasLength(2));
      host.sockets.last.shake(host.key!);
      expect(link.state, LinkState.connected);
    });
  });

  test('another page takes the access and this one is off', () {
    run((FakeAsync time) {
      connect(time);
      host.sockets.single
        ..say(<String, Object?>{'type': 'taken'})
        ..end(4409);
      expect(link.state, LinkState.taken);
      expect(link.access, Access.off);
      host.personReturned();
      time.elapse(const Duration(hours: 1));
      expect(host.sockets, hasLength(1));
      link.choose(Access.read);
      time.flushMicrotasks();
      expect(link.state, LinkState.waiting);
      expect(host.sockets, hasLength(2));
    });
  });

  test('a program with other tools stays connected so that it can say so', () {
    run((FakeAsync time) {
      link.choose(Access.edit);
      time.flushMicrotasks();
      host.sockets.single.shake(host.key!, mark: 'other');
      expect(link.state, LinkState.outdated);
      expect(host.sockets.single.sent.last['type'], 'ready');
    });
  });

  test('a page the browser forbids to connect does not try, and tries when that changes', () {
    run((FakeAsync time) {
      host.allowed = Permission.denied;
      link.choose(Access.edit);
      time.elapse(const Duration(minutes: 5));
      expect(link.state, LinkState.refused);
      expect(host.sockets, isEmpty);
      host.allowed = Permission.granted;
      host.permissionChanged();
      time.elapse(second * 3);
      expect(link.state, LinkState.waiting);
      expect(host.sockets, hasLength(1));
    });
  });

  test('a refusal in answer to the question of the browser is shown', () {
    run((FakeAsync time) {
      host.allowed = Permission.asks;
      link.choose(Access.edit);
      time.elapse(second * 5);
      expect(link.state, LinkState.asks);
      host.allowed = Permission.denied;
      host.sockets.single.end();
      time.flushMicrotasks();
      expect(link.state, LinkState.refused);
      time.elapse(const Duration(minutes: 5));
      expect(host.sockets, hasLength(1));
    });
  });

  test(
    'a question that is closed without an answer is not asked again by itself',
    () {
      run((FakeAsync time) {
        host.allowed = Permission.asks;
        link.choose(Access.edit);
        time.elapse(second * 6);
        host.sockets.single.end();
        time.elapse(const Duration(minutes: 5));
        expect(link.state, LinkState.resting);
        expect(host.sockets, hasLength(1));
        link.tryNow();
        time.flushMicrotasks();
        expect(host.sockets, hasLength(2));
      });
    },
  );

  test('a slow connection that is allowed shows no question', () {
    run((FakeAsync time) {
      link.choose(Access.edit);
      time.elapse(second * 6);
      expect(link.state, LinkState.waiting);
      host.sockets.single.end();
      time.elapse(second * 3);
      expect(host.sockets, hasLength(2));
    });
  });

  test('a browser that cannot reach the program is told at once', () {
    run((FakeAsync time) {
      host.reaches = false;
      link.choose(Access.edit);
      time.elapse(const Duration(minutes: 5));
      expect(link.state, LinkState.unsupported);
      expect(link.access, Access.off);
      expect(host.sockets, isEmpty);
    });
  });

  test('a new key ends the connection of the old one', () {
    run((FakeAsync time) {
      connect(time);
      final String old = host.key!;
      link.renewKey();
      expect(host.key, isNot(old));
      expect(host.sockets.single.closed, isTrue);
      time.elapse(second * 3);
      host.sockets.last.shake(old);
      expect(link.state, LinkState.stranger);
    });
  });

  test('a key that is no key is replaced', () {
    run((FakeAsync time) {
      host.key = 'broken';
      connect(time);
      expect(isSecret(host.key), isTrue);
    });
  });

  test('the file has the key and the origin, the command its name', () {
    run((FakeAsync time) {
      final String file = link.fileFrom(
        "const KEY = '';\nconst ORIGIN = '';\n",
      );
      expect(file, contains(host.key!));
      expect(file, contains('"https://demo.example"'));
      expect(link.command, 'node ~/Downloads/demo-mcp.mjs');
      host.windows = true;
      expect(link.command, r'node "$HOME\Downloads\demo-mcp.mjs"');
    });
  });

  test('the end of the page ends everything', () {
    run((FakeAsync time) {
      connect(time);
      link.dispose();
      expect(host.sockets.single.closed, isTrue);
      expect(host.disposed, isTrue);
      time.elapse(const Duration(hours: 1));
      expect(host.sockets, hasLength(1));
    });
  });
}
