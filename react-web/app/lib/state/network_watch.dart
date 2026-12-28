import '../model/network_info.dart';
import '../model/server_credential.dart';
import '../service/client_interfaces.dart';
import 'connection_manager.dart';
import 'fleet_manager.dart';
import 'server_live.dart';
import 'live_board.dart';
import 'notifier.dart';
import 'polled.dart';
import 'server_session.dart';

/// Asks every live proxy which servers stand behind it, and keeps the list
/// of saved servers in step.
class NetworkWatch extends Notifier {
  NetworkWatch(this._fleet, this._live, this._sight) {
    _live.all.addListener(_follow);
    _fleet.addListener(_noticeForgotten);
    _noticeForgotten();
    _follow();
  }

  static const Duration often = Duration(seconds: 3);
  static const Duration seldom = Duration(seconds: 30);

  final FleetManager _fleet;
  final LiveBoard _live;
  final PageSight _sight;
  final Map<String, (ServerSession, Polled<NetworkInfo>)> _asked =
      <String, (ServerSession, Polled<NetworkInfo>)>{};

  /// Servers behind a proxy that a person forgot. They stay away until the
  /// page opens again.
  final Set<String> _forgotten = <String>{};
  Set<String> _members = <String>{};
  final Map<String, String> _proxyOf = <String, String>{};
  bool _syncing = false;
  String? _shown;

  /// The answers of the proxy [id]. Null for a server that is none, and
  /// while nobody knows yet.
  Polled<NetworkInfo>? of(String id) => _asked[id]?.$2;

  /// The proxy whose Now shows, which is asked more often.
  void show(String? id) {
    if (id == _shown) return;
    of(_shown ?? '')?.every = seldom;
    _shown = id;
    of(id ?? '')?.every = often;
  }

  void _follow() {
    if (disposed) return;
    for (final String id in _asked.keys.toList()) {
      if (identical(_fleet.sessionFor(id), _asked[id]!.$1)) continue;
      _asked.remove(id)!.$2.dispose();
    }
    bool more = false;
    for (final ServerSession session in _fleet.sessions) {
      final FleetServerLive? server = _live.server(session.serverId);
      final bool answers = server?.state == ConnState.live;
      final (ServerSession, Polled<NetworkInfo>)? asked =
          _asked[session.serverId];
      if (asked != null) {
        answers ? asked.$2.start() : asked.$2.stop();
        continue;
      }
      if (!answers) continue;
      if (session.identity.info == null) {
        // The next frame comes back here with the answer.
        session.identity.load();
        continue;
      }
      if (session.identity.proxy && _askProxy(session)) more = true;
    }
    if (more) notifyListeners();
  }

  /// A proxy behind another one keeps its servers to itself.
  bool _askProxy(ServerSession session) {
    final INetworkClient? client = session.clientAs<INetworkClient>();
    if (client == null || session.credential.networkMember) return false;
    final String id = session.serverId;
    final Polled<NetworkInfo> answers = Polled<NetworkInfo>(
      client.network,
      every: id == _shown ? often : seldom,
      sight: _sight,
    );
    int seen = 0;
    answers.addListener(() {
      if (answers.stamp == seen) return;
      seen = answers.stamp;
      _sync(id, answers.value!);
    });
    _asked[id] = (session, answers);
    answers.start();
    return true;
  }

  void _sync(String proxyId, NetworkInfo info) {
    _syncing = true;
    try {
      _fleet.syncNetwork(proxyId, <NetworkServer>[
        for (final NetworkServer server in info.servers)
          if (!_forgotten.contains(
            ServerCredential.networkMemberId(proxyId, server.name),
          ))
            server,
      ]);
    } finally {
      _syncing = false;
      _remember();
    }
  }

  void _remember() {
    _members = _membersNow();
    for (final ServerCredential server in _fleet.servers) {
      if (server.networkOf case final String proxy) _proxyOf[server.id] = proxy;
    }
  }

  Set<String> _membersNow() => <String>{
    for (final ServerCredential server in _fleet.servers)
      if (server.networkMember) server.id,
  };

  /// A member that went although its proxy is still saved was forgotten by
  /// the person. One that is back was brought back by Undo.
  void _noticeForgotten() {
    if (_syncing) return;
    final Set<String> now = _membersNow();
    final Set<String> saved = <String>{
      for (final ServerCredential server in _fleet.servers) server.id,
    };
    for (final String id in _members.difference(now)) {
      final String? proxy = _proxyOf[id];
      if (proxy != null && saved.contains(proxy)) _forgotten.add(id);
    }
    _forgotten.removeAll(now);
    _remember();
  }

  @override
  void dispose() {
    if (disposed) return;
    _live.all.removeListener(_follow);
    _fleet.removeListener(_noticeForgotten);
    for (final (ServerSession, Polled<NetworkInfo>) asked in _asked.values) {
      asked.$2.dispose();
    }
    _asked.clear();
    super.dispose();
  }
}
