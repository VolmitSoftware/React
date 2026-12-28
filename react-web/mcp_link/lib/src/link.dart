import 'dart:async';
import 'dart:convert';
import 'dart:math';

import 'access.dart';
import 'desk.dart';
import 'handshake.dart';
import 'host.dart';
import 'program_file.dart';
import 'surface.dart';

enum LinkState {
  off,

  /// Tries to connect. No program is there yet.
  waiting,

  /// Has stopped trying until the person comes back.
  resting,

  /// The browser has a question open for the person.
  asks,
  connected,

  /// The browser forbids the connection.
  refused,

  /// Something on the port does not have the key.
  stranger,

  /// The program has other tools than the page.
  outdated,

  /// Another page has the access. This one is off.
  taken,

  /// This browser cannot connect at all.
  unsupported,
}

/// The page's side of the connection to the program.
final class McpLink {
  McpLink({
    required this.surface,
    required ToolAnswer answer,
    required this.host,
    void Function(Object, StackTrace)? fault,
  }) {
    _desk = ToolDesk(
      surface: surface,
      answer: answer,
      access: () => _access,
      typing: () => host.typing,
      fault: fault,
    );
    host.watch(permission: _again, returned: _again);
  }

  static const Duration _gap = Duration(seconds: 3);
  static const Duration _patience = Duration(minutes: 10);
  static const Duration _shake = Duration(seconds: 10);

  /// Windows takes about 2 seconds to refuse a port, so only more than this is a person who reads.
  static const Duration _question = Duration(seconds: 4);

  final McpSurface surface;
  final LinkHost host;
  late final ToolDesk _desk;
  final List<void Function()> _listeners = <void Function()>[];

  Access _access = Access.off;
  LinkState _state = LinkState.off;

  /// Counts attempts, so that what an earlier one hears late does nothing.
  int _attempt = 0;
  LinkSocket? _socket;
  bool _trying = false;
  Duration _pause = _gap;
  Timer? _next;
  Timer? _tooSoon;
  Timer? _patienceEnd;
  bool _tired = false;
  bool _wanted = false;
  bool _disposed = false;

  Access get access => _access;
  LinkState get state => _state;

  String get _key {
    final String? kept = host.readKey();
    if (isSecret(kept)) return kept!;
    final String key = newSecret();
    host.writeKey(key);
    return key;
  }

  String fileFrom(String template) =>
      fillProgram(template, key: _key, origin: host.origin);

  /// `$HOME` is the home folder in PowerShell, which does not know `~` in arguments.
  String get command => host.windows
      ? 'node "\$HOME\\Downloads\\${surface.file}"'
      : 'node ~/Downloads/${surface.file}';

  /// Returns what ends the listening.
  void Function() listen(void Function() heard) {
    _listeners.add(heard);
    return () => _listeners.remove(heard);
  }

  void choose(Access access) {
    if (access != Access.off && !host.reaches) {
      return _turnOff(LinkState.unsupported);
    }
    if (access == Access.off) return _turnOff(LinkState.off);
    final bool before = _access != Access.off;
    _access = access;
    if (before) return _tell();
    _show(LinkState.waiting);
    _again();
  }

  void tryNow() => _again();

  /// Makes every program from before a stranger.
  void renewKey() {
    host.writeKey(newSecret());
    if (_access == Access.off) return;
    _drop();
    _show(LinkState.waiting);
    _again();
  }

  void dispose() {
    if (_disposed) return;
    _turnOff(LinkState.off);
    _disposed = true;
    _tooSoon?.cancel();
    _listeners.clear();
    host.dispose();
  }

  void _turnOff(LinkState state) {
    _access = Access.off;
    _drop();
    _next?.cancel();
    _patienceEnd?.cancel();
    _show(state);
  }

  void _show(LinkState state) {
    _state = state;
    _tell();
  }

  void _tell() {
    for (final void Function() heard in <void Function()>[..._listeners]) {
      heard();
    }
  }

  void _drop() {
    _attempt += 1;
    _trying = false;
    _wanted = false;
    final LinkSocket? socket = _socket;
    _socket = null;
    socket?.close();
    _desk.cancelAll();
  }

  /// A person is there: starts the series of attempts anew.
  void _again() {
    if (_access == Access.off || _disposed) return;
    _patienceEnd?.cancel();
    _tired = false;
    if (_state == LinkState.connected || _state == LinkState.outdated) return;
    _patienceEnd = Timer(_patience, () {
      _tired = true;
      if (!_trying) _rest();
    });
    _pause = _gap;
    if (_trying) return;
    if (_state == LinkState.resting) _show(LinkState.waiting);
    _next?.cancel();
    unawaited(_try());
  }

  void _later() {
    _next?.cancel();
    if (_tired) return _rest();
    _next = Timer(_pause, () => unawaited(_try()));
    _pause = Duration(seconds: min(_pause.inSeconds * 2, 60));
  }

  void _rest() {
    _next?.cancel();
    _patienceEnd?.cancel();
    if (_state != LinkState.stranger) _show(LinkState.resting);
  }

  Future<void> _try() async {
    if (_trying) return;
    if (_tooSoon?.isActive ?? false) {
      _wanted = true;
      return;
    }
    _trying = true;
    final int attempt = _attempt += 1;
    final Permission permission = await host.permission();
    if (attempt != _attempt) return;
    if (permission == Permission.denied) {
      _trying = false;
      _patienceEnd?.cancel();
      return _show(LinkState.refused);
    }
    if (_state == LinkState.refused) _show(LinkState.waiting);
    _tooSoon = Timer(_gap, () {
      if (!_wanted) return;
      _wanted = false;
      if (_access != Access.off) unawaited(_try());
    });
    _dial(attempt, permission);
  }

  void _dial(int attempt, Permission permission) {
    final String key = _key;
    final String own = newSecret();
    String? theirs;
    bool open = false;
    bool slow = false;
    Timer watch = Timer(_question, () {
      slow = permission != Permission.granted;
      if (slow) _show(LinkState.asks);
    });
    late final LinkSocket socket;

    void stranger() {
      watch.cancel();
      _drop();
      _show(LinkState.stranger);
      _later();
    }

    void heard(String text) {
      if (attempt != _attempt) return;
      final Json message = _read(text);
      if (_state == LinkState.connected || _state == LinkState.outdated) {
        return _work(socket, message);
      }
      final Object? nonce = message['nonce'];
      if (message['type'] == 'challenge' && theirs == null && isSecret(nonce)) {
        theirs = nonce! as String;
        return _send(socket, <String, Object?>{
          'type': 'proof',
          'proof': proofOf(
            key: key,
            editor: surface.id,
            role: 'page',
            theirs: theirs!,
            own: own,
          ),
        });
      }
      final String? hub = theirs;
      if (message['type'] != 'welcome' ||
          hub == null ||
          !sameText(
            message['proof'],
            proofOf(
              key: key,
              editor: surface.id,
              role: 'hub',
              theirs: own,
              own: hub,
            ),
          )) {
        return stranger();
      }
      watch.cancel();
      _trying = false;
      _patienceEnd?.cancel();
      _send(socket, <String, Object?>{
        'type': 'ready',
        'surface': surface.mark,
      });
      _show(
        message['surface'] == surface.mark
            ? LinkState.connected
            : LinkState.outdated,
      );
    }

    void closed(int code) {
      watch.cancel();
      if (attempt != _attempt) return;
      if (_state == LinkState.connected || _state == LinkState.outdated) {
        _drop();
        _show(LinkState.waiting);
        _again();
        return;
      }
      if (open) return stranger();
      _drop();
      unawaited(_failed(_attempt, slow));
    }

    socket = _socket = host.dial(
      Uri(scheme: 'ws', host: '127.0.0.1', port: surface.port, path: '/mcp'),
      SocketEvents(
        opened: () {
          if (attempt != _attempt) return;
          open = true;
          watch.cancel();
          watch = Timer(_shake, stranger);
          _send(_socket!, <String, Object?>{
            'type': 'hello',
            'link': linkVersion,
            'role': 'page',
            'nonce': own,
          });
        },
        heard: heard,
        closed: closed,
      ),
    );
  }

  /// No connection came about. [slow] is a question of the browser that was open.
  Future<void> _failed(int attempt, bool slow) async {
    final Permission permission = await host.permission();
    if (attempt != _attempt || _access == Access.off) return;
    if (permission == Permission.denied) {
      _patienceEnd?.cancel();
      return _show(LinkState.refused);
    }
    if (slow && permission != Permission.granted) return _rest();
    if (_state != LinkState.waiting) _show(LinkState.waiting);
    _later();
  }

  void _work(LinkSocket socket, Json message) {
    switch (message) {
      case <String, Object?>{
        'type': 'call',
        'id': final int id,
        'tool': final String tool,
        'arguments': final Json given,
      }:
        final int attempt = _attempt;
        unawaited(
          _desk.take(id, tool, given).then((Json answer) {
            if (attempt == _attempt) {
              _send(socket, <String, Object?>{
                'type': 'answer',
                'id': id,
                ...answer,
              });
            }
          }),
        );
      case <String, Object?>{'type': 'cancel', 'id': final int id}:
        _desk.cancel(id);
      case <String, Object?>{'type': 'taken'}:
        _turnOff(LinkState.taken);
    }
  }

  void _send(LinkSocket socket, Json message) =>
      socket.send(jsonEncode(message));

  static Json _read(String text) {
    try {
      final Object? message = jsonDecode(text);
      return message is Json ? message : const <String, Object?>{};
    } on FormatException {
      return const <String, Object?>{};
    }
  }
}
