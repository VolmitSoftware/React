library;

import 'dart:async';

import '../model/relay_frame.dart';

abstract interface class IRelayConnection {
  Future<RelayResponse> request({
    required String method,
    required String path,
    required Map<String, String> headers,
    Object? body,
  });
  Future<void> close();
}

/// A transport that learns when the server behind it comes and goes (relay
/// `status` frames). `true` means the server just became reachable.
abstract interface class IServerPresence {
  Stream<bool> get serverOnline;
}

/// A transport that waits between its tries to connect.
abstract interface class IReconnects {
  /// Ends the wait and connects again now, unless it is connected.
  void reconnectNow();
}

class RelayRpcMux {
  static const Duration defaultBrokerTimeout = Duration(seconds: 10);
  static const Duration _replyMargin = Duration(seconds: 2);
  final String _serverId;
  final void Function(RelayFrame) _sendFrame;
  final Map<String, Completer<RelayResponse>> _pending =
      <String, Completer<RelayResponse>>{};
  final Map<String, Timer> _timeouts = <String, Timer>{};
  int _nextId = 0;

  bool isPending(String? id) => id != null && _pending.containsKey(id);

  RelayRpcMux({required this._serverId, required this._sendFrame});

  Future<RelayResponse> request({
    required String method,
    required String path,
    required Map<String, String> headers,
    Object? body,
  }) {
    if (_pending.length >= 64) {
      return Future<RelayResponse>.value(
        RelayResponse(
          status: 429,
          body: <String, Object?>{
            'error': <String, Object?>{
              'message': 'Too many pending relay requests',
            },
          },
        ),
      );
    }
    final String requestId = (_nextId++).toString();
    final Completer<RelayResponse> completer = Completer<RelayResponse>();
    _pending[requestId] = completer;
    _startTimeout(requestId, defaultBrokerTimeout);
    _sendFrame(
      RelayFrame(
        type: RelayFrameType.route,
        serverId: _serverId,
        requestId: requestId,
        payload: buildRoutePayload(
          method: method,
          path: path,
          headers: headers,
          body: body,
        ),
      ),
    );
    return completer.future;
  }

  void markSent(String requestId, Duration brokerTimeout) =>
      _startTimeout(requestId, brokerTimeout);

  void _startTimeout(String requestId, Duration brokerTimeout) {
    if (!_pending.containsKey(requestId)) return;
    _timeouts.remove(requestId)?.cancel();
    _timeouts[requestId] = Timer(brokerTimeout + _replyMargin, () {
      _timeouts.remove(requestId);
      _pending
          .remove(requestId)
          ?.complete(
            const RelayResponse(
              status: 504,
              body: <String, Object?>{
                'error': <String, Object?>{
                  'code': 'relay_timeout',
                  'message': 'Relay request timed out.',
                },
              },
            ),
          );
    });
  }

  void onFrame(RelayFrame frame) {
    if (frame.type == RelayFrameType.data) {
      final String? requestId = frame.requestId;
      if (requestId == null) return;
      _timeouts.remove(requestId)?.cancel();
      final Completer<RelayResponse>? completer = _pending.remove(requestId);
      if (completer != null && !completer.isCompleted) {
        completer.complete(RelayResponse.fromDataPayload(frame.payload!));
      }
    } else if (frame.type == RelayFrameType.error) {
      final String? requestId = frame.requestId;
      if (requestId != null) {
        _timeouts.remove(requestId)?.cancel();
        final Completer<RelayResponse>? completer = _pending.remove(requestId);
        if (completer != null && !completer.isCompleted) {
          final String msg =
              (frame.payload?['message'] as String?) ?? 'relay error';
          completer.complete(
            RelayResponse(
              status: 502,
              body: <String, Object?>{
                'error': <String, Object?>{'message': msg},
              },
            ),
          );
        }
      } else {
        failAll(
          RelayResponse(
            status: 503,
            body: <String, Object?>{
              'error': <String, Object?>{'message': 'server offline'},
            },
          ),
        );
      }
    }
  }

  void failAll(RelayResponse response) {
    for (final Timer timer in _timeouts.values) {
      timer.cancel();
    }
    _timeouts.clear();
    final List<Completer<RelayResponse>> completers =
        List<Completer<RelayResponse>>.from(_pending.values);
    _pending.clear();
    for (final Completer<RelayResponse> c in completers) {
      if (!c.isCompleted) {
        c.complete(response);
      }
    }
  }
}
