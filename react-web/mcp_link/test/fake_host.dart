import 'dart:convert';

import 'package:mcp_link/mcp_link.dart';

import 'demo.dart';

/// A browser whose sockets lead to [FakeSocket]s that the test drives.
final class FakeHost implements LinkHost {
  String? key;
  Permission allowed = Permission.granted;
  late void Function() permissionChanged;
  late void Function() personReturned;
  final List<FakeSocket> sockets = <FakeSocket>[];
  bool disposed = false;

  @override
  String origin = 'https://demo.example';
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
    final FakeSocket socket = FakeSocket(address, events);
    sockets.add(socket);
    return socket;
  }

  @override
  Future<Permission> permission() async => allowed;

  @override
  void watch({
    required void Function() permission,
    required void Function() returned,
  }) {
    permissionChanged = permission;
    personReturned = returned;
  }

  @override
  void dispose() => disposed = true;
}

final class FakeSocket implements LinkSocket {
  FakeSocket(this.address, this.events);

  final Uri address;
  final SocketEvents events;
  final List<Json> sent = <Json>[];
  bool closed = false;

  @override
  void send(String text) => sent.add(jsonDecode(text) as Json);

  @override
  void close() => end(1000);

  void end([int code = 1006]) {
    if (closed) return;
    closed = true;
    events.closed(code);
  }

  void say(Json message) => events.heard(jsonEncode(message));

  final String nonce = newSecret();

  /// The program's half of the handshake.
  void shake(String key, {String? mark, String role = 'hub'}) {
    events.opened();
    say(<String, Object?>{'type': 'challenge', 'nonce': nonce});
    if (closed) return;
    say(<String, Object?>{
      'type': 'welcome',
      'proof': proofOf(
        key: key,
        editor: 'demo',
        role: role,
        theirs: sent.first['nonce']! as String,
        own: nonce,
      ),
      'surface': mark ?? demo.mark,
      'version': '1.0.0',
    });
  }
}
