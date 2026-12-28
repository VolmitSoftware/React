/// One WebSocket to the program.
abstract interface class LinkSocket {
  void send(String text);

  /// Safe to call at any time.
  void close();
}

/// What a socket tells the page. [closed] comes once, also when the connection was never open.
final class SocketEvents {
  const SocketEvents({
    required this.opened,
    required this.heard,
    required this.closed,
  });

  final void Function() opened;
  final void Function(String text) heard;
  final void Function(int code) closed;
}

/// Whether the browser lets this page connect to programs on this computer. [unknown] is a
/// browser that does not say.
enum Permission { granted, denied, asks, unknown }

/// The browser behind the page.
abstract interface class LinkHost {
  /// As the browser sends it with every connection, `null` for a page from disk.
  String get origin;

  /// False where the browser never lets this page connect, whatever the person allows.
  bool get reaches;

  bool get windows;

  /// A field of the page has the focus, and may hold a text that nobody has
  /// taken yet.
  bool get typing;

  /// The key as it was kept, and null when there is none or the storage is closed.
  String? readKey();
  void writeKey(String key);

  LinkSocket dial(Uri address, SocketEvents events);

  Future<Permission> permission();

  /// Tells when the permission changes and when the person comes back to the page.
  void watch({
    required void Function() permission,
    required void Function() returned,
  });
  void dispose();
}
