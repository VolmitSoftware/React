/// What a server can be asked, whatever carries the question, and the
/// paths that both transports share.
library;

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
import '../model/server_capabilities.dart';
import '../model/server_snapshot.dart';
import '../model/snapshot.dart';
import '../model/world_settings.dart';

abstract interface class IMetricsClient {
  Future<ServerSnapshot> metrics();
}

abstract interface class IHistoryClient {
  Future<List<MetricHistoryDescriptor>> historyCatalog();
  Future<MetricHistoryPage> historyPage({
    List<String>? ids,
    DateTime? from,
    DateTime? to,
    int maxPoints,
    int pageSize,
    String? cursor,
  });

  /// One stored range of the chart samplers ([kChartSamplerIds] unless
  /// [ids] narrows it), in one response.
  Future<RangeHistory> metricRange(ChartRange range, {List<String>? ids});
}

abstract interface class IReactClient implements IMetricsClient {
  Future<IdentityInfo> identity();
  Future<void> close();
}

abstract interface class IPingClient {
  Future<ServerCapabilities> ping();
}

abstract interface class IHeatmapClient {
  Future<List<HeatmapSummary>> heatmaps();
  Future<HeatmapGrid> heatmap(
    String id, {
    String? world,
    int? centerChunkX,
    int? centerChunkZ,
    int? radius,
  });
}

abstract interface class IPlayerClient {
  Future<List<OnlinePlayerInfo>> players();
  Future<PlayerTeleportResult> teleportPlayer(
    String playerId, {
    required String worldKey,
    required int blockX,
    required int blockZ,
  });
}

abstract interface class IControlClient {
  Future<List<ControlItem>> features();
  Future<ControlItem> feature(String id);
  Future<ControlItem> setFeatureEnabled(String id, bool enabled);
  Future<ControlItem> setFeatureConfig(String id, Map<String, Object?> knobs);
  Future<List<ControlItem>> tweaks();
  Future<ControlItem> tweak(String id);
  Future<ControlItem> setTweakEnabled(String id, bool enabled);
  Future<ControlItem> setTweakConfig(String id, Map<String, Object?> knobs);
  Future<List<WorldSettings>> worlds();
  Future<WorldSettings> setWorld(
    String name, {
    double? budgetMs,
    double? panicMs,
    double? releaseMs,
  });
}

abstract interface class IActionClient {
  Future<List<ActionDescriptor>> actions();
  Future<ActionTicket> executeAction(
    String id, {
    required Map<String, Object?> params,
    required bool confirm,
  });
}

/// Ticket status for a queued action. Old plugins answer 404.
abstract interface class IActionTicketClient {
  Future<ActionTicketStatus> actionTicket(String ticketId);
}

abstract interface class IIncidentClient {
  Future<IncidentStatus> incidents();
}

abstract interface class IEnvironmentClient {
  Future<EnvironmentInfo> environment();
}

abstract interface class IConfigClient {
  Future<ConfigTree> config();
  Future<ConfigTree> applyConfig(Map<String, Object?> changes);
  Future<ConfigTree> applyPreset(String name);
}

abstract interface class ILogClient {
  Future<List<String>> logs({int limit});
}

/// Sequenced log lines. [after] asks for lines with a higher seq; servers
/// that ignore it return the tail.
abstract interface class ILogLineClient {
  Future<List<LogLine>> logLines({int limit, int? after});
}

abstract interface class IConsoleClient {
  Future<bool> executeConsole(String command);
}

abstract interface class IPairingClient {
  /// The server accepts this pairing no longer.
  Future<void> endPairing();
}

abstract interface class IRoleClient {
  Future<RoleInfo> whoami();
}

/// `GET /network`: the servers behind a Velocity or BungeeCord proxy.
abstract interface class INetworkClient {
  Future<NetworkInfo> network();
}

/// `GET /owners`: every loaded plugin or mod.
abstract interface class IOwnerClient {
  Future<List<OwnerInfo>> owners();

  /// `GET /owners/cost`: each owner's cost split by kind of work.
  Future<OwnerCostBreakdown> ownerCostBreakdown();
}

/// The sampling profiler: `GET`/`POST /profiler` and its views.
abstract interface class IProfilerClient {
  Future<ProfilerStatus> profiler();
  Future<ProfilerStatus> controlProfiler(ProfilerCommand command);
  Future<ProfilerOwners> profilerOwners({bool idle});
  Future<ProfilerHot> profilerHot({String? owner, int limit, bool idle});
  Future<ProfilerTree> profilerTree({
    String? owner,
    String? thread,
    double minPercent,
    int maxDepth,
    bool idle,
  });
  Future<List<ProfilerThread>> profilerThreads({bool idle});
}

/// Frozen profiles and heatmaps: `/snapshots`.
abstract interface class ISnapshotClient {
  Future<SnapshotMeta> createSnapshot(SnapshotRequest request);
  Future<List<SnapshotMeta>> snapshots({SnapshotKind? kind});
  Future<SnapshotDetail> snapshot(String id);
  Future<SnapshotExport> exportSnapshot(SnapshotMeta meta);
  Future<void> deleteSnapshot(String id);
}

String encodeQuery(Map<String, String> params) => params.entries
    .map(
      (MapEntry<String, String> e) =>
          '${Uri.encodeQueryComponent(e.key)}=${Uri.encodeQueryComponent(e.value)}',
    )
    .join('&');

/// `/profiler/owners`; [idle] keeps samples of parked and sleeping threads.
String profilerOwnersPath({bool idle = false}) =>
    idle ? '/profiler/owners?idle=true' : '/profiler/owners';

/// `/profiler/threads`, with idle samples when [idle].
String profilerThreadsPath({bool idle = false}) =>
    idle ? '/profiler/threads?idle=true' : '/profiler/threads';

/// `/profiler/hot` with its query.
String profilerHotPath({String? owner, int limit = 50, bool idle = false}) =>
    '/profiler/hot?${encodeQuery(<String, String>{'owner': ?owner, 'limit': '$limit', if (idle) 'idle': 'true'})}';

/// `/profiler/tree` with its query: numbered threads grouped and plumbing
/// folded by the server.
String profilerTreePath({
  String? owner,
  String? thread,
  double minPercent = 0.5,
  int maxDepth = 64,
  bool idle = false,
}) =>
    '/profiler/tree?${encodeQuery(<String, String>{'owner': ?owner, 'thread': ?thread, 'minPercent': '$minPercent', 'maxDepth': '$maxDepth', 'group': 'true', 'collapse': 'true', if (idle) 'idle': 'true'})}';

/// `/snapshots`, narrowed to [kind] when given.
String snapshotsPath({SnapshotKind? kind}) =>
    kind == null ? '/snapshots' : '/snapshots?kind=${kind.wire}';

/// `/snapshots/{id}` and below.
String snapshotPath(String id, [String rest = '']) =>
    '/snapshots/${Uri.encodeComponent(id)}$rest';

abstract interface class IPluginApiPackClient {
  Future<PluginApiCatalog> pluginApiPacks();
  Future<PluginApiValidationResult> validatePluginApiPack(String content);
  Future<PluginApiPack> installPluginApiPack(String id, String content);
  Future<PluginApiCatalog> removePluginApiPack(String id);
}

abstract interface class IOperateClient
    implements
        IActionClient,
        IIncidentClient,
        IEnvironmentClient,
        IConfigClient,
        ILogClient {}
