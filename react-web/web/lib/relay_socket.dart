import 'dart:async';
import 'dart:js_interop';

import 'package:react_web/model/relay_frame.dart';
import 'package:react_web/service/relay_connection_interface.dart';
import 'package:react_web/service/relay_retry.dart';
import 'package:web/web.dart' as web;

/// The way to a server through a relay, for servers without an address that
/// the browser reaches. It connects again by itself.
final class BrowserRelay
    implements IRelayConnection, IServerPresence, IReconnects {
  late final RelayRpcMux _mux;
  final String _url;
  final String _serverId;
  final List<RelayFrame> _outbound = <RelayFrame>[];
  final StreamController<bool> _presence = StreamController<bool>.broadcast();
  web.WebSocket? _ws;
  Timer? _reconnectTimer;
  Duration? _brokerTimeout;
  bool _closed = false;
  final RelayRetry _retry = RelayRetry();

  BrowserRelay(String relayUrl, String serverId)
    : _url = _appUrl(relayUrl),
      _serverId = serverId {
    _mux = RelayRpcMux(serverId: serverId, sendFrame: _sendFrame);
    _connect();
  }

  static String _appUrl(String relayUrl) {
    final Uri base = Uri.parse(relayUrl);
    final String basePath = base.path.endsWith('/')
        ? base.path.substring(0, base.path.length - 1)
        : base.path;
    return base.replace(path: '$basePath/app').toString();
  }

  void _connect() {
    if (_closed) return;
    final web.WebSocket socket = web.WebSocket(_url);
    _ws = socket;

    socket.addEventListener(
      'open',
      ((web.Event _) {
        if (_closed || _ws != socket) return;
        _retry.reset();
        socket.send(
          RelayFrame(
            type: RelayFrameType.subscribe,
            serverId: _serverId,
          ).encode().toJS,
        );
      }).toJS,
    );

    socket.addEventListener(
      'message',
      ((web.MessageEvent e) {
        if (_closed || _ws != socket) return;
        final Object? raw = e.data.dartify();
        if (raw is! String) return;
        final RelayFrame? frame = RelayFrame.decode(raw);
        if (frame == null) return;
        final bool? online = frame.online;
        if (frame.type == RelayFrameType.status && online != null) {
          final Object? millis = frame.payload?['requestTimeoutMillis'];
          _brokerTimeout = millis is int && millis > 0 && millis <= 3600000
              ? Duration(milliseconds: millis)
              : RelayRpcMux.defaultBrokerTimeout;
          for (final RelayFrame queued in _outbound) {
            if (_mux.isPending(queued.requestId)) _send(socket, queued);
          }
          _outbound.clear();
          if (!_presence.isClosed) _presence.add(online);
          return;
        }
        if (frame.type == RelayFrameType.error &&
            frame.requestId == null &&
            !_presence.isClosed) {
          _presence.add(false);
        }
        _mux.onFrame(frame);
      }).toJS,
    );

    socket.addEventListener(
      'error',
      ((web.Event _) {
        if (_closed || _ws != socket) return;
        _mux.failAll(
          RelayResponse(
            status: 503,
            body: <String, Object?>{
              'error': <String, Object?>{'message': 'WebSocket error on /app'},
            },
          ),
        );
        socket.close();
      }).toJS,
    );

    socket.addEventListener(
      'close',
      ((web.CloseEvent _) {
        if (_closed || _ws != socket) return;
        _ws = null;
        _brokerTimeout = null;
        _outbound.clear();
        _mux.failAll(
          RelayResponse(
            status: 503,
            body: <String, Object?>{
              'error': <String, Object?>{'message': 'relay connection closed'},
            },
          ),
        );
        _scheduleReconnect();
      }).toJS,
    );
  }

  @override
  Stream<bool> get serverOnline => _presence.stream;

  void _sendFrame(RelayFrame frame) {
    final web.WebSocket? socket = _ws;
    if (socket != null &&
        socket.readyState == web.WebSocket.OPEN &&
        _brokerTimeout != null) {
      _send(socket, frame);
      return;
    }
    _outbound.removeWhere(
      (RelayFrame queued) => !_mux.isPending(queued.requestId),
    );
    if (!_closed && _outbound.length < 64) {
      _outbound.add(frame);
    }
  }

  void _send(web.WebSocket socket, RelayFrame frame) {
    socket.send(frame.encode().toJS);
    _mux.markSent(frame.requestId!, _brokerTimeout!);
  }

  @override
  void reconnectNow() {
    if (_reconnectTimer == null) return;
    _reconnectTimer?.cancel();
    _reconnectTimer = null;
    _retry.reset();
    _connect();
  }

  void _scheduleReconnect() {
    if (_closed || _reconnectTimer != null) return;
    _reconnectTimer = Timer(_retry.next(), () {
      _reconnectTimer = null;
      _connect();
    });
  }

  @override
  Future<RelayResponse> request({
    required String method,
    required String path,
    required Map<String, String> headers,
    Object? body,
  }) {
    if (_closed) {
      return Future<RelayResponse>.value(
        RelayResponse(
          status: 503,
          body: <String, Object?>{
            'error': <String, Object?>{'message': 'relay connection closed'},
          },
        ),
      );
    }
    return _mux.request(
      method: method,
      path: path,
      headers: headers,
      body: body,
    );
  }

  @override
  Future<void> close() async {
    if (_closed) return;
    _closed = true;
    _reconnectTimer?.cancel();
    _reconnectTimer = null;
    _outbound.clear();
    _mux.failAll(
      RelayResponse(
        status: 503,
        body: <String, Object?>{
          'error': <String, Object?>{'message': 'relay connection closed'},
        },
      ),
    );
    final web.WebSocket? socket = _ws;
    _ws = null;
    socket?.close();
    await _presence.close();
  }
}
