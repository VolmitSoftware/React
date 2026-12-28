import 'dart:async';

import '../model/server_credential.dart';
import '../model/server_revisions.dart';
import '../service/cached_role_client.dart';
import '../service/client_interfaces.dart';
import '../service/happy_eyeballs_client.dart';
import '../service/react_log_socket_interface.dart';
import 'actions_controller.dart';
import 'config_controller.dart';
import 'connection_manager.dart';
import 'control_list_controller.dart';
import 'edits.dart';
import 'log_controller.dart';
import 'notifier.dart';
import 'owners_controller.dart';
import 'pack_drafts.dart';
import 'pending_edits.dart';
import 'plugin_api_packs_controller.dart';
import 'range_pick.dart';
import 'revision_feed.dart';
import 'sampler_catalog.dart';
import 'series_store.dart';
import 'server_identity.dart';
import 'world_overrides_controller.dart';

/// Everything the app holds for one paired entry: its client, live
/// connection, revision feed and data controllers. Owned by `FleetManager`,
/// created once per entry and disposed when the entry is removed or
/// replaced, so a controller can only ever talk to the server it was made
/// for.
class ServerSession {
  ServerCredential _credential;
  final IReactClient client;
  final ConnectionManager connection;
  final RevisionFeed revisions;
  final ILogSocket? Function()? logSocketFactory;

  /// The time range of the charts, shared by every server.
  final RangePick ranges;

  /// Distinguishes this session from an earlier one with the same id (an
  /// entry replaced by a new pairing). Use it to key the server page.
  final String key;

  /// Unsaved edits of the features, tweaks, worlds and the configuration.
  final TuningEdits edits;

  /// Whether the lines of the log are held. Following it opens no socket.
  final Flag logHeld = Flag();

  /// Unsaved texts of API packs.
  late final PackDrafts drafts = PackDrafts(serverId, () => packs);

  ControlListController? _features;
  ControlListController? _tweaks;
  WorldOverridesController? _worlds;
  ConfigController? _config;
  ActionsController? _actions;
  PluginApiPacksController? _packs;
  OwnersController? _owners;
  LogController? _logs;
  SamplerCatalog? _catalog;
  ServerIdentity? _identity;
  SeriesStore? _series;
  CachedRoleClient? _roles;
  bool _disposed = false;

  static int _epoch = 0;

  ServerSession({
    required ServerCredential credential,
    required this.client,
    required this.connection,
    this.logSocketFactory,
    RangePick? ranges,
  }) : _credential = credential,
       ranges = ranges ?? RangePick(),
       key = '${credential.id}#${++_epoch}',
       edits = TuningEdits(credential.id),
       revisions = RevisionFeed(
         connection.snapshots,
         returns: connection.stateChanges.where(
           (ConnState state) => state == ConnState.live,
         ),
       );

  String get serverId => _credential.id;
  ServerCredential get credential => _credential;
  String get label => _credential.label;
  String? get fingerprint => _credential.fingerprint;
  String get tokenId => _credential.tokenId;
  String? get role => _credential.role;
  ConnAccess get access => connection.access;
  bool get disposed => _disposed;

  /// How the entry reaches its server: as paired, and for dual entries the
  /// path in use right now.
  ServerTransport get transport => _credential.transport;

  RelayPath get activePath {
    final IReactClient c = client;
    if (c is HappyEyeballsClient) return c.activePath;
    return _credential.hasDirect ? RelayPath.direct : RelayPath.relay;
  }

  void updateCredential(ServerCredential next) {
    assert(next.id == _credential.id);
    _credential = next;
  }

  T _capability<T>() {
    final IReactClient c = client;
    if (c is T) return c as T;
    throw StateError('${_credential.id} does not support $T');
  }

  bool supports<T>() => client is T;

  /// The client as one capability (heatmaps, players, history, incidents,
  /// console), or null when this transport does not offer it. Bound to this
  /// server like everything else on the session.
  T? clientAs<T>() {
    final IReactClient c = client;
    return c is T ? c as T : null;
  }

  ControlListController get features => _features ??= ControlListController(
    _capability<IControlClient>(),
    isTweaks: false,
    pending: edits,
    serverId: serverId,
    revisions: revisions,
  );

  ControlListController get tweaks => _tweaks ??= ControlListController(
    _capability<IControlClient>(),
    isTweaks: true,
    pending: edits,
    serverId: serverId,
    revisions: revisions,
  );

  WorldOverridesController get worlds => _worlds ??= WorldOverridesController(
    _capability<IControlClient>(),
    pending: edits,
    serverId: serverId,
    revisions: revisions,
  );

  ConfigController get config => _config ??= ConfigController(
    _capability<IConfigClient>(),
    pending: edits,
    serverId: serverId,
    revisions: revisions,
  );

  ActionsController get actions => _actions ??= ActionsController(
    _capability<IActionClient>(),
    serverId: serverId,
    revisions: revisions,
  );

  PluginApiPacksController get packs => _packs ??= PluginApiPacksController(
    _capability<IPluginApiPackClient>(),
    serverId: serverId,
    revisions: revisions,
  );

  OwnersController get owners => _owners ??= OwnersController(
    _capability<IOwnerClient>(),
    serverId: serverId,
    revisions: revisions,
  );

  /// Opens its socket when the first listener attaches and closes it 30 s
  /// after the last one leaves.
  LogController get logs => _logs ??= LogController(
    _capability<ILogClient>(),
    socketFactory: logSocketFactory,
    autoSuspend: true,
    heldFlag: logHeld,
  );

  /// `/whoami` for this server, asked once for every page; null when the
  /// transport has no role route.
  CachedRoleClient? get roles {
    final IRoleClient? client = clientAs<IRoleClient>();
    if (client == null) return null;
    return _roles ??= CachedRoleClient(client);
  }

  /// The server's software and whether it calls add-ons plugins or mods.
  /// Asked once the server answers.
  ServerIdentity get identity => _identity ??= ServerIdentity(client);

  /// The samplers this server cannot report; loads when a page listens.
  SamplerCatalog get catalog =>
      _catalog ??= SamplerCatalog(clientAs<IHistoryClient>());

  /// What the charts draw; null when the transport has no history routes.
  SeriesStore? get series {
    final IHistoryClient? history = clientAs<IHistoryClient>();
    if (history == null) return null;
    return _series ??= SeriesStore(
      history,
      connection.snapshots,
      pick: ranges,
      latest: connection.latestSnapshot,
      returns: revisions.returns,
    );
  }

  EditSource _editsOf(RevisionKind kind) => switch (kind) {
    RevisionKind.features => features,
    RevisionKind.tweaks => tweaks,
    RevisionKind.worlds => worlds,
    RevisionKind.config => config,
    _ => throw ArgumentError.value(kind, 'kind', 'has no edits'),
  };

  /// Gives the unsaved work to [next], the session that stands in for this one
  /// after a new pairing. Another server gets nothing.
  void moveEditsTo(ServerSession next) {
    if (next.fingerprint != fingerprint) return;
    for (final MapEntry<RevisionKind, StagedEdits> each
        in edits.take().entries) {
      next._editsOf(each.key).putEdits(each.value);
    }
    drafts.moveTo(next.drafts);
  }

  void dispose() {
    if (_disposed) return;
    _disposed = true;
    _catalog?.dispose();
    _identity?.dispose();
    _series?.dispose();
    _features?.dispose();
    _tweaks?.dispose();
    _worlds?.dispose();
    _config?.dispose();
    _actions?.dispose();
    _packs?.dispose();
    _owners?.dispose();
    _logs?.dispose();
    logHeld.dispose();
    edits.dispose();
    drafts.dispose();
    revisions.dispose();
    connection.dispose();
    unawaited(client.close());
  }
}
