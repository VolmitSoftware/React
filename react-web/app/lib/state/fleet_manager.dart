import 'dart:convert';
import 'dart:developer' as developer;

import '../model/network_info.dart';
import '../model/server_capabilities.dart';
import '../model/server_credential.dart';
import '../service/client_interfaces.dart';
import '../service/happy_eyeballs_client.dart';
import '../service/react_exceptions.dart';
import '../service/react_log_socket_interface.dart';
import '../service/react_socket_interface.dart';
import 'connection_manager.dart';
import 'fleet_live_model.dart';
import 'fleet_storage.dart';
import 'memory_fleet_storage.dart';
import 'notifier.dart';
import 'range_pick.dart';
import 'server_session.dart';

typedef ReactClientFactory = IReactClient Function(ServerCredential cred);

typedef RelayClientFactory = IReactClient? Function(ServerCredential cred);

/// The paired entries and the one [ServerSession] each, one entry per
/// server. Notifies listeners when entries are added, removed, renamed or
/// paired again.
///
/// Entries live in localStorage ([storage]). The bearer of an entry paired
/// with Remember this browser off lives in sessionStorage ([session]), so
/// the pairing ends with the tab, as in Animus.
class FleetManager extends Notifier {
  static const String storageKey = 'reactor.fleet';

  /// sessionStorage key of a tab-only entry's bearer.
  static String tokenKey(String id) => 'reactor.token.$id';

  final FleetStorage storage;
  final FleetStorage session;
  final ReactClientFactory clientFactory;
  final RelayClientFactory? relayClientFactory;

  /// Null, or a function that answers null: this server is asked instead.
  final IMetricsSocket? Function(ServerCredential cred)? metricsSocket;
  final ILogSocket? Function(ServerCredential cred)? logSocket;

  /// The time range of the charts of every server.
  final RangePick ranges;

  final List<ServerCredential> _servers = <ServerCredential>[];
  final Map<String, ServerSession> _sessions = <String, ServerSession>{};

  /// Entries whose pairing ended before this page: paired with an RCT2
  /// code, or kept for a tab that closed.
  final Set<String> _ended = <String>{};
  bool _disposed = false;

  /// The stored list as this page last read or wrote it. Another text in the
  /// storage means that another tab has written since.
  String? _lastRaw;
  String? _unreadable;

  /// The entries that list had, each id with its name.
  Map<String, String> _known = const <String, String>{};

  /// Entries whose pairing lives in another tab only. They would stand here
  /// as ended, so they are not shown, and written back as they are.
  final List<ServerCredential> _foreign = <ServerCredential>[];

  FleetManager({
    required this.storage,
    required this.clientFactory,
    this.relayClientFactory,
    this.metricsSocket,
    this.logSocket,
    FleetStorage? session,
  }) : session = session ?? InMemoryFleetStorage(),
       ranges = RangePick(storage) {
    _tryLoadSync();
  }

  List<ServerCredential> get servers =>
      List<ServerCredential>.unmodifiable(_servers);

  /// Sessions in fleet order.
  List<ServerSession> get sessions => <ServerSession>[
    for (final ServerCredential cred in _servers) ?_sessions[cred.id],
  ];

  ServerSession? sessionFor(String id) => _sessions[id];

  /// The saved list when it, or a part of it, could not be read. Nothing is
  /// written over it before [startEmpty] or a new pairing.
  String? get unreadable => _unreadable;

  /// Gives up what could not be read. The servers that could be stay.
  void startEmpty() {
    if (_unreadable == null) return;
    _takeOver();
    _unreadable = null;
    _write();
    _changed();
  }

  /// The entry for the same server as [cred], if any.
  ServerCredential? entryFor(ServerCredential cred) {
    for (final ServerCredential existing in _servers) {
      if (existing.sameServerAs(cred)) return existing;
    }
    return null;
  }

  /// Saves a pairing and opens its session. A server already listed keeps
  /// its entry (id, tags and alerts) and takes the new pairing. Returns the
  /// id the entry is saved under.
  String add(ServerCredential cred) {
    if (_disposed) throw const ReactUnavailable('Fleet closed');
    _takeOver();
    _unreadable = null;
    final ServerCredential? existing = entryFor(cred);
    final ServerCredential saved = existing == null
        ? cred
        : cred.withId(existing.id);
    final int index = _servers.indexWhere(
      (ServerCredential c) => c.id == saved.id,
    );
    _put(saved);
    final ServerCredential? previous = index >= 0 && existing != null
        ? existing
        : null;
    if (previous != null) {
      for (final ServerCredential member in membersOf(saved.id)) {
        _put(
          ServerCredential.networkMemberOf(
            saved,
            member.networkServer ?? member.label,
            _memberSuffix(previous, member),
          ),
        );
      }
    }
    _write();
    _changed();
    return saved.id;
  }

  /// The servers reached through proxy [proxyId], in fleet order.
  List<ServerCredential> membersOf(String proxyId) => <ServerCredential>[
    for (final ServerCredential cred in _servers)
      if (cred.networkOf == proxyId) cred,
  ];

  /// Lists every React server of [network] behind [proxyId] as its own
  /// entry, reached through the proxy, and drops the ones no longer
  /// listed. Entries already listed the same way keep their session.
  /// Returns the ids opened or replaced and the ids removed.
  ({List<String> opened, List<String> removed}) syncNetwork(
    String proxyId,
    List<NetworkServer> network,
  ) {
    final List<String> opened = <String>[];
    final List<String> removed = <String>[];
    ServerCredential? proxy;
    for (final ServerCredential cred in _servers) {
      if (cred.id == proxyId) proxy = cred;
    }
    if (_disposed || proxy == null || proxy.networkMember) {
      return (opened: opened, removed: removed);
    }
    final Map<String, ServerCredential> wanted = <String, ServerCredential>{};
    if ((proxy.hasDirect || proxy.hasRelay) && proxy.bearer.isNotEmpty) {
      for (final NetworkServer server in network) {
        if (!server.react) continue;
        final ServerCredential member = ServerCredential.networkMemberOf(
          proxy,
          server.name,
          server.basePath,
        );
        wanted[member.id] = member;
      }
    }
    for (final ServerCredential member in membersOf(proxyId)) {
      if (!wanted.containsKey(member.id)) {
        _drop(member.id);
        removed.add(member.id);
      }
    }
    for (final ServerCredential member in wanted.values) {
      final int index = _servers.indexWhere(
        (ServerCredential c) => c.id == member.id,
      );
      if (index >= 0 && _servers[index].sameRoute(member)) continue;
      _put(member);
      opened.add(member.id);
    }
    if (opened.isNotEmpty || removed.isNotEmpty) {
      _persist();
      _changed();
    }
    return (opened: opened, removed: removed);
  }

  static String _memberSuffix(ServerCredential proxy, ServerCredential member) {
    String base = proxy.basePath.trim();
    while (base.endsWith('/')) {
      base = base.substring(0, base.length - 1);
    }
    return member.basePath.startsWith(base)
        ? member.basePath.substring(base.length)
        : member.basePath;
  }

  /// Lists [cred] with a new session. The one before it hands its unsaved
  /// edits on.
  void _put(ServerCredential cred) {
    final int index = _servers.indexWhere(
      (ServerCredential c) => c.id == cred.id,
    );
    final ServerSession? before = _sessions[cred.id];
    if (index >= 0) {
      _servers[index] = cred;
    } else {
      _servers.add(cred);
    }
    _ended.remove(cred.id);
    final ServerSession opened = _buildSession(cred, _resolveClient(cred));
    _sessions[cred.id] = opened;
    before
      ?..moveEditsTo(opened)
      ..dispose();
  }

  void _drop(String id) {
    _servers.removeWhere((ServerCredential c) => c.id == id);
    _sessions.remove(id)?.dispose();
    _ended.remove(id);
    session.remove(tokenKey(id));
  }

  /// Whether the server no longer accepts [id]'s pairing, or it ended in
  /// this browser.
  bool pairingEnded(String id) =>
      _ended.contains(id) ||
      _sessions[id]?.connection.access == ConnAccess.revoked;

  /// Takes the pairing's end the server reports (it moves with every use).
  /// Stored only once it moved by an hour, so storage is not rewritten on
  /// every answer.
  void pairingEndsAt(String id, DateTime expiresAt) {
    final int index = _servers.indexWhere((ServerCredential c) => c.id == id);
    if (index < 0) return;
    final ServerCredential cred = _servers[index];
    final DateTime? known = cred.expiresAt;
    if (known != null &&
        expiresAt.difference(known).abs() < const Duration(hours: 1)) {
      return;
    }
    _servers[index] = cred.copyWith(expiresAt: expiresAt.toUtc());
    _sessions[id]?.updateCredential(_servers[index]);
    _persist();
    _changed();
  }

  void rename(String id, String label) {
    final int index = _servers.indexWhere((ServerCredential c) => c.id == id);
    if (index < 0) return;
    _servers[index] = _servers[index].copyWith(label: label);
    _sessions[id]?.updateCredential(_servers[index]);
    _persist();
    _changed();
  }

  /// Forgets [id] in this browser: its entry and its bearer, and on a
  /// proxy the servers reached through it.
  void remove(String id) {
    for (final ServerCredential member in membersOf(id)) {
      _drop(member.id);
    }
    _drop(id);
    _persist();
    _changed();
  }

  /// Asks the server to accept the pairing of [gone] no longer, which this
  /// list has forgotten. One that does not answer keeps it until it has gone
  /// unused for long enough. The servers behind a proxy have its pairing.
  Future<void> endPairing(ServerCredential gone) async {
    if (_disposed ||
        gone.networkMember ||
        !gone.linked ||
        gone.bearer.isEmpty ||
        _servers.any((ServerCredential each) => each.bearer == gone.bearer)) {
      return;
    }
    final IReactClient client = _resolveClient(gone);
    try {
      if (client is IPairingClient) {
        await (client as IPairingClient).endPairing();
      }
    } on Exception catch (error) {
      developer.log('a pairing was not ended: $error', name: 'FleetManager');
    } finally {
      await client.close();
    }
  }

  /// Puts entries back that [remove] or [clearAll] took, each at its place
  /// in the list, in the given order.
  void restore(List<(int, ServerCredential)> entries) {
    for (final (int place, ServerCredential cred) in entries) {
      if (_sessions.containsKey(cred.id)) continue;
      _open(cred, at: place.clamp(0, _servers.length));
    }
    _persist();
    _changed();
  }

  void clearAll() {
    for (final ServerCredential cred in _servers) {
      session.remove(tokenKey(cred.id));
    }
    _disposeAll();
    _servers.clear();
    _ended.clear();
    _foreign.clear();
    _unreadable = null;
    _lastRaw = null;
    _known = const <String, String>{};
    storage.remove(storageKey);
    _changed();
  }

  void importReplace(List<ServerCredential> creds) {
    for (final ServerCredential cred in _servers) {
      session.remove(tokenKey(cred.id));
    }
    final Map<String, ServerSession> before = <String, ServerSession>{
      ..._sessions,
    };
    _sessions.clear();
    _servers.clear();
    _ended.clear();
    _foreign.clear();
    _unreadable = null;
    for (final ServerCredential cred in creds) {
      _open(cred);
    }
    for (final MapEntry<String, ServerSession> each in before.entries) {
      if (_sessions[each.key] case final ServerSession next) {
        each.value.moveEditsTo(next);
      }
      each.value.dispose();
    }
    _write();
    _changed();
  }

  /// What [FleetLiveModel] listens to, one per entry, carrying the
  /// fingerprint so rollups count a server paired twice once.
  List<FleetLiveSource> liveSources() => <FleetLiveSource>[
    for (final ServerSession session in sessions)
      FleetLiveSource.forSession(session),
  ];

  @override
  void dispose() {
    if (_disposed) return;
    _disposed = true;
    _disposeAll();
    ranges.dispose();
    super.dispose();
  }

  void _changed() {
    if (!_disposed) notifyListeners();
  }

  void _disposeAll() {
    for (final ServerSession session in _sessions.values) {
      session.dispose();
    }
    _sessions.clear();
  }

  /// Lists [cred] with its session. An entry without a bearer, or paired
  /// with an RCT2 code, is listed as ended: its session never connects.
  void _open(ServerCredential cred, {int? at}) {
    final ServerCredential entry = cred.linked ? cred : cred.withoutBearer();
    _servers.insert(at ?? _servers.length, entry);
    final ServerSession opened = _buildSession(entry, _resolveClient(entry));
    _sessions[entry.id] = opened;
    if (entry.bearer.isEmpty) {
      _ended.add(entry.id);
      opened.connection.endPairing();
    }
  }

  void _tryLoadSync() {
    final String? raw = storage.read(storageKey);
    _lastRaw = raw;
    if (raw == null) return;
    final List<ServerCredential>? stored = _parse(raw);
    if (stored == null) return;
    _known = _named(stored);
    for (final ServerCredential cred in stored) {
      final String? kept = cred.bearer.isEmpty
          ? session.read(tokenKey(cred.id))
          : null;
      _open(kept == null ? cred : cred.copyWith(bearer: kept));
    }
  }

  static Map<String, String> _named(Iterable<ServerCredential> entries) =>
      <String, String>{
        for (final ServerCredential cred in entries) cred.id: cred.label,
      };

  /// The entries of [raw]. Whatever cannot be read puts it into
  /// [unreadable], and the rest is still good.
  List<ServerCredential>? _parse(String raw) {
    final Object? decoded;
    try {
      decoded = jsonDecode(raw);
    } on FormatException catch (e) {
      developer.log(
        'the saved server list is no JSON: $e',
        name: 'FleetManager',
        level: 500,
      );
      _unreadable = raw;
      return null;
    }
    if (decoded is! List<Object?>) {
      _unreadable = raw;
      return null;
    }
    final List<ServerCredential> entries = <ServerCredential>[];
    for (final Object? item in decoded) {
      try {
        entries.add(ServerCredential.fromJson(item! as Map<String, Object?>));
      } on Object {
        _unreadable = raw;
      }
    }
    return entries;
  }

  /// Another tab has written the list: takes over its servers that came,
  /// went, were renamed or paired again.
  void reload() {
    if (_disposed) return;
    if (_takeOver()) _changed();
  }

  bool _takeOver() {
    final String? raw = storage.read(storageKey);
    if (raw == _lastRaw) return false;
    _unreadable = null;
    final List<ServerCredential>? now = raw == null
        ? const <ServerCredential>[]
        : _parse(raw);
    _lastRaw = raw;
    if (now == null || _unreadable != null) return true;
    final Map<String, String> known = _known;
    _known = _named(now);
    final Map<String, ServerCredential> theirs = <String, ServerCredential>{
      for (final ServerCredential cred in now) cred.id: cred,
    };
    final Set<String> elsewhere = <String>{
      for (final ServerCredential cred in _foreign) cred.id,
    };
    _foreign.clear();
    for (final ServerCredential cred in now) {
      final int index = _servers.indexWhere(
        (ServerCredential mine) => mine.id == cred.id,
      );
      if (index >= 0) {
        _merge(index, cred, known[cred.id]);
      } else if (!known.containsKey(cred.id) || elsewhere.contains(cred.id)) {
        if (cred.bearer.isEmpty && cred.linked) {
          _foreign.add(cred);
        } else {
          _open(cred);
        }
      }
    }
    for (final ServerCredential mine in _servers.toList()) {
      if (known.containsKey(mine.id) && !theirs.containsKey(mine.id)) {
        _drop(mine.id);
      }
    }
    return true;
  }

  /// Puts what another tab changed about one entry into this page's entry.
  void _merge(int index, ServerCredential theirs, String? before) {
    final ServerCredential mine = _servers[index];
    if (theirs.bearer.isNotEmpty && theirs.bearer != mine.bearer) {
      _put(theirs);
      return;
    }
    final DateTime? ends = theirs.expiresAt;
    final DateTime? known = mine.expiresAt;
    final bool later = ends != null && (known == null || ends.isAfter(known));
    final bool renamed = before == null || theirs.label != before;
    if (!later && !renamed) return;
    _servers[index] = mine.copyWith(
      label: renamed ? theirs.label : null,
      expiresAt: later ? ends : null,
    );
    _sessions[mine.id]?.updateCredential(_servers[index]);
  }

  IReactClient _resolveClient(ServerCredential cred) {
    if (!cred.hasRelay) return clientFactory(cred);
    final IReactClient? direct = cred.hasDirect ? clientFactory(cred) : null;
    final IReactClient? relay = relayClientFactory?.call(cred);
    if (direct == null && relay == null) {
      return clientFactory(cred);
    }
    return HappyEyeballsClient(
      direct: direct,
      relay: relay,
      pinnedFingerprint: cred.fingerprint,
    );
  }

  ServerSession _buildSession(ServerCredential cred, IReactClient client) =>
      ServerSession(
        credential: cred,
        client: client,
        connection: _buildManager(cred, client),
        logSocketFactory: logSocket == null || !cred.hasDirect
            ? null
            : () => _directAnswers(client) ? logSocket!(cred) : null,
        ranges: ranges,
      );

  ConnectionManager _buildManager(ServerCredential cred, IReactClient client) {
    Future<bool> identityCheck() => _sameServer(cred, client);
    final Duration maxBackoff = cred.hasRelay
        ? const Duration(seconds: 5)
        : const Duration(seconds: 30);
    final IMetricsSocket? Function(ServerCredential cred)? open = metricsSocket;
    if (open == null || !cred.hasDirect) {
      return ConnectionManager(
        client,
        maxBackoff: maxBackoff,
        identityCheck: identityCheck,
      );
    }
    return ConnectionManager(
      client,
      maxBackoff: maxBackoff,
      identityCheck: identityCheck,
      socketFactory: () {
        if (_directAnswers(client)) return open(cred);
        (client as HappyEyeballsClient).reprobe();
        return null;
      },
    );
  }

  /// Sockets are direct. They wait until the direct address has won a race,
  /// so that a dead one never keeps the relay waiting.
  static bool _directAnswers(IReactClient client) =>
      client is! HappyEyeballsClient || client.activePath == RelayPath.direct;

  /// Unauthenticated ping: does the address still serve the paired server?
  static Future<bool> _sameServer(
    ServerCredential cred,
    IReactClient client,
  ) async {
    final String? pinned = cred.fingerprint;
    if (pinned == null || pinned.isEmpty || client is! IPingClient) {
      return true;
    }
    try {
      final ServerCapabilities capabilities = await (client as IPingClient)
          .ping();
      return capabilities.serverFingerprint == pinned;
    } on ReactWrongServer {
      return false;
    }
  }

  /// Writes the entries to localStorage; a tab-only entry's bearer goes to
  /// sessionStorage instead. Another tab may have written since, so its
  /// changes come first.
  void _persist() {
    _takeOver();
    if (_unreadable != null) return;
    _write();
  }

  void _write() {
    final String encoded = jsonEncode(<Map<String, Object?>>[
      for (final ServerCredential cred in _servers)
        (cred.remember ? cred : cred.withoutBearer()).toJson(),
      for (final ServerCredential cred in _foreign) cred.toJson(),
    ]);
    storage.write(storageKey, encoded);
    _lastRaw = encoded;
    _known = _named(_servers.followedBy(_foreign));
    for (final ServerCredential cred in _servers) {
      if (!cred.remember && cred.bearer.isNotEmpty) {
        session.write(tokenKey(cred.id), cred.bearer);
      } else {
        session.remove(tokenKey(cred.id));
      }
    }
  }
}
