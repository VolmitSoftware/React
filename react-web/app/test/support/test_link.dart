import 'dart:convert';

import 'package:mcp_link/mcp_link.dart';
import 'package:react_web/mcp/surface.dart';
import 'package:test/test.dart';

import 'screen_tester.dart';

/// The browser behind the page's side of MCP. Its sockets lead to the test.
final class TestLink implements LinkHost {
  String? key;
  Permission allowed = Permission.granted;
  final List<TestSocket> sockets = <TestSocket>[];

  @override
  String origin = 'https://react.test';
  @override
  bool reaches = true;
  @override
  bool windows = false;
  @override
  bool typing = false;

  @override
  String? readKey() => key;
  @override
  void writeKey(String value) => key = value;

  @override
  LinkSocket dial(Uri address, SocketEvents events) {
    final TestSocket socket = TestSocket(events);
    sockets.add(socket);
    return socket;
  }

  @override
  Future<Permission> permission() async => allowed;

  @override
  void watch({
    required void Function() permission,
    required void Function() returned,
  }) {}

  @override
  void dispose() {}
}

final class TestSocket implements LinkSocket {
  TestSocket(this._events);

  final SocketEvents _events;
  final List<Json> sent = <Json>[];
  bool closed = false;

  @override
  void send(String text) => sent.add(jsonDecode(text) as Json);

  @override
  void close() => end(1000);

  void end([int code = 1006]) {
    if (closed) return;
    closed = true;
    _events.closed(code);
  }

  void say(Json message) => _events.heard(jsonEncode(message));

  /// The program's half of the handshake.
  void shake(String key) {
    final String nonce = newSecret();
    _events.opened();
    say(<String, Object?>{'type': 'challenge', 'nonce': nonce});
    say(<String, Object?>{
      'type': 'welcome',
      'proof': proofOf(
        key: key,
        editor: reactSurface.id,
        role: 'hub',
        theirs: sent.first['nonce']! as String,
        own: nonce,
      ),
      'surface': reactSurface.mark,
      'version': reactSurface.version,
    });
  }
}

/// A program that calls the tools, over the handshake and the real desk.
extension Program on ScreenTester {
  void allow(Access access) {
    page.run(() => console.mcp.link.choose(access));
    wait();
    if (access == Access.off || console.mcp.link.state == LinkState.connected) {
      return;
    }
    page.run(() => host.link.sockets.last.shake(host.link.key!));
    wait();
    expect(console.mcp.link.state, LinkState.connected);
  }

  Json _ask(String tool, Json arguments) {
    final TestSocket socket = host.link.sockets.last;
    final int id = socket.sent.length;
    page.run(
      () => socket.say(<String, Object?>{
        'type': 'call',
        'id': id,
        'tool': 'react_$tool',
        'arguments': arguments,
      }),
    );
    for (int tries = 0; tries < 20; tries += 1) {
      for (final Json message in socket.sent) {
        if (message['type'] == 'answer' && message['id'] == id) return message;
      }
      wait();
    }
    throw StateError('react_$tool gave no answer.');
  }

  /// What the tool answers.
  Json call(String tool, [Json arguments = const <String, Object?>{}]) {
    final Json answer = _ask(tool, arguments);
    expect(answer['error'], isNull, reason: 'react_$tool $arguments');
    return answer['data']! as Json;
  }

  /// Why the tool does nothing.
  String refusal(String tool, [Json arguments = const <String, Object?>{}]) {
    final Json answer = _ask(tool, arguments);
    expect(answer['error'], isA<String>(), reason: 'react_$tool $answer');
    return answer['error']! as String;
  }

  String get revision => call('project')['revision']! as String;

  /// One change of `react_edit`.
  Json edit(
    String path,
    String key,
    Object? value, {
    String? server,
    bool dryRun = false,
  }) => call('edit', <String, Object?>{
    'revision': revision,
    'server': ?server,
    'changes': <Json>[
      <String, Object?>{'path': path, 'key': key, 'value': value},
    ],
    if (dryRun) 'dryRun': true,
  });
}
