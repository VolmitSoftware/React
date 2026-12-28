/// The browser behind `McpLink`.
library;

import 'dart:async';
import 'dart:js_interop';

import 'package:web/web.dart' as web;

import 'mcp_link.dart';

final class BrowserLink implements LinkHost {
  /// Keeps the key as `[editor].mcp.key`.
  BrowserLink(String editor) : _name = '$editor.mcp.key';

  final String _name;
  String? _key;
  Future<web.PermissionStatus?>? _asked;
  final web.AbortController _end = web.AbortController();

  @override
  String get origin => web.window.location.origin;

  /// Every browser on WebKit, also those with another name on a phone, treats the program as
  /// mixed content on a page that came over https.
  @override
  bool get reaches =>
      web.window.location.protocol != 'https:' ||
      !web.window.navigator.vendor.startsWith('Apple');

  @override
  bool get windows => web.window.navigator.platform.startsWith('Win');

  /// A field loses the focus with its window and takes its text then, so a
  /// person in another window holds nothing back.
  @override
  bool get typing =>
      web.document.hasFocus() &&
      (web.document.activeElement?.matches(':read-write') ?? false);

  @override
  String? readKey() {
    try {
      return web.window.localStorage.getItem(_name) ?? _key;
    } on Object {
      return _key;
    }
  }

  @override
  void writeKey(String key) {
    _key = key;
    try {
      web.window.localStorage.setItem(_name, key);
    } on Object {
      // A closed storage keeps the key until the page closes.
    }
  }

  @override
  LinkSocket dial(Uri address, SocketEvents events) {
    try {
      final web.WebSocket socket = web.WebSocket('$address');
      return _BrowserSocket(socket, events);
    } on Object {
      return _NoSocket(events);
    }
  }

  @override
  Future<Permission> permission() async =>
      switch ((await (_asked ??= _ask()))?.state) {
        'granted' => Permission.granted,
        'denied' => Permission.denied,
        'prompt' => Permission.asks,
        _ => Permission.unknown,
      };

  /// The older name of this permission, `local-network-access`, ends the page in some versions of
  /// Chrome, so nothing asks for it.
  Future<web.PermissionStatus?> _ask() async {
    try {
      final JSObject wanted =
          <String, String>{'name': 'loopback-network'}.jsify()! as JSObject;
      return await web.window.navigator.permissions.query(wanted).toDart;
    } on Object {
      return null;
    }
  }

  @override
  void watch({
    required void Function() permission,
    required void Function() returned,
  }) {
    final web.AddEventListenerOptions until = web.AddEventListenerOptions(
      signal: _end.signal,
    );
    web.window.addEventListener(
      'focus',
      ((web.Event _) => returned()).toJS,
      until,
    );
    web.document.addEventListener(
      'visibilitychange',
      ((web.Event _) {
        if (web.document.visibilityState == 'visible') returned();
      }).toJS,
      until,
    );
    unawaited(
      (_asked ??= _ask()).then(
        (web.PermissionStatus? status) => status?.addEventListener(
          'change',
          ((web.Event _) => permission()).toJS,
          until,
        ),
      ),
    );
  }

  @override
  void dispose() => _end.abort();
}

final class _BrowserSocket implements LinkSocket {
  _BrowserSocket(this._socket, SocketEvents events) {
    _socket.onopen = ((web.Event _) => events.opened()).toJS;
    _socket.onmessage = ((web.MessageEvent event) {
      final JSAny? data = event.data;
      if (data.isA<JSString>()) events.heard((data! as JSString).toDart);
    }).toJS;
    _socket.onclose = ((web.CloseEvent event) => events.closed(
      event.code,
    )).toJS;
  }

  final web.WebSocket _socket;

  @override
  void send(String text) {
    if (_socket.readyState == web.WebSocket.OPEN) _socket.send(text.toJS);
  }

  @override
  void close() => _socket.close();
}

final class _NoSocket implements LinkSocket {
  _NoSocket(SocketEvents events) {
    scheduleMicrotask(() => events.closed(1006));
  }

  @override
  void send(String text) {}

  @override
  void close() {}
}
