part of 'fleet.dart';

/// `GET /logs`: `{data, lastSeq}` with the last `limit` lines as plain
/// strings, or with `after` the first `limit` lines past that seq as
/// `{seq, line}` objects. `lastSeq` is the seq of the last line in `data`
/// (the newest seq when `data` is empty).
Map<String, Object?> _logPage(_FakeServer state, Map<String, String> query) {
  final int limit = (int.tryParse(query['limit'] ?? '') ?? 200).clamp(1, 1000);
  final String? rawAfter = query['after'];
  final List<_LogLine> lines;
  if (rawAfter == null) {
    lines = state.logs.sublist(math.max(0, state.logs.length - limit));
  } else {
    final int? after = int.tryParse(rawAfter);
    if (after == null) {
      throw const _Reject(HttpStatus.badRequest, 'after must be an integer');
    }
    lines = state.logs
        .where((_LogLine line) => line.seq > after)
        .take(limit)
        .toList();
  }
  return <String, Object?>{
    'data': <Object?>[
      for (final _LogLine line in lines)
        rawAfter == null ? line.line : line.toJson(),
    ],
    'lastSeq': lines.isEmpty ? state.logSeq : lines.last.seq,
  };
}

/// An action run: queued, running after 0.5 s, done (or failed when
/// [fails]) after 1.5 s. `message` stays empty until it ends.
final class _Ticket {
  static const Map<String, String> _doneMessages = <String, String>{
    'action-incident-playbook': 'Incident playbook finished',
    'action-prewarm-critical-chunks': 'Prewarmed critical chunks',
    'action-quarantine-hot-chunks': 'Quarantined hot chunks',
    'action-trim-entities-by-age-priority': 'Trimmed entities by age',
    'action-hopper-network-normalize': 'Normalized hopper networks',
    'capture-profile': 'Captured profile',
    'collect-garbage': 'Collected garbage',
    'purge-chunks': 'Purged idle chunks',
    'purge-entities': 'Purged entities',
  };

  final String id;
  final String actionId;
  final String actionName;
  final DateTime createdAt;
  final bool fails;

  const _Ticket(
    this.id,
    this.actionId,
    this.actionName,
    this.createdAt, {
    this.fails = false,
  });

  Map<String, Object?> toJson(DateTime now) {
    final int elapsed = now.difference(createdAt).inMilliseconds;
    final String state = elapsed < 500
        ? 'queued'
        : elapsed < 1500
        ? 'running'
        : fails
        ? 'failed'
        : 'done';
    return <String, Object?>{
      'id': id,
      'state': state,
      'message': switch (state) {
        'done' => _doneMessages[actionId] ?? '$actionName finished',
        'failed' => '$actionName failed: the server rejected the request',
        _ => '',
      },
    };
  }
}

/// The plugin's history cursor: the query and the start of the next page.
final class _HistoryCursor {
  final List<String> ids;
  final int from;
  final int to;
  final int pageFrom;
  final int resolution;
  final int sequence;
  final int through;
  final int pagePoints;

  const _HistoryCursor({
    required this.ids,
    required this.from,
    required this.to,
    required this.pageFrom,
    required this.resolution,
    required this.sequence,
    required this.through,
    required this.pagePoints,
  });

  _HistoryCursor next(int pageTo) => _HistoryCursor(
    ids: ids,
    from: from,
    to: to,
    pageFrom: pageTo,
    resolution: resolution,
    sequence: sequence,
    through: through,
    pagePoints: pagePoints,
  );

  String encode() => base64Url
      .encode(
        utf8.encode(
          jsonEncode(<String, Object?>{
            'ids': ids,
            'from': from,
            'to': to,
            'pageFrom': pageFrom,
            'resolution': resolution,
            'sequence': sequence,
            'through': through,
            'pagePoints': pagePoints,
          }),
        ),
      )
      .replaceAll('=', '');

  static _HistoryCursor decode(String raw) {
    try {
      final Map<String, Object?> json = jsonDecode(
        utf8.decode(base64Url.decode(base64Url.normalize(raw))),
      ) as Map<String, Object?>;
      return _HistoryCursor(
        ids: (json['ids'] as List<Object?>).cast<String>(),
        from: json['from'] as int,
        to: json['to'] as int,
        pageFrom: json['pageFrom'] as int,
        resolution: json['resolution'] as int,
        sequence: json['sequence'] as int,
        through: json['through'] as int,
        pagePoints: json['pagePoints'] as int,
      );
    } on Object {
      throw const _Reject(HttpStatus.badRequest, 'Invalid cursor');
    }
  }
}

/// `GET /api/v1/summary`: the start page's row, about 450 bytes.
Map<String, Object?> _summary(
  _FakeServer state,
  FakeToken token,
  DateTime now,
) {
  final Map<String, Object?> incidents = IncidentFixtures.incidents(
    state.profile,
    now,
  );
  double? value(String id) {
    for (final Map<String, Object?> sampler in FakeFixtures.metricData(
      state.profile,
      now,
    )) {
      if (sampler['id'] == id && !state.unavailable.containsKey(id)) {
        return (sampler['value'] as num).toDouble();
      }
    }
    return null;
  }

  final double? players = value('players');
  final double? tps = value('ticks-per-second');
  final double? tick = value('tick-time');
  final List<Object?> events =
      incidents['incidents'] as List<Object?>? ?? const <Object?>[];
  return <String, Object?>{
    'serverName': state.profile.label,
    'fingerprint': state.profile.fingerprint,
    'capturedAtMs': now.millisecondsSinceEpoch,
    'players': players?.round(),
    'tps': tps == null ? null : double.parse(tps.toStringAsFixed(1)),
    'tickMs': tick == null ? null : double.parse(tick.toStringAsFixed(1)),
    'incident': <String, Object?>{
      'state': state.profile.health == ServerHealth.healthy
          ? 'NORMAL'
          : 'ACTIVE',
      'open': state.profile.health == ServerHealth.healthy
          ? 0
          : (events.length / 4).ceil(),
    },
    'pairing': token.toJson(),
  };
}

/// `GET /api/v1/network` on the fake proxy: every other server of the fleet
/// with its live readings under `/api/v1/network/servers/<slug>`, and one server without
/// React that is not reachable.
Map<String, Object?> _network(
  _FakeServer proxy,
  FakeToken token,
  Map<String, _FakeServer> servers,
  DateTime now,
) {
  double? value(_FakeServer state, String id) {
    for (final Map<String, Object?> sampler in FakeFixtures.metricData(
      state.profile,
      now,
    )) {
      if (sampler['id'] == id) return (sampler['value'] as num).toDouble();
    }
    return null;
  }

  final List<Map<String, Object?>> listed = <Map<String, Object?>>[];
  for (final _FakeServer state in servers.values) {
    if (state.proxy != proxy) continue;
    final Map<String, Object?> summary = _summary(state, token, now);
    final double? used = value(state, 'memory-used');
    final double? free = value(state, 'memory-free');
    listed.add(<String, Object?>{
      'name': state.profile.slug,
      'address': '127.0.0.1:${25566 + state.profile.index}',
      'status': state.down ? 'offline' : 'online',
      'players': state.down ? 0 : summary['players'] ?? 0,
      'pingMs': state.down ? null : 2 + state.profile.index,
      'react': true,
      'tps': state.down ? null : summary['tps'],
      'mspt': state.down ? null : summary['tickMs'],
      'memoryUsedBytes': state.down || used == null ? null : used.round(),
      'memoryMaxBytes': state.down || used == null || free == null
          ? null
          : (used + free).round(),
      'platform': 'bukkit',
      'loader': state.profile.brand,
      'version': '${state.profile.brand} 26.3',
      'lastSeenMs': now.millisecondsSinceEpoch,
      'basePath': '/api/v1/network/servers/${state.profile.slug}',
    });
  }
  listed.add(<String, Object?>{
    'name': 'legacy',
    'address': '127.0.0.1:25599',
    'status': 'offline',
    'players': 0,
    'pingMs': null,
    'react': false,
    'basePath': '/api/v1/network/servers/legacy',
  });
  final int online = listed
      .where((Map<String, Object?> s) => s['status'] == 'online')
      .length;
  int players = 0;
  for (final Map<String, Object?> server in listed) {
    players += (server['players'] as num? ?? 0).toInt();
  }
  return <String, Object?>{
    'proxy': <String, Object?>{
      'name': proxy.profile.label,
      'kind': 'Velocity',
      'version': '3.4.0',
      'players': players,
      'servers': listed.length,
      'online': online,
      'react': listed.length - 1,
    },
    'servers': listed,
  };
}
