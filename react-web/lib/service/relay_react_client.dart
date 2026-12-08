library;

import 'dart:convert';
import 'dart:typed_data';

import '../model/action_descriptor.dart';
import '../model/config_tree.dart';
import '../model/control_item.dart';
import '../model/environment_info.dart';
import '../model/owner_info.dart';
import '../model/heatmap.dart';
import '../model/identity_info.dart';
import '../model/log_line.dart';
import '../model/incident_status.dart';
import '../model/metric_history.dart';
import '../model/network_info.dart';
import '../model/player_navigation.dart';
import '../model/plugin_api_pack.dart';
import '../model/owner_cost.dart';
import '../model/profiler.dart';
import '../model/range_history.dart';
import '../model/relay_frame.dart';
import '../model/role_info.dart';
import '../model/server_capabilities.dart';
import '../model/server_credential.dart';
import '../model/server_snapshot.dart';
import '../model/server_summary.dart';
import '../model/snapshot.dart';
import '../model/world_settings.dart';
import '../state/memory_fleet_storage.dart';
import 'monotonic_counter.dart';
import 'react_client.dart';
import 'react_exceptions.dart';
import 'react_status.dart';
import 'relay_connection.dart';
import 'server_proof.dart';
import 'snapshot_gzip_io.dart'
    if (dart.library.js_interop) 'snapshot_gzip_web.dart';

class RelayReactClient
    implements
        IReactClient,
        IPingClient,
        IHeatmapClient,
        IPlayerClient,
        IControlClient,
        IOperateClient,
        IActionTicketClient,
        ILogLineClient,
        IConsoleClient,
        IRoleClient,
        ISummaryClient,
        IHistoryClient,
        INetworkClient,
        IOwnerClient,
        IPluginApiPackClient,
        IProfilerClient,
        ISnapshotClient,
        IServerPresence {
  static const int _snapshotChunkSize = 256 * 1024;
  static const int _minimumSnapshotChunkSize = 128;
  static const int _maximumSnapshotBytes = 128 * 1024 * 1024;

  final IRelayConnection _connection;
  final ServerCredential _cred;
  final MonotonicCounter _counter;
  final Future<void> Function(Duration) _sleep;
  bool _closed = false;

  RelayReactClient(
    IRelayConnection connection,
    ServerCredential cred, {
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
    return ServerCapabilities.fromJson(_decodeData(response.body));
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

  Future<RelayResponse> _request(
    String method,
    String path, {
    Map<String, Object?>? body,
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
      if (error == null) return response;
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

  Future<RelayResponse> _get(String path) => _request('GET', path);

  Future<Map<String, dynamic>> _putData(
    String path,
    Map<String, Object?> body,
  ) async {
    final RelayResponse response = await _request('PUT', path, body: body);
    return _decodeData(response.body);
  }

  Future<Map<String, dynamic>> _postData(
    String path,
    Map<String, Object?> body,
  ) async {
    final RelayResponse response = await _request('POST', path, body: body);
    return _decodeData(response.body);
  }

  Future<Map<String, dynamic>> _deleteData(String path) async {
    final RelayResponse response = await _request('DELETE', path);
    return _decodeData(response.body);
  }

  Map<String, dynamic> _decodeData(Map<String, dynamic> body) {
    final Object? data = body['data'];
    if (data is! Map<String, dynamic>) {
      throw const ReactUnavailable('Malformed response: missing data object');
    }
    return data;
  }

  List<dynamic> _decodeList(Map<String, dynamic> body) {
    final Object? data = body['data'];
    if (data is! List<dynamic>) {
      throw const ReactUnavailable('Malformed response: missing data list');
    }
    return data;
  }

  Future<List<ControlItem>> _getItems(String path) async {
    final RelayResponse response = await _get(path);
    return _decodeList(response.body)
        .map(
          (dynamic entry) =>
              ControlItem.fromJson(entry as Map<String, dynamic>),
        )
        .toList();
  }

  /// Open, so it carries no bearer; its answer also proves the server.
  @override
  Future<ServerCapabilities> ping() {
    if (_closed) throw const ReactUnavailable('Client closed');
    return _greetOnce();
  }

  @override
  Future<IdentityInfo> identity() async {
    final RelayResponse response = await _get('/identity');
    return IdentityInfo.fromJson(_decodeData(response.body));
  }

  @override
  Future<ServerSummary> summary() async {
    final RelayResponse response = await _get('/summary');
    return ServerSummary.fromJson(_decodeData(response.body));
  }

  @override
  Future<RoleInfo> whoami() async {
    final RelayResponse response = await _get('/whoami');
    return RoleInfo.fromJson(_decodeData(response.body));
  }

  @override
  Future<NetworkInfo> network() async {
    final RelayResponse response = await _get('/network');
    try {
      return NetworkInfo.fromJson(_decodeData(response.body));
    } on FormatException catch (error) {
      throw ReactUnavailable(error.message);
    }
  }

  @override
  Future<ServerSnapshot> metrics() async {
    final RelayResponse response = await _get('/metrics?compact=1');
    return ServerSnapshot.fromJson(response.body);
  }

  @override
  Future<List<MetricHistoryDescriptor>> historyCatalog() async {
    final RelayResponse response = await _get('/metrics/catalog');
    return _decodeList(response.body)
        .map(
          (dynamic value) =>
              MetricHistoryDescriptor.fromJson(value as Map<String, dynamic>),
        )
        .toList();
  }

  @override
  Future<MetricHistoryPage> historyPage({
    List<String>? ids,
    DateTime? from,
    DateTime? to,
    int maxPoints = 1200,
    int pageSize = 256,
    String? cursor,
  }) async {
    final String path;
    if (cursor != null) {
      path = '/metrics/history?cursor=${Uri.encodeQueryComponent(cursor)}';
    } else {
      if (ids == null || ids.isEmpty || from == null || to == null) {
        throw ArgumentError('ids, from, and to are required without a cursor');
      }
      final Map<String, String> query = <String, String>{
        'ids': ids.join(','),
        'from': from.millisecondsSinceEpoch.toString(),
        'to': to.millisecondsSinceEpoch.toString(),
        'maxPoints': maxPoints.toString(),
        'pageSize': pageSize.toString(),
      };
      path =
          '/metrics/history?${query.entries.map((MapEntry<String, String> entry) => '${Uri.encodeQueryComponent(entry.key)}=${Uri.encodeQueryComponent(entry.value)}').join('&')}';
    }
    final RelayResponse response = await _get(path);
    return MetricHistoryPage.fromJson(_decodeData(response.body));
  }

  @override
  Future<RangeHistory> metricRange(
    ChartRange range, {
    List<String>? ids,
  }) async {
    final String query = <String>[
      'range=${Uri.encodeQueryComponent(range.id)}',
      if (ids != null) 'ids=${Uri.encodeQueryComponent(ids.join(','))}',
    ].join('&');
    final RelayResponse response = await _get('/metrics/range?$query');
    return RangeHistory.fromJson(_decodeData(response.body));
  }

  @override
  Future<List<HeatmapSummary>> heatmaps() async {
    final RelayResponse response = await _get('/heatmaps');
    return _decodeList(response.body)
        .map(
          (dynamic entry) =>
              HeatmapSummary.fromJson(entry as Map<String, dynamic>),
        )
        .toList();
  }

  @override
  Future<HeatmapGrid> heatmap(
    String id, {
    String? world,
    int? centerChunkX,
    int? centerChunkZ,
    int? radius,
  }) async {
    final Map<String, String> query = <String, String>{
      'world': ?world,
      if (centerChunkX != null) 'centerChunkX': centerChunkX.toString(),
      if (centerChunkZ != null) 'centerChunkZ': centerChunkZ.toString(),
      if (radius != null) 'radius': radius.toString(),
    };
    final String suffix = query.isEmpty
        ? ''
        : '?${query.entries.map((MapEntry<String, String> entry) => '${Uri.encodeQueryComponent(entry.key)}=${Uri.encodeQueryComponent(entry.value)}').join('&')}';
    final RelayResponse response = await _get('/heatmaps/$id$suffix');
    return HeatmapGrid.fromJson(_decodeData(response.body));
  }

  @override
  Future<List<OwnerInfo>> owners() async {
    final RelayResponse response = await _get('/owners');
    return _decodeList(response.body)
        .map(
          (dynamic entry) => OwnerInfo.fromJson(entry as Map<String, dynamic>),
        )
        .toList(growable: false);
  }

  @override
  Future<OwnerCostBreakdown> ownerCostBreakdown() async =>
      OwnerCostBreakdown.fromJson(await _getData('/owners/cost'));

  @override
  Future<List<OnlinePlayerInfo>> players() async {
    final RelayResponse response = await _get('/players');
    return _decodeList(response.body)
        .map(
          (dynamic entry) =>
              OnlinePlayerInfo.fromJson(entry as Map<String, dynamic>),
        )
        .toList(growable: false);
  }

  @override
  Future<PlayerTeleportResult> teleportPlayer(
    String playerId, {
    required String worldKey,
    required int blockX,
    required int blockZ,
  }) async {
    final Map<String, dynamic> data = await _postData(
      '/players/${Uri.encodeComponent(playerId)}/teleport',
      <String, Object?>{
        'worldKey': worldKey,
        'blockX': blockX,
        'blockZ': blockZ,
        'confirm': true,
      },
    );
    return PlayerTeleportResult.fromJson(data);
  }

  @override
  Future<List<ControlItem>> features() => _getItems('/features');

  @override
  Future<ControlItem> feature(String id) async {
    final RelayResponse response = await _get('/features/$id');
    return ControlItem.fromJson(_decodeData(response.body));
  }

  @override
  Future<ControlItem> setFeatureEnabled(String id, bool enabled) async {
    final Map<String, dynamic> data = await _putData(
      '/features/$id',
      <String, Object?>{'enabled': enabled},
    );
    return ControlItem.fromJson(data);
  }

  @override
  Future<ControlItem> setFeatureConfig(
    String id,
    Map<String, Object?> knobs,
  ) async {
    final Map<String, dynamic> data = await _putData(
      '/features/$id/config',
      knobs,
    );
    return ControlItem.fromJson(data);
  }

  @override
  Future<List<ControlItem>> tweaks() => _getItems('/tweaks');

  @override
  Future<ControlItem> tweak(String id) async {
    final RelayResponse response = await _get('/tweaks/$id');
    return ControlItem.fromJson(_decodeData(response.body));
  }

  @override
  Future<ControlItem> setTweakEnabled(String id, bool enabled) async {
    final Map<String, dynamic> data = await _putData(
      '/tweaks/$id',
      <String, Object?>{'enabled': enabled},
    );
    return ControlItem.fromJson(data);
  }

  @override
  Future<ControlItem> setTweakConfig(
    String id,
    Map<String, Object?> knobs,
  ) async {
    final Map<String, dynamic> data = await _putData(
      '/tweaks/$id/config',
      knobs,
    );
    return ControlItem.fromJson(data);
  }

  @override
  Future<List<WorldSettings>> worlds() async {
    final RelayResponse response = await _get('/worlds');
    return _decodeList(response.body)
        .map(
          (dynamic entry) =>
              WorldSettings.fromJson(entry as Map<String, dynamic>),
        )
        .toList();
  }

  @override
  Future<WorldSettings> setWorld(
    String name, {
    double? budgetMs,
    double? panicMs,
    double? releaseMs,
  }) async {
    final Map<String, dynamic> data = await _putData(
      '/worlds/${Uri.encodeComponent(name)}',
      <String, Object?>{
        'budgetMs': ?budgetMs,
        'panicMs': ?panicMs,
        'releaseMs': ?releaseMs,
      },
    );
    return WorldSettings.fromJson(data);
  }

  @override
  Future<List<ActionDescriptor>> actions() async {
    final RelayResponse response = await _get('/actions');
    return _decodeList(response.body)
        .map(
          (dynamic entry) =>
              ActionDescriptor.fromJson(entry as Map<String, dynamic>),
        )
        .toList();
  }

  @override
  Future<ActionTicket> executeAction(
    String id, {
    required Map<String, Object?> params,
    required bool confirm,
  }) async {
    final Map<String, dynamic> data = await _postData(
      '/actions/$id/execute',
      <String, Object?>{'params': params, 'confirm': confirm},
    );
    return ActionTicket.fromJson(data);
  }

  @override
  Future<ActionTicketStatus> actionTicket(String ticketId) async {
    final RelayResponse response = await _get(
      '/actions/tickets/${Uri.encodeComponent(ticketId)}',
    );
    final Object? data = response.body['data'];
    return ActionTicketStatus.fromJson(
      data is Map<String, dynamic> ? data : response.body,
    );
  }

  @override
  Future<IncidentStatus> incidents() async {
    final RelayResponse response = await _get('/incidents');
    return IncidentStatus.fromJson(_decodeData(response.body));
  }

  @override
  Future<EnvironmentInfo> environment() async {
    final RelayResponse response = await _get('/environment');
    return EnvironmentInfo.fromJson(_decodeData(response.body));
  }

  @override
  Future<ConfigTree> config() async {
    final RelayResponse response = await _get('/config');
    return ConfigTree.fromJson(_decodeData(response.body));
  }

  @override
  Future<ConfigTree> applyConfig(Map<String, Object?> changes) async {
    final Map<String, dynamic> data = await _putData('/config', changes);
    return ConfigTree.fromJson(data);
  }

  @override
  Future<ConfigTree> applyPreset(String name) async {
    final Map<String, dynamic> data = await _postData(
      '/config/preset/${Uri.encodeComponent(name)}',
      const <String, Object?>{},
    );
    return ConfigTree.fromJson(data);
  }

  @override
  Future<List<String>> logs({int limit = 200}) async =>
      (await logLines(limit: limit)).map((LogLine l) => l.text).toList();

  @override
  Future<List<LogLine>> logLines({int limit = 200, int? after}) async {
    final String query = after == null
        ? 'limit=$limit'
        : 'limit=$limit&after=$after';
    final RelayResponse response = await _get('/logs?$query');
    return LogLine.withTrailingSeq(
      LogLine.listFromJson(_decodeList(response.body)),
      response.body['lastSeq'],
    );
  }

  @override
  Future<bool> executeConsole(String command) async {
    final Map<String, dynamic> data = await _postData(
      '/console/execute',
      <String, Object?>{'command': command},
    );
    final Object? dispatched = data['dispatched'];
    if (dispatched is! bool) {
      throw const ReactUnavailable(
        'Malformed console response: missing dispatched flag',
      );
    }
    return dispatched;
  }

  @override
  Future<PluginApiCatalog> pluginApiPacks() async {
    final RelayResponse response = await _get('/plugin-api-packs');
    return PluginApiCatalog.fromJson(_decodeData(response.body));
  }

  @override
  Future<PluginApiValidationResult> validatePluginApiPack(
    String content,
  ) async {
    final Map<String, dynamic> data = await _postData(
      '/plugin-api-packs/validate',
      <String, Object?>{'content': content},
    );
    return PluginApiValidationResult.fromJson(data);
  }

  @override
  Future<PluginApiPack> installPluginApiPack(String id, String content) async {
    final Map<String, dynamic> data = await _putData(
      '/plugin-api-packs/${Uri.encodeComponent(id)}',
      <String, Object?>{'content': content},
    );
    return PluginApiPack.fromJson(data);
  }

  @override
  Future<PluginApiCatalog> removePluginApiPack(String id) async {
    final Map<String, dynamic> data = await _deleteData(
      '/plugin-api-packs/${Uri.encodeComponent(id)}',
    );
    return PluginApiCatalog.fromJson(data);
  }

  Future<Map<String, dynamic>> _getData(String path) async =>
      _decodeData((await _get(path)).body);

  @override
  Future<ProfilerStatus> profiler() async =>
      ProfilerStatus.fromJson(await _getData('/profiler'));

  @override
  Future<ProfilerStatus> controlProfiler(ProfilerCommand command) async =>
      ProfilerStatus.fromJson(await _postData('/profiler', command.toJson()));

  @override
  Future<ProfilerOwners> profilerOwners({bool idle = false}) async =>
      ProfilerOwners.fromJson(await _getData(profilerOwnersPath(idle: idle)));

  @override
  Future<ProfilerHot> profilerHot({
    String? owner,
    int limit = 50,
    bool idle = false,
  }) async => ProfilerHot.fromJson(
    await _getData(profilerHotPath(owner: owner, limit: limit, idle: idle)),
  );

  @override
  Future<ProfilerTree> profilerTree({
    String? owner,
    String? thread,
    double minPercent = 0.5,
    int maxDepth = 64,
    bool idle = false,
  }) async => ProfilerTree.fromJson(
    await _getData(
      profilerTreePath(
        owner: owner,
        thread: thread,
        minPercent: minPercent,
        maxDepth: maxDepth,
        idle: idle,
      ),
    ),
  );

  @override
  Future<List<ProfilerThread>> profilerThreads({bool idle = false}) async =>
      profilerThreadsFromJson(await _getData(profilerThreadsPath(idle: idle)));

  @override
  Future<SnapshotMeta> createSnapshot(SnapshotRequest request) async =>
      SnapshotMeta.fromJson(await _postData('/snapshots', request.toJson()));

  @override
  Future<List<SnapshotMeta>> snapshots({SnapshotKind? kind}) async =>
      snapshotListFromJson(await _getData(snapshotsPath(kind: kind)));

  @override
  Future<SnapshotDetail> snapshot(String id) async {
    final SnapshotExport? archive = await _downloadSnapshot(id);
    if (archive == null) {
      return SnapshotDetail.fromJson(await _getData(snapshotPath(id)));
    }
    int length = 0;
    final Stream<List<int>> document =
        inflateSnapshotGzip(archive.bytes as Uint8List).map((List<int> chunk) {
          length += chunk.length;
          if (length > _maximumSnapshotBytes) {
            throw const ReactRelayResponseTooLarge();
          }
          return chunk;
        });
    final Object? decoded = jsonDecode(
      await utf8.decoder.bind(document).join(),
    );
    if (decoded is! Map<String, dynamic>) {
      throw const FormatException('Invalid snapshot document');
    }
    return SnapshotDetail.fromJson(decoded);
  }

  @override
  Future<SnapshotExport> exportSnapshot(SnapshotMeta meta) async {
    final SnapshotExport? archive = await _downloadSnapshot(meta.id);
    if (archive != null) return archive;

    // Older servers expose the JSON document but have no chunk endpoint.
    final RelayResponse response = await _get(snapshotPath(meta.id));
    return SnapshotExport(
      filename: snapshotFileName(meta),
      bytes: utf8.encode(jsonEncode(response.body['data'] ?? response.body)),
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
      final Map<String, dynamic> part;
      try {
        part = await _getData(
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

  @override
  Future<void> deleteSnapshot(String id) async {
    await _request('DELETE', snapshotPath(id));
  }
}
