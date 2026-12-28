part of 'fleet.dart';

/// A pairing token the way the plugin's `WebTokens` keeps it: the bearer is
/// `<id>.<secret>`, the pairing ends after [lifetime] without use, and an
/// ended token is remembered with its reason.
final class FakeToken {
  final String id;
  final String label;
  final String role;
  final String bearer;
  final Duration lifetime;
  DateTime expiresAt;

  /// `token_revoked` or `token_expired` once the pairing ended.
  String? ended;
  String? client;

  FakeToken({
    required this.id,
    required this.label,
    required this.role,
    required this.bearer,
    required this.lifetime,
    required this.expiresAt,
  });

  List<String> get scopes => roleScopes[role] ?? const <String>[];

  /// The `whoami` body, and `summary.pairing`.
  Map<String, Object?> toJson() => <String, Object?>{
    'tokenId': id,
    'label': label,
    'role': role,
    'scopes': scopes,
    'expiresAt': _instant(expiresAt),
    'lifetimeSeconds': lifetime.inSeconds,
  };
}

/// A link `/react web pair` printed: one-time, ten minutes.
final class FakeLink {
  final String tokenId;
  final String secret;
  final String role;
  final String label;
  final Duration lifetime;
  final DateTime expiresAt;

  /// open, used or revoked.
  String state = 'open';

  FakeLink({
    required this.tokenId,
    required this.secret,
    required this.role,
    required this.label,
    required this.lifetime,
    required this.expiresAt,
  });
}

/// "2026-11-20T10:00:00Z": whole seconds, as the plugin writes instants.
String _instant(DateTime at) =>
    '${at.toUtc().toIso8601String().split('.').first}Z';

/// The live state of one fake server.
final class _FakeServer {
  final FakeServerProfile profile;
  final List<int> secret;
  final Map<String, FakeToken> tokens = <String, FakeToken>{};
  final Map<String, FakeLink> links = <String, FakeLink>{};
  final Map<String, int> counters = <String, int>{};
  final Map<String, String> unavailable = <String, String>{};
  final Map<String, int> revisions = <String, int>{
    for (final String kind in _revisionKinds) kind: 1,
  };
  final List<Map<String, Object?>> features;
  final List<Map<String, Object?>> tweaks;
  final List<Map<String, Object?>> worlds;
  final List<Map<String, Object?>> players;
  final Map<String, Object?> config;
  final Map<String, Object?> pluginApiCatalog;
  final List<_LogLine> logs;
  final FakeProfiler profiler;
  final FakeSnapshots snapshots;
  final Map<WebSocket, String> metricsSockets = <WebSocket, String>{};
  final Set<_LogSession> logSessions = <_LogSession>{};
  final Map<String, _Ticket> tickets = <String, _Ticket>{};
  final ListQueue<Map<String, Object?>> requests =
      ListQueue<Map<String, Object?>>();
  int logNumber;
  int logSeq;
  int sequence = 0;
  int ticketCount = 0;
  int mutateCursor = 0;
  int throttleCount = 0;
  int throttleRetryAfter = 0;
  bool quiet = false;

  /// Answers nothing: every connection is dropped, as a stopped server.
  bool down = false;
  bool failNextAction = false;
  Timer? revisionPush;

  /// Answers as a Velocity proxy: `/network` lists the other servers, each
  /// reachable under `/<proxy>/api/v1/network/servers/<slug>` with the proxy's tokens.
  bool isProxy = false;

  /// The proxy this server stands behind; its tokens work here too.
  _FakeServer? proxy;

  _FakeServer(
    this.profile,
    PluginControlSource controls,
    int backlog,
    DateTime now,
  ) : secret = sha256.convert(utf8.encode('react-fake-${profile.slug}')).bytes,
      features = FakeFixtures.controls(profile, controls.features),
      tweaks = FakeFixtures.controls(profile, controls.tweaks),
      worlds = FakeFixtures.worlds(profile),
      players = FakeFixtures.players(profile),
      config = HostFixtures.config(profile),
      pluginApiCatalog = HostFixtures.pluginApiPacks(profile),
      profiler = FakeProfiler(profile),
      snapshots = FakeSnapshots(profile),
      logs = <_LogLine>[
        for (final (int index, String line) in FakeFixtures.logBacklog(
          profile,
          now,
          backlog,
        ).indexed)
          _LogLine(index + 1, line),
      ],
      logNumber = backlog,
      logSeq = backlog {
    // Folia has no single tick; the plugin reports those samplers as
    // unavailable and leaves them out of live frames.
    if (profile.folia) {
      for (final String id in kFoliaUnreported) {
        unavailable[id] = 'source-unavailable';
      }
    }
  }

  /// The ready admin token the fake's own tests use.
  String get builtInAdminId =>
      'tok_${'${profile.slug}admin'.padRight(16, 'x')}';

  /// A secret for [id], the same every run (43 base64url characters).
  String secretFor(String id, String purpose) => base64Url
      .encode(sha256.convert(utf8.encode('$purpose\n$id')).bytes)
      .replaceAll('=', '')
      .substring(0, 43);

  /// A token without a link, as the plugin would hold after a pairing.
  FakeToken mint(
    String role,
    String label,
    String id, {
    Duration lifetime = const Duration(days: 7),
  }) {
    final FakeToken token = FakeToken(
      id: id,
      label: label,
      role: role,
      bearer: '$id.${secretFor(id, 'bearer')}',
      lifetime: lifetime,
      expiresAt: DateTime.now().toUtc().add(lifetime),
    );
    tokens[id] = token;
    return token;
  }

  /// The token presenting [bearer], ended ones included.
  FakeToken? verify(String bearer) {
    final int dot = bearer.indexOf('.');
    if (dot < 0) return null;
    final FakeToken? token = tokens[bearer.substring(0, dot)];
    if (token == null || token.bearer != bearer) return proxy?.verify(bearer);
    if (token.ended == null && !token.expiresAt.isAfter(DateTime.now())) {
      token.ended = 'token_expired';
    }
    return token;
  }

  /// Bumps [kind] and, like the plugin, pushes a metrics frame with the
  /// new revisions shortly after the write, repeating the sequence.
  int bump(String kind) {
    revisionPush ??= Timer(const Duration(milliseconds: 50), () {
      revisionPush = null;
      broadcastMetrics(DateTime.now(), advance: false);
    });
    return revisions[kind] = revisions[kind]! + 1;
  }

  /// The full snapshot of `GET /metrics`: every sampler with `available`
  /// and `unavailableReason`, plus `data.revisions`.
  Map<String, Object?> metricsBody(DateTime now, {bool advance = true}) {
    final Map<String, Object?> body = FakeFixtures.metrics(
      profile,
      sequence: advance ? ++sequence : sequence,
      now: now,
    );
    final Map<String, Object?> data = body['data'] as Map<String, Object?>;
    for (final Object? item in data['samplers'] as List<Object?>) {
      final Map<String, Object?> sampler = item as Map<String, Object?>;
      final String? reason = unavailable[sampler['id']];
      sampler['available'] = reason == null;
      sampler['unavailableReason'] = reason;
    }
    (data['samplers'] as List<Object?>).addAll(
      HostFixtures.ownerCosts(profile, now),
    );
    data['revisions'] = Map<String, int>.of(revisions);
    return body;
  }

  /// The `/ws/metrics` frame and `GET /metrics?compact=1` body: available
  /// samplers only, as `{id, name, suffix, value, display}`.
  Map<String, Object?> compactBody(DateTime now, {bool advance = true}) {
    final Map<String, Object?> body = metricsBody(now, advance: advance);
    final Map<String, Object?> data = body['data'] as Map<String, Object?>;
    data['samplers'] = <Map<String, Object?>>[
      for (final Object? item in data['samplers'] as List<Object?>)
        if ((item as Map<String, Object?>)['available'] == true)
          <String, Object?>{
            for (final String key in _compactSamplerKeys) key: item[key],
          },
    ];
    return body;
  }

  _LogLine addLog(String line) {
    final _LogLine entry = _LogLine(++logSeq, line);
    logs.add(entry);
    if (logs.length > 2000) logs.removeRange(0, logs.length - 2000);
    for (final _LogSession session in logSessions) {
      session.enqueue(entry);
    }
    return entry;
  }

  void record(String method, String path, String? tokenId, int status) {
    requests.add(<String, Object?>{
      'method': method,
      'path': path,
      'tokenId': tokenId,
      'status': status,
    });
    while (requests.length > 50) {
      requests.removeFirst();
    }
  }
}
