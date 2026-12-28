import '../model/action_descriptor.dart';
import '../model/config_tree.dart';
import '../model/control_item.dart';
import '../model/environment_info.dart';
import '../model/heatmap.dart';
import '../model/identity_info.dart';
import '../model/incident_status.dart';
import '../model/log_line.dart';
import '../model/metric_history.dart';
import '../model/network_info.dart';
import '../model/owner_cost.dart';
import '../model/owner_info.dart';
import '../model/player_navigation.dart';
import '../model/plugin_api_pack.dart';
import '../model/profiler.dart';
import '../model/range_history.dart';
import '../model/role_info.dart';
import '../model/server_snapshot.dart';
import '../model/snapshot.dart';
import '../model/world_settings.dart';
import 'client_interfaces.dart';
import 'react_exceptions.dart';

/// Every question to a server and the meaning of its answer, the same for
/// both transports. How a question travels is [send].
abstract class ReactRequests
    implements
        IReactClient,
        IPingClient,
        IPairingClient,
        IHeatmapClient,
        IPlayerClient,
        IControlClient,
        IOperateClient,
        IActionTicketClient,
        ILogLineClient,
        IConsoleClient,
        IRoleClient,
        IHistoryClient,
        INetworkClient,
        IOwnerClient,
        IPluginApiPackClient,
        IProfilerClient,
        ISnapshotClient {
  /// The decoded answer to one request below `/api/v1`; every refusal is
  /// thrown as a typed error. An answer without a body is a fault unless
  /// [mayBeEmpty].
  Future<Map<String, Object?>> send(
    String method,
    String path, {
    Map<String, Object?>? body,
    bool mayBeEmpty = false,
  });

  Future<Map<String, Object?>> getData(String path) async =>
      dataIn(await send('GET', path));

  Future<Map<String, Object?>> _putData(
    String path,
    Map<String, Object?> body,
  ) async => dataIn(await send('PUT', path, body: body));

  Future<Map<String, Object?>> _postData(
    String path,
    Map<String, Object?> body,
  ) async => dataIn(await send('POST', path, body: body));

  Future<Map<String, Object?>> _deleteData(String path) async =>
      dataIn(await send('DELETE', path));

  Map<String, Object?> dataIn(Map<String, Object?> answer) {
    final Object? data = answer['data'];
    if (data is! Map<String, Object?>) {
      throw const ReactServerFault('Malformed response: missing data object');
    }
    return data;
  }

  List<Object?> _listIn(Map<String, Object?> answer) {
    final Object? data = answer['data'];
    if (data is! List<Object?>) {
      throw const ReactServerFault('Malformed response: missing data list');
    }
    return data;
  }

  Future<List<Object?>> _getList(String path) async =>
      _listIn(await send('GET', path));

  Future<List<ControlItem>> _getItems(String path) async =>
      (await _getList(path))
          .map((Object? e) => ControlItem.fromJson(e as Map<String, Object?>))
          .toList();

  @override
  Future<IdentityInfo> identity() async =>
      IdentityInfo.fromJson(await getData('/identity'));

  @override
  Future<RoleInfo> whoami() async =>
      RoleInfo.fromJson(await getData('/whoami'));

  @override
  Future<void> endPairing() async {
    await send('DELETE', '/token', mayBeEmpty: true);
  }

  @override
  Future<NetworkInfo> network() async {
    try {
      return NetworkInfo.fromJson(await getData('/network'));
    } on FormatException catch (error) {
      throw ReactServerFault(error.message);
    }
  }

  @override
  Future<ServerSnapshot> metrics() async {
    final Map<String, Object?> root = await send('GET', '/metrics?compact=1');
    try {
      return ServerSnapshot.fromJson(root);
    } on TypeError {
      throw const ReactServerFault('Malformed metrics response');
    }
  }

  @override
  Future<List<MetricHistoryDescriptor>> historyCatalog() async =>
      (await _getList('/metrics/catalog'))
          .map(
            (Object? value) =>
                MetricHistoryDescriptor.fromJson(value as Map<String, Object?>),
          )
          .toList();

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
      path =
          '/metrics/history?${encodeQuery(<String, String>{'cursor': cursor})}';
    } else {
      if (ids == null || ids.isEmpty || from == null || to == null) {
        throw ArgumentError('ids, from, and to are required without a cursor');
      }
      path =
          '/metrics/history?${encodeQuery(<String, String>{'ids': ids.join(','), 'from': from.millisecondsSinceEpoch.toString(), 'to': to.millisecondsSinceEpoch.toString(), 'maxPoints': maxPoints.toString(), 'pageSize': pageSize.toString()})}';
    }
    return MetricHistoryPage.fromJson(await getData(path));
  }

  @override
  Future<RangeHistory> metricRange(
    ChartRange range, {
    List<String>? ids,
  }) async => RangeHistory.fromJson(
    await getData(
      '/metrics/range?${encodeQuery(<String, String>{'range': range.id, if (ids != null) 'ids': ids.join(',')})}',
    ),
  );

  @override
  Future<List<HeatmapSummary>> heatmaps() async => (await _getList('/heatmaps'))
      .map((Object? e) => HeatmapSummary.fromJson(e as Map<String, Object?>))
      .toList();

  @override
  Future<HeatmapGrid> heatmap(
    String id, {
    String? world,
    int? centerChunkX,
    int? centerChunkZ,
    int? radius,
  }) async {
    final Map<String, String> params = <String, String>{
      'world': ?world,
      if (centerChunkX != null) 'centerChunkX': centerChunkX.toString(),
      if (centerChunkZ != null) 'centerChunkZ': centerChunkZ.toString(),
      if (radius != null) 'radius': radius.toString(),
    };
    final String query = params.isEmpty ? '' : '?${encodeQuery(params)}';
    return HeatmapGrid.fromJson(await getData('/heatmaps/$id$query'));
  }

  @override
  Future<List<OwnerInfo>> owners() async => (await _getList('/owners'))
      .map((Object? value) => OwnerInfo.fromJson(value as Map<String, Object?>))
      .toList(growable: false);

  @override
  Future<OwnerCostBreakdown> ownerCostBreakdown() async =>
      OwnerCostBreakdown.fromJson(await getData('/owners/cost'));

  @override
  Future<List<OnlinePlayerInfo>> players() async => (await _getList('/players'))
      .map(
        (Object? value) =>
            OnlinePlayerInfo.fromJson(value as Map<String, Object?>),
      )
      .toList(growable: false);

  @override
  Future<PlayerTeleportResult> teleportPlayer(
    String playerId, {
    required String worldKey,
    required int blockX,
    required int blockZ,
  }) async {
    final Map<String, Object?> data = await _postData(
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
  Future<ControlItem> feature(String id) async =>
      ControlItem.fromJson(await getData('/features/$id'));

  @override
  Future<ControlItem> setFeatureEnabled(String id, bool enabled) async =>
      ControlItem.fromJson(
        await _putData('/features/$id', <String, Object?>{'enabled': enabled}),
      );

  @override
  Future<ControlItem> setFeatureConfig(
    String id,
    Map<String, Object?> knobs,
  ) async =>
      ControlItem.fromJson(await _putData('/features/$id/config', knobs));

  @override
  Future<List<ControlItem>> tweaks() => _getItems('/tweaks');

  @override
  Future<ControlItem> tweak(String id) async =>
      ControlItem.fromJson(await getData('/tweaks/$id'));

  @override
  Future<ControlItem> setTweakEnabled(String id, bool enabled) async =>
      ControlItem.fromJson(
        await _putData('/tweaks/$id', <String, Object?>{'enabled': enabled}),
      );

  @override
  Future<ControlItem> setTweakConfig(
    String id,
    Map<String, Object?> knobs,
  ) async => ControlItem.fromJson(await _putData('/tweaks/$id/config', knobs));

  @override
  Future<List<WorldSettings>> worlds() async =>
      (await _getList('/worlds'))
          .map((Object? e) => WorldSettings.fromJson(e as Map<String, Object?>))
          .toList();

  @override
  Future<WorldSettings> setWorld(
    String name, {
    double? budgetMs,
    double? panicMs,
    double? releaseMs,
  }) async {
    final Map<String, Object?> data = await _putData(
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
  Future<List<ActionDescriptor>> actions() async => (await _getList('/actions'))
      .map((Object? e) => ActionDescriptor.fromJson(e as Map<String, Object?>))
      .toList();

  @override
  Future<ActionTicket> executeAction(
    String id, {
    required Map<String, Object?> params,
    required bool confirm,
  }) async {
    final Map<String, Object?> data = await _postData(
      '/actions/$id/execute',
      <String, Object?>{'params': params, 'confirm': confirm},
    );
    return ActionTicket.fromJson(data);
  }

  @override
  Future<ActionTicketStatus> actionTicket(String ticketId) async {
    final Map<String, Object?> root = await send(
      'GET',
      '/actions/tickets/${Uri.encodeComponent(ticketId)}',
    );
    final Object? data = root['data'];
    return ActionTicketStatus.fromJson(
      data is Map<String, Object?> ? data : root,
    );
  }

  @override
  Future<IncidentStatus> incidents() async =>
      IncidentStatus.fromJson(await getData('/incidents'));

  @override
  Future<EnvironmentInfo> environment() async =>
      EnvironmentInfo.fromJson(await getData('/environment'));

  @override
  Future<ConfigTree> config() async =>
      ConfigTree.fromJson(await getData('/config'));

  @override
  Future<ConfigTree> applyConfig(Map<String, Object?> changes) async =>
      ConfigTree.fromJson(await _putData('/config', changes));

  @override
  Future<ConfigTree> applyPreset(String name) async => ConfigTree.fromJson(
    await _postData(
      '/config/preset/${Uri.encodeComponent(name)}',
      const <String, Object?>{},
    ),
  );

  @override
  Future<List<String>> logs({int limit = 200}) async =>
      (await logLines(limit: limit)).map((LogLine l) => l.text).toList();

  @override
  Future<List<LogLine>> logLines({int limit = 200, int? after}) async {
    final Map<String, String> params = <String, String>{
      'limit': limit.toString(),
      if (after != null) 'after': after.toString(),
    };
    final Map<String, Object?> root = await send(
      'GET',
      '/logs?${encodeQuery(params)}',
    );
    return LogLine.withTrailingSeq(
      LogLine.listFromJson(_listIn(root)),
      root['lastSeq'],
    );
  }

  @override
  Future<bool> executeConsole(String command) async {
    final Map<String, Object?> data = await _postData(
      '/console/execute',
      <String, Object?>{'command': command},
    );
    final Object? dispatched = data['dispatched'];
    if (dispatched is! bool) {
      throw const ReactServerFault(
        'Malformed console response: missing dispatched flag',
      );
    }
    return dispatched;
  }

  @override
  Future<PluginApiCatalog> pluginApiPacks() async =>
      PluginApiCatalog.fromJson(await getData('/plugin-api-packs'));

  @override
  Future<PluginApiValidationResult> validatePluginApiPack(
    String content,
  ) async => PluginApiValidationResult.fromJson(
    await _postData('/plugin-api-packs/validate', <String, Object?>{
      'content': content,
    }),
  );

  @override
  Future<PluginApiPack> installPluginApiPack(String id, String content) async =>
      PluginApiPack.fromJson(
        await _putData(
          '/plugin-api-packs/${Uri.encodeComponent(id)}',
          <String, Object?>{'content': content},
        ),
      );

  @override
  Future<PluginApiCatalog> removePluginApiPack(String id) async =>
      PluginApiCatalog.fromJson(
        await _deleteData('/plugin-api-packs/${Uri.encodeComponent(id)}'),
      );

  @override
  Future<ProfilerStatus> profiler() async =>
      ProfilerStatus.fromJson(await getData('/profiler'));

  @override
  Future<ProfilerStatus> controlProfiler(ProfilerCommand command) async =>
      ProfilerStatus.fromJson(await _postData('/profiler', command.toJson()));

  @override
  Future<ProfilerOwners> profilerOwners({bool idle = false}) async =>
      ProfilerOwners.fromJson(await getData(profilerOwnersPath(idle: idle)));

  @override
  Future<ProfilerHot> profilerHot({
    String? owner,
    int limit = 50,
    bool idle = false,
  }) async => ProfilerHot.fromJson(
    await getData(profilerHotPath(owner: owner, limit: limit, idle: idle)),
  );

  @override
  Future<ProfilerTree> profilerTree({
    String? owner,
    String? thread,
    double minPercent = 0.5,
    int maxDepth = 64,
    bool idle = false,
  }) async => ProfilerTree.fromJson(
    await getData(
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
      profilerThreadsFromJson(await getData(profilerThreadsPath(idle: idle)));

  @override
  Future<SnapshotMeta> createSnapshot(SnapshotRequest request) async =>
      SnapshotMeta.fromJson(await _postData('/snapshots', request.toJson()));

  @override
  Future<List<SnapshotMeta>> snapshots({SnapshotKind? kind}) async =>
      snapshotListFromJson(await getData(snapshotsPath(kind: kind)));

  @override
  Future<SnapshotDetail> snapshot(String id) async =>
      SnapshotDetail.fromJson(await getData(snapshotPath(id)));

  @override
  Future<void> deleteSnapshot(String id) async {
    await send('DELETE', snapshotPath(id), mayBeEmpty: true);
  }
}
