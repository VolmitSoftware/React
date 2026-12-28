library;

import 'dart:convert';

abstract final class RelayFrameType {
  static const String register = 'register';
  static const String subscribe = 'subscribe';
  static const String route = 'route';
  static const String data = 'data';
  static const String error = 'error';
  static const String challenge = 'challenge';
  static const String status = 'status';
}

class RelayFrame {
  final String type;
  final String? serverId;
  final String? requestId;
  final Map<String, Object?>? payload;

  /// Whether the server is connected to the relay, from a `status` frame. Null
  /// on other frames.
  final bool? online;

  const RelayFrame({
    required this.type,
    this.serverId,
    this.requestId,
    this.payload,
    this.online,
  });

  factory RelayFrame.fromJson(Map<String, Object?> json) {
    final Map<String, Object?>? payload =
        json['payload'] as Map<String, Object?>?;
    final Object? online = json['online'] ?? payload?['online'];
    return RelayFrame(
      type: json['type'] as String,
      serverId: json['serverId'] as String?,
      requestId: json['requestId'] as String?,
      payload: payload,
      online: online is bool ? online : null,
    );
  }

  Map<String, Object?> toJson() {
    final Map<String, Object?> out = <String, Object?>{'type': type};
    if (serverId != null) out['serverId'] = serverId;
    if (requestId != null) out['requestId'] = requestId;
    if (payload != null) out['payload'] = payload;
    if (online != null) out['online'] = online;
    return out;
  }

  static RelayFrame? decode(String raw) {
    try {
      final Object? parsed = jsonDecode(raw);
      if (parsed is! Map<String, Object?>) return null;
      return RelayFrame.fromJson(parsed);
    } catch (_) {
      return null;
    }
  }

  String encode() => jsonEncode(toJson());
}

Map<String, Object?> buildRoutePayload({
  required String method,
  required String path,
  required Map<String, String> headers,
  Object? body,
}) {
  final Map<String, Object?> out = <String, Object?>{
    'method': method,
    'path': path,
    'headers': headers,
  };
  if (body != null) out['body'] = body;
  return out;
}

class RelayResponse {
  final int status;
  final Map<String, Object?> body;

  /// Headers the server added to its answer (the relay proof).
  final Map<String, String> headers;

  const RelayResponse({
    required this.status,
    required this.body,
    this.headers = const <String, String>{},
  });

  factory RelayResponse.fromDataPayload(Map<String, Object?> payload) {
    final Object? headers = payload['headers'];
    return RelayResponse(
      status: payload['status'] as int,
      body: payload['body'] as Map<String, Object?>,
      headers: <String, String>{
        if (headers is Map<String, Object?>)
          for (final MapEntry<String, Object?> entry in headers.entries)
            if (entry.value is String) entry.key: entry.value as String,
      },
    );
  }
}
