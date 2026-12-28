library;

import 'dart:convert';
import 'dart:typed_data';

import '../model/relay_frame.dart';
import '../model/server_capabilities.dart';
import '../model/server_credential.dart';
import '../model/snapshot.dart';
import '../state/memory_fleet_storage.dart';
import 'client_interfaces.dart';
import 'monotonic_counter.dart';
import 'react_exceptions.dart';
import 'react_requests.dart';
import 'react_status.dart';
import 'relay_connection_interface.dart';
import 'server_proof.dart';

class RelayReactClient extends ReactRequests
    implements IServerPresence, IReconnects {
  static const int _snapshotChunkSize = 256 * 1024;
  static const int _minimumSnapshotChunkSize = 128;
  static const int _maximumSnapshotBytes = 128 * 1024 * 1024;

  final IRelayConnection _connection;
  final ServerCredential _cred;
  final MonotonicCounter _counter;
  final Future<void> Function(Duration) _sleep;

  /// Unpacks a gzip archive piece by piece, so that one that grows without
  /// end can be stopped.
  final Stream<List<int>> Function(Uint8List bytes) _inflate;
  bool _closed = false;

  RelayReactClient(
    IRelayConnection connection,
    ServerCredential cred, {
    required this._inflate,
    MonotonicCounter? counter,
    Future<void> Function(Duration)? sleep,
  }) : _connection = connection,
       _cred = cred,
       _counter = counter ?? MonotonicCounter(InMemoryFleetStorage()),
       _sleep = sleep ?? ((Duration d) => Future<void>.delayed(d));

  @override
  Stream<bool> get serverOnline {
    final IRelayConnection connection = _connection;
    return connection is IServerPresence
        ? (connection as IServerPresence).serverOnline
        : const Stream<bool>.empty();
  }

  @override
  void reconnectNow() {
    final IRelayConnection connection = _connection;
    if (connection is IReconnects) (connection as IReconnects).reconnectNow();
  }

  @override
  Future<void> close() async {
    if (_closed) return;
    _closed = true;
    await _connection.close();
  }

  Map<String, String> _headers({required bool mutating}) => <String, String>{
    'Authorization': 'Bearer ${_cred.bearer}',
    'Content-Type': 'application/json',
    if (mutating) 'X-React-Counter': _counter.next(_cred.id).toString(),
  };

  /// The server proved itself through this relay since the last relay
  /// failure; only then does the bearer go through it.
  bool _proven = false;
  Future<ServerCapabilities>? _proving;

  /// `GET /ping` with a fresh challenge. The answer proves the server when
  /// it carries the pinned key's signature over the challenge.
  Future<ServerCapabilities> _greet() async {
    final String challenge = newChallenge();
    final RelayResponse response = await _connection.request(
      method: 'GET',
      path: '/api/v1/ping',
      headers: <String, String>{challengeHeader: challenge},
    );
    if (_closed) throw const ReactUnavailable('Client closed');
    final Exception? error = reactErrorFor(response.status, response.body);
    if (error != null) throw error;
    final String? key = _cred.serverKey;
    final String? fingerprint = _cred.relayServerFingerprint;
    _proven =
        key != null &&
        fingerprint != null &&
        await verifyServerProof(
          response.headers,
          challenge: challenge,
          serverKey: key,
          fingerprint: fingerprint,
        );
    return ServerCapabilities.fromJson(dataIn(response.body));
  }

  /// One greeting at a time; callers in the meantime share it.
  Future<ServerCapabilities> _greetOnce() =>
      _proving ??= _greet().whenComplete(() => _proving = null);

  Future<void> _prove() async {
    if (_proven) return;
    await _greetOnce();
    if (!_proven) {
      throw const ReactWrongServer('The relay did not prove the server');
    }
  }

  @override
  Future<Map<String, Object?>> send(
    String method,
    String path, {
    Map<String, Object?>? body,
    bool mayBeEmpty = false,
  }) async {
    final bool mutating = method != 'GET';
    int rateLimitRetries = 0;
    bool rebased = false;
    while (true) {
      if (_closed) throw const ReactUnavailable('Client closed');
      await _prove();
      final RelayResponse response = await _connection.request(
        method: method,
        path: '${_cred.relayPath}/api/v1$path',
        headers: _headers(mutating: mutating),
        body: body == null ? null : jsonEncode(body),
      );
      if (_closed) throw const ReactUnavailable('Client closed');
      if (reactErrorCode(response.body) == 'relay_response_too_large') {
        throw const ReactRelayResponseTooLarge();
      }
      // The relay lost the server (or its socket): prove it again first.
      if (response.status >= 502) _proven = false;
      if (mutating && response.status == 504) {
        throw const ReactMutationOutcomeUnknown();
      }
      final Exception? error = reactErrorFor(response.status, response.body);
      if (error == null) return response.body;
      if (error is ReactCounterConflict && mutating && !rebased) {
        rebased = true;
        _counter.rebase(_cred.id, error.lastCounter);
        continue;
      }
      if (error is ReactRateLimited &&
          !mutating &&
          rateLimitRetries < kMaxRateLimitRetries) {
        rateLimitRetries++;
        await _sleep(rateLimitDelay(error.retryAfter));
        continue;
      }
      throw error;
    }
  }

  /// Open, so it carries no bearer; its answer also proves the server.
  @override
  Future<ServerCapabilities> ping() {
    if (_closed) throw const ReactUnavailable('Client closed');
    return _greetOnce();
  }

  @override
  Future<SnapshotDetail> snapshot(String id) async {
    final SnapshotExport? archive = await _downloadSnapshot(id);
    if (archive == null) {
      return super.snapshot(id);
    }
    int length = 0;
    final Stream<List<int>> document = _inflate(archive.bytes as Uint8List)
        .map((List<int> chunk) {
          length += chunk.length;
          if (length > _maximumSnapshotBytes) {
            throw const ReactRelayResponseTooLarge();
          }
          return chunk;
        });
    final Object? decoded = jsonDecode(
      await utf8.decoder.bind(document).join(),
    );
    if (decoded is! Map<String, Object?>) {
      throw const FormatException('Invalid snapshot document');
    }
    return SnapshotDetail.fromJson(decoded);
  }

  @override
  Future<SnapshotExport> exportSnapshot(SnapshotMeta meta) async {
    final SnapshotExport? archive = await _downloadSnapshot(meta.id);
    if (archive != null) return archive;

    // Older servers expose the JSON document but have no chunk endpoint.
    final Map<String, Object?> answer = await send(
      'GET',
      snapshotPath(meta.id),
    );
    return SnapshotExport(
      filename: snapshotFileName(meta),
      bytes: utf8.encode(jsonEncode(answer['data'] ?? answer)),
      gzipped: false,
    );
  }

  Future<SnapshotExport?> _downloadSnapshot(String id) async {
    final BytesBuilder archive = BytesBuilder(copy: false);
    int limit = _snapshotChunkSize;
    int? total;
    String? filename;
    bool retried = false;
    do {
      final int offset = archive.length;
      final Map<String, Object?> part;
      try {
        part = await getData(
          snapshotPath(id, '/export/chunk?offset=$offset&limit=$limit'),
        );
      } on ReactNotFound {
        if (offset != 0) rethrow;
        return null;
      } on ReactRelayResponseTooLarge {
        if (limit <= _minimumSnapshotChunkSize) rethrow;
        limit ~/= 2;
        continue;
      } on ReactUnavailable catch (error) {
        if (retried ||
            (error.status != null &&
                error.status != 503 &&
                error.status != 504)) {
          rethrow;
        }
        retried = true;
        await _sleep(const Duration(milliseconds: 250));
        continue;
      }

      final Object? size = part['total'];
      final Object? name = part['filename'];
      final Object? encoded = part['bytes'];
      if (size is! int ||
          size <= offset ||
          (total != null && size != total) ||
          part['offset'] != offset ||
          name is! String ||
          name.isEmpty ||
          (filename != null && filename != name) ||
          encoded is! String) {
        throw const FormatException('Invalid snapshot export chunk');
      }
      if (size > _maximumSnapshotBytes) {
        throw const ReactRelayResponseTooLarge();
      }
      final Uint8List bytes = base64.decode(encoded);
      final int remaining = size - offset;
      if (bytes.length != (remaining < limit ? remaining : limit)) {
        throw const FormatException('Incomplete snapshot export chunk');
      }
      total = size;
      filename = name;
      archive.add(bytes);
      retried = false;
    } while (total == null || archive.length < total);

    return SnapshotExport(
      filename: filename!,
      bytes: archive.takeBytes(),
      gzipped: true,
    );
  }
}
