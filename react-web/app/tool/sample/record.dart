import 'dart:math' as math;

import 'package:clock/clock.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;

import '../fake_server/fixtures.dart';
import '../fake_server/host_fixtures.dart';
import '../fake_server/incident_fixtures.dart';
import '../fake_server/metric_fixtures.dart';
import '../fake_server/plugin_source.dart';
import '../fake_server/profiler_fixtures.dart';
import '../fake_server/server_profile.dart';
import '../fake_server/snapshot_fixtures.dart';

/// One server as `SampleServer` answers for it, made from the fixtures of the
/// fake server as they stand at [at].
SampleJson recordServer(
  FakeServerProfile profile, {
  required DateTime at,
  required PluginControlSource controls,
  String role = 'admin',
  Duration trouble = const Duration(minutes: 38),
  String? ended,
}) => withClock(Clock.fixed(at), () {
  final FakeServerProfile calm = FakeServerProfile(
    profile.index,
    playerCount: profile.playerCount,
    health: ServerHealth.healthy,
    brand: profile.brand,
  );
  final int atMs = at.millisecondsSinceEpoch;
  final FakeProfiler profiler = FakeProfiler(profile)
    ..apply(const <String, Object?>{
      'action': 'start',
      'maxSeconds': 3600,
    }, at.subtract(const Duration(minutes: 6)));
  return <String, Object?>{
    'builtAt': atMs,
    'token': sampleToken(profile),
    'ended': ?ended,
    if (profile.isStressed) 'troubleSinceMs': atMs - trouble.inMilliseconds,
    'rangeIds': FakeFixtures.chartSamplerIds,
    'presets': const <String, Object?>{
      'off': <String, Object?>{'incident-mode-enabled': false},
      'light': <String, Object?>{
        'tick-budget-ms': 48.0,
        'incident-mode-enabled': true,
      },
      'balanced': <String, Object?>{
        'tick-budget-ms': 45.0,
        'incident-mode-enabled': true,
      },
      'high': <String, Object?>{
        'tick-budget-ms': 40.0,
        'incident-mode-enabled': true,
      },
    },
    if (profile.isStressed)
      'calm': <String, Object?>{
        for (final SampleJson sampler in _samplers(calm, at))
          sampler['id']! as String: sampler['value'],
      },
    'answers': <String, Object?>{
      'ping': FakeFixtures.capabilities(profile),
      'identity': <String, Object?>{
        ...FakeFixtures.identity(profile),
        'platform': 'bukkit',
        'loader': profile.brand,
        'ownerNoun': 'plugin',
      },
      'whoami': <String, Object?>{
        'tokenId': sampleToken(profile).split('.').first,
        'label': 'React Web',
        'role': role,
        'scopes': roleScopes[role],
        'expiresAt': null,
        'lifetimeSeconds': 604800,
      },
      'metrics': _samplers(profile, at),
      'incidents': IncidentFixtures.incidents(profile, at),
      'environment': HostFixtures.environment(profile, at),
      'owners': HostFixtures.owners(),
      'owners/cost': HostFixtures.ownerCostBreakdown(profile, at, limit: 0),
      'features': <SampleJson>[
        for (final Map<String, Object?> feature in FakeFixtures.controls(
          profile,
          controls.features,
        ))
          <String, Object?>{
            ...feature,
            // Each costs a map item, so few servers have all of them on.
            if ((feature['id']! as String).endsWith('-map')) 'enabled': false,
          },
      ],
      'tweaks': FakeFixtures.controls(profile, controls.tweaks),
      'worlds': FakeFixtures.worlds(profile),
      'players': FakeFixtures.players(profile),
      'actions': FakeFixtures.actions(),
      'config': HostFixtures.config(profile),
      'plugin-api-packs': HostFixtures.pluginApiPacks(profile),
      'heatmaps': HostFixtures.heatmapSummaries(),
      'maps': _maps(profile),
      'logs': FakeFixtures.logBacklog(profile, at, 160),
      'profiler': profiler.status(at),
      for (final (String query, bool idle) in const <(String, bool)>[
        ('', false),
        ('?idle=true', true),
      ]) ...<String, Object?>{
        'profiler/owners$query': profiler.owners(at, idle: idle),
        'profiler/hot$query': profiler.hot(at, limit: 500, idle: idle),
        'profiler/tree$query': profiler.tree(at, minPercent: 0.1, idle: idle),
        'profiler/threads$query': profiler.threadList(at, idle: idle),
      },
      'snapshots': _snapshots(profile, profiler, at),
    },
  };
});

/// The bearer of the sample pairing, the same on every run.
String sampleToken(FakeServerProfile profile) =>
    'tok_${'sample${profile.slug}'.padRight(16, 'x')}.${'sample' * 7}a';

/// The entry that a paired browser keeps for [profile].
ServerCredential sampleCredential(
  FakeServerProfile profile,
  String host, {
  String role = 'admin',
}) => ServerCredential(
  id: profile.slug,
  label: profile.label,
  host: host,
  port: 9696,
  bearer: sampleToken(profile),
  fingerprint: profile.fingerprint,
  serverKey: profile.publicKey,
  role: role,
  scopes: roleScopes[role]!,
);

/// The recorded moment is one on a wave. A server has to stay on its side of
/// the limits, or its alerts would come and go, and its ticks have to be as
/// long as their number tells.
double? _steady(FakeServerProfile profile, String id) => switch (id) {
  'ticks-per-second' => profile.level(20, 8.4),
  'tick-time' => profile.level(23.6, 96),
  'tick-ms-p50' => profile.level(22.8, 92),
  'tick-ms-p95' => profile.level(31.4, 121),
  'tick-ms-p99' => profile.level(38.2, 154),
  'gc-time-percent' => profile.level(3.1, 18.7),
  'player-ping-p95' => profile.level(47, 262),
  'jvm-heap-utilization' => profile.level(59, 84),
  'incident-score' => switch (profile.health) {
    ServerHealth.healthy => 22,
    ServerHealth.degraded => 44,
    ServerHealth.critical => 72,
  },
  _ => null,
};

List<SampleJson> _samplers(
  FakeServerProfile profile,
  DateTime at,
) => <SampleJson>[
  for (final Map<String, Object?> sampler in <Map<String, Object?>>[
    ...FakeFixtures.metricData(profile, at),
    ...HostFixtures.ownerCosts(profile, at),
  ])
    <String, Object?>{
      ...sampler,
      'value': _steady(profile, sampler['id']! as String) ?? sampler['value'],
      if (profile.folia &&
          kFoliaUnreported.contains(sampler['id'])) ...<String, Object?>{
        'available': false,
        'unavailableReason': 'source-unavailable',
      },
    },
];

List<SampleJson> _maps(FakeServerProfile profile) => <SampleJson>[
  for (final (int index, Map<String, Object?> summary)
      in HostFixtures.heatmapSummaries().indexed)
    <String, Object?>{
      ...summary,
      'world': index == 0 ? 'minecraft:world_nether' : 'minecraft:world',
      'spawnChunkX': 0,
      'spawnChunkZ': 0,
      'worldBorder': const <String, Object?>{
        'centerBlockX': 0.0,
        'centerBlockZ': 0.0,
        'sizeBlocks': 20000.0,
      },
      'spots': <SampleJson>[
        for (final (int step, (int x, int z, int spread))
            in const <(int, int, int)>[
              (148, -73, 3),
              (131, -61, 5),
              (12, 4, 9),
              (-240, 318, 6),
            ].indexed)
          <String, Object?>{
            'x': x + index * 7,
            'z': z - index * 5,
            'spread': spread,
            'score': math.max(
              12,
              (profile.isStressed ? 94 : 38) - step * (index + 2) * 6,
            ),
          },
      ],
    },
];

List<SampleJson> _snapshots(
  FakeServerProfile profile,
  FakeProfiler profiler,
  DateTime at,
) {
  final FakeSnapshots snapshots = FakeSnapshots(profile);
  final Map<String, Object?> owners = profiler.owners(at);
  final List<FakeSnapshot> taken = <FakeSnapshot>[
    snapshots.add(
      'profile',
      'Before the update',
      '${fakeCount(owners['samples']! as int)} samples · '
          '${(owners['owners']! as List<Object?>).length} owners',
      profiler.freeze(at),
      at.subtract(const Duration(days: 2, hours: 3)),
    ),
    snapshots.add(
      'heatmap',
      null,
      'Entity Pressure · minecraft:world · r8',
      HostFixtures.heatmap(profile, 'entity-pressure-heatmap')!,
      at.subtract(const Duration(hours: 5)),
    ),
    snapshots.add(
      'profile',
      null,
      '${fakeCount(owners['samples']! as int)} samples · '
          '${(owners['owners']! as List<Object?>).length} owners',
      profiler.freeze(at),
      at.subtract(const Duration(minutes: 50)),
    ),
  ];
  return <SampleJson>[
    for (final FakeSnapshot snapshot in taken) snapshot.detail,
  ];
}

/// A proxy with [members] behind it. It runs only what needs no world.
SampleJson recordProxy(
  FakeServerProfile proxy,
  List<(FakeServerProfile, {bool answers})> members, {
  required DateTime at,
  required PluginControlSource controls,
  String role = 'admin',
}) {
  final SampleJson network = recordServer(
    proxy,
    at: at,
    controls: controls,
    role: role,
  );
  final SampleJson answers = network['answers']! as SampleJson;
  final RegExp worldless = RegExp(
    '^(players|memory|gc|cpu|system|process|disk|network|ping|jvm|threads?|'
    'react|plugin|top-plugin)',
  );
  answers
    ..['metrics'] = <Object?>[
      for (final Object? sampler in answers['metrics']! as List<Object?>)
        if (worldless.hasMatch((sampler! as SampleJson)['id']! as String))
          sampler,
    ]
    ..['worlds'] = const <Object?>[]
    ..['identity'] = <String, Object?>{
      ...answers['identity']! as SampleJson,
      'platform': 'proxy',
      'loader': 'Velocity',
    }
    ..['network'] = _network(proxy, members, at: at);
  return network;
}

/// The proxy's list of the servers behind it.
SampleJson _network(
  FakeServerProfile proxy,
  List<(FakeServerProfile, {bool answers})> members, {
  required DateTime at,
}) {
  num read(FakeServerProfile profile, String id) =>
      _samplers(
            profile,
            at,
          ).firstWhere((SampleJson sampler) => sampler['id'] == id)['value']!
          as num;
  final List<SampleJson> servers = <SampleJson>[
    for (final (FakeServerProfile profile, answers: bool answers) in members)
      <String, Object?>{
        'name': profile.label,
        'address': '127.0.0.1:${25566 + profile.index}',
        'status': answers ? 'online' : 'offline',
        'players': answers ? profile.playerCount : 0,
        'pingMs': answers ? 2 + profile.index : null,
        'react': true,
        'tps': answers ? read(profile, 'ticks-per-second') : null,
        'mspt': answers ? read(profile, 'tick-time') : null,
        'memoryUsedBytes': answers ? read(profile, 'memory-used') : null,
        'memoryMaxBytes': answers ? 17179869184 : null,
        'platform': 'bukkit',
        'loader': profile.brand,
        'version': '${profile.brand} 26.3',
        'lastSeenMs':
            at.millisecondsSinceEpoch -
            (answers ? 0 : const Duration(hours: 2).inMilliseconds),
        'basePath': memberPath(profile),
      },
    <String, Object?>{
      'name': 'legacy',
      'address': '127.0.0.1:25599',
      'status': 'online',
      'players': 3,
      'pingMs': 4,
      'react': false,
      'basePath': '/api/v1/network/servers/legacy',
    },
  ];
  return <String, Object?>{
    'proxy': <String, Object?>{
      'name': proxy.label,
      'kind': 'Velocity',
      'version': '3.4.0',
      'players': servers.fold<int>(
        0,
        (int sum, SampleJson server) => sum + (server['players']! as int),
      ),
      'servers': servers.length,
      'online': servers
          .where((SampleJson server) => server['status'] == 'online')
          .length,
      'react': members.length,
    },
    'servers': servers,
  };
}

/// Where the proxy passes requests on to [profile].
String memberPath(FakeServerProfile profile) =>
    '/api/v1/network/servers/${profile.label.toLowerCase()}';
