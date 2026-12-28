import 'dart:async' show TimeoutException;
import 'dart:convert';

import 'package:http/http.dart' as http;

import '../model/server_capabilities.dart';
import '../model/server_credential.dart';
import '../model/snapshot.dart';
import '../state/memory_fleet_storage.dart';
import 'client_interfaces.dart';
import 'monotonic_counter.dart';
import 'react_exceptions.dart';
import 'react_requests.dart';
import 'react_status.dart';

class ReactClient extends ReactRequests {
  final ServerCredential cred;
  final http.Client _http;
  final MonotonicCounter _counter;
  final Future<void> Function(Duration) _sleep;
  bool _closed = false;

  static const Duration _timeout = Duration(seconds: 2);

  ReactClient(
    this.cred, {
    http.Client? client,
    MonotonicCounter? counter,
    Future<void> Function(Duration)? sleep,
  }) : _http = client ?? http.Client(),
       _counter = counter ?? MonotonicCounter(InMemoryFleetStorage()),
       _sleep = sleep ?? ((Duration d) => Future<void>.delayed(d));

  @override
  Future<void> close() async {
    if (_closed) return;
    _closed = true;
    _http.close();
  }

  void _ensureOpen() {
    if (_closed) throw const ReactUnavailable('Client closed');
  }

  /// Sends one request and maps every non-2xx status to a typed error. A GET
  /// answered 429 is retried at most twice; a mutation answered with a
  /// counter conflict is re-based and retried once.
  @override
  Future<Map<String, Object?>> send(
    String method,
    String path, {
    Map<String, Object?>? body,
    bool mayBeEmpty = false,
  }) => _send(method, path, body: body, mayBeEmpty: mayBeEmpty);

  Future<Map<String, Object?>> _send(
    String method,
    String path, {
    Map<String, Object?>? body,
    bool authenticated = true,
    bool mayBeEmpty = false,
  }) async {
    final bool mutating = method != 'GET';
    int rateLimitRetries = 0;
    bool rebased = false;
    while (true) {
      final http.Response response = await _transport(
        method,
        path,
        body: body,
        authenticated: authenticated,
        mutating: mutating,
      );
      final Map<String, Object?>? decoded = _tryDecode(response.body);
      final Exception? error = reactErrorFor(
        response.statusCode,
        decoded,
        retryAfter: parseRetryAfter(response.headers['retry-after']),
      );
      if (error == null) {
        if (decoded == null && !mayBeEmpty) {
          throw const ReactServerFault(
            'Malformed response: expected an object',
          );
        }
        return decoded ?? const <String, Object?>{};
      }
      if (error is ReactCounterConflict && mutating && !rebased) {
        rebased = true;
        _counter.rebase(cred.id, error.lastCounter);
        continue;
      }
      if (error is ReactRateLimited &&
          !mutating &&
          rateLimitRetries < kMaxRateLimitRetries) {
        rateLimitRetries++;
        await _sleep(rateLimitDelay(error.retryAfter));
        _ensureOpen();
        continue;
      }
      throw error;
    }
  }

  Future<http.Response> _transport(
    String method,
    String path, {
    required Map<String, Object?>? body,
    required bool authenticated,
    required bool mutating,
  }) async {
    _ensureOpen();
    final Uri uri = cred.directEndpoint('api/v1$path');
    final Map<String, String> headers = <String, String>{
      if (authenticated) 'Authorization': 'Bearer ${cred.bearer}',
      if (authenticated) 'Content-Type': 'application/json',
      if (mutating) 'X-React-Counter': _counter.next(cred.id).toString(),
    };
    try {
      final Future<http.Response> pending = switch (method) {
        'GET' => _http.get(uri, headers: headers),
        'PUT' => _http.put(uri, headers: headers, body: jsonEncode(body)),
        'POST' => _http.post(uri, headers: headers, body: jsonEncode(body)),
        'DELETE' => _http.delete(uri, headers: headers),
        _ => throw ArgumentError.value(method, 'method'),
      };
      final http.Response response = await pending.timeout(_timeout);
      _ensureOpen();
      return response;
    } on ReactUnavailable {
      rethrow;
    } on http.ClientException catch (e) {
      throw ReactUnavailable(e.message);
    } on TimeoutException {
      throw const ReactNoAnswerInTime();
    } on Exception catch (e) {
      throw ReactUnavailable(e.toString());
    }
  }

  Map<String, Object?>? _tryDecode(String body) {
    try {
      final Object? decoded = jsonDecode(body);
      return decoded is Map<String, Object?> ? decoded : null;
    } on FormatException {
      return null;
    }
  }

  @override
  Future<ServerCapabilities> ping() async {
    final Map<String, Object?> data = dataIn(
      await _send('GET', '/ping', authenticated: false),
    );
    try {
      return ServerCapabilities.fromJson(data);
    } on FormatException catch (error) {
      throw ReactServerFault(error.message);
    }
  }

  /// The export route's gzip bytes, named by its Content-Disposition.
  @override
  Future<SnapshotExport> exportSnapshot(SnapshotMeta meta) async {
    final http.Response response = await _transport(
      'GET',
      snapshotPath(meta.id, '/export'),
      body: null,
      authenticated: true,
      mutating: false,
    );
    final Exception? error = reactErrorFor(
      response.statusCode,
      response.statusCode >= 300 ? _tryDecode(response.body) : null,
    );
    if (error != null) throw error;
    return SnapshotExport(
      filename:
          contentDispositionFileName(response.headers['content-disposition']) ??
          snapshotFileName(meta),
      bytes: response.bodyBytes,
      gzipped: true,
    );
  }
}
