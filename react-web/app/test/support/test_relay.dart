import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

import 'package:http/http.dart' as http;
import 'package:react_web/model/relay_frame.dart';
import 'package:react_web/service/relay_connection_interface.dart';
import 'package:react_web/service/server_proof.dart';

import 'test_server.dart';
import 'test_server_key.dart';

/// The way over the relay to [server], which signs with [key].
final class TestRelay implements IRelayConnection {
  TestRelay(this.server, this.key);

  final TestServer server;
  final TestServerKey key;

  @override
  Future<RelayResponse> request({
    required String method,
    required String path,
    required Map<String, String> headers,
    Object? body,
  }) async {
    final Uri target = Uri.parse('https://${server.host}$path');
    final RegExpMatch? piece = RegExp(r'^(.*)/chunk$').firstMatch(target.path);
    if (piece != null) {
      final http.Response file = await _ask(
        'GET',
        target.replace(path: piece[1]),
        headers,
      );
      if (file.statusCode == 200) {
        return _piece(file.bodyBytes, target.queryParameters);
      }
      return _reply(file);
    }
    final http.Response answer = await _ask(method, target, headers, body);
    final String? challenge = headers[challengeHeader];
    return _reply(
      answer,
      challenge == null ? const <String, String>{} : await key.proof(challenge),
    );
  }

  static RelayResponse _reply(
    http.Response answer, [
    Map<String, String> headers = const <String, String>{},
  ]) => RelayResponse(
    status: answer.statusCode,
    // As the server puts an answer without a body into a frame.
    body: answer.bodyBytes.isEmpty
        ? const <String, Object?>{
            'error': <String, Object?>{'message': 'non-json response'},
          }
        : jsonDecode(utf8.decode(answer.bodyBytes)) as Map<String, Object?>,
    headers: headers,
  );

  Future<http.Response> _ask(
    String method,
    Uri target,
    Map<String, String> headers, [
    Object? body,
  ]) {
    final http.Request request = http.Request(method, target)
      ..headers.addAll(headers);
    if (body is String) request.body = body;
    return server.answer(request);
  }

  /// A file comes in pieces, as a frame holds only so much.
  static RelayResponse _piece(Uint8List bytes, Map<String, String> asked) {
    final int from = int.parse(asked['offset']!);
    final int to = min(from + int.parse(asked['limit']!), bytes.length);
    return RelayResponse(
      status: 200,
      body: <String, Object?>{
        'data': <String, Object?>{
          'filename': 'snapshot.json.gz',
          'offset': from,
          'total': bytes.length,
          'bytes': base64.encode(Uint8List.sublistView(bytes, from, to)),
        },
      },
    );
  }

  @override
  Future<void> close() async {}
}
