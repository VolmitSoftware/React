import 'dart:async';
import 'dart:convert';
import 'dart:js_interop';

import 'package:react_web/model/log_line.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/service/direct_web_socket_handshake.dart';
import 'package:react_web/service/react_log_socket_interface.dart';
import 'package:react_web/service/react_socket_interface.dart';
import 'package:react_web/service/web_socket_close.dart';
import 'package:web/web.dart' as web;

/// The live values of a server.
final class BrowserMetricsSocket extends _ServerSocket<ServerSnapshot>
    implements IMetricsSocket {
  BrowserMetricsSocket(ServerCredential credential)
    : super(credential, 'ws/metrics', ServerSnapshot.fromJson);

  @override
  Stream<ServerSnapshot> get frames => _values.stream;
}

/// The log lines of a server, several to a frame.
final class BrowserLogSocket extends _ServerSocket<LogBatch>
    implements ILogSocket {
  BrowserLogSocket(ServerCredential credential)
    : super(
        credential,
        'ws/logs',
        LogBatch.fromFrame,
        query: const <String, String>{'batch': '1'},
      );

  @override
  Stream<LogBatch> get batches => _values.stream;
}

/// A socket straight to a server. The token travels in the first frame,
/// since a browser cannot add headers to a socket.
base class _ServerSocket<T extends Object> {
  _ServerSocket(
    ServerCredential credential,
    String path,
    T? Function(Map<String, Object?> frame) read, {
    Map<String, String> query = const <String, String>{},
  }) {
    final DirectWebSocketHandshake handshake = DirectWebSocketHandshake(
      credential,
      path,
      query: query,
    );
    _socket = web.WebSocket(handshake.endpoint.toString());
    _socket.onOpen.listen((web.Event _) {
      if (!_closed) _socket.send(handshake.authFrame.toJS);
    });
    _socket.onMessage.listen((web.MessageEvent event) {
      final Object? text = event.data.dartify();
      if (_values.isClosed || text is! String) return;
      final T? value;
      try {
        value = read(jsonDecode(text) as Map<String, Object?>);
      } on Object {
        // A frame of a newer plugin: the next one may be readable.
        return;
      }
      if (value != null) _values.add(value);
    });
    _socket.onError.listen((web.Event _) {
      _end(Exception('WebSocket error on /$path'));
    });
    _socket.onClose.listen((web.CloseEvent event) {
      _end(socketCloseError(event.code));
    });
  }

  final StreamController<T> _values = StreamController<T>.broadcast();
  late final web.WebSocket _socket;
  bool _closed = false;

  void _end(Exception? error) {
    if (_values.isClosed) return;
    if (error != null) _values.addError(error);
    unawaited(_values.close());
  }

  Future<void> close() async {
    if (_closed) return;
    _closed = true;
    _socket.close();
    await _values.close();
  }
}
