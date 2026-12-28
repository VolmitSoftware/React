import 'fixtures.dart';
import 'server_profile.dart';

/// The incidents of a fake server.
abstract final class IncidentFixtures {
  static Map<String, Object?> _contributor(
    String id,
    String label,
    double weight,
    double value,
    String display,
    double pressure,
    double minimum,
    double maximum,
  ) => <String, Object?>{
    'id': id,
    'label': label,
    'available': true,
    'weight': weight,
    'value': value,
    'display': display,
    'pressure': pressure,
    'scorePoints': pressure * weight * 100,
    'minimum': minimum,
    'maximum': maximum,
  };

  static const List<(String, String, String, String, String)> _incidentKinds =
      <(String, String, String, String, String)>[
        (
          'SERVER_PRESSURE',
          'incident-mode',
          'Incident mode engaged',
          'Runtime rate guardrails are active.',
          'Scheduler backlog and tick latency crossed their thresholds.',
        ),
        (
          'TICK_SPIKE',
          'tick-spike-origin-replay-map',
          'Tick spike',
          'One tick took over 250 ms.',
          'Entity AI in a crowded farm ran long.',
        ),
        (
          'REDSTONE_CIRCUIT',
          'circuit-manager',
          'Redstone clock throttled',
          'A fast clock was slowed to the configured rate.',
          'A circuit toggled more than 40 times a second.',
        ),
        (
          'TRINITY_PRESSURE',
          'feature-trinity-incident-mode',
          'Memory, CPU and tick pressure',
          'All three pressure signals were high at once.',
          'Garbage collection pauses grew while tick time rose.',
        ),
        (
          'ENTITY_SURGE',
          'spawn-burst-limiter',
          'Spawn burst limited',
          'Mob spawns were capped for 30 seconds.',
          'A spawner farm released over 200 mobs in a minute.',
        ),
        (
          'CHUNK_LOAD_STORM',
          'chunk-load-gen-cost-map',
          'Chunk load storm',
          'New chunk generation was paced.',
          'Several players flew into ungenerated terrain.',
        ),
      ];

  /// The incident score, its contributors and the recent incident events:
  /// 3 on a healthy server, 7 on a degraded one, 12 on a critical one.
  static Map<String, Object?> incidents(
    FakeServerProfile profile,
    DateTime now,
  ) {
    final int nowMs = now.millisecondsSinceEpoch;
    final int count = switch (profile.health) {
      ServerHealth.healthy => 3,
      ServerHealth.degraded => 7,
      ServerHealth.critical => 12,
    };
    final double score = profile.level(22.0, 72.0);
    return <String, Object?>{
      'score': score,
      'scoreAvailable': true,
      'sampledAtMs': nowMs,
      'state': switch (profile.health) {
        ServerHealth.healthy => 'NORMAL',
        ServerHealth.degraded => 'ELEVATED',
        ServerHealth.critical => 'CRITICAL',
      },
      'contributors': <Map<String, Object?>>[
        _contributor(
          'scheduler-backlog',
          'Scheduler backlog',
          0.12,
          profile.level(6, 127),
          '${profile.level(6, 127).round()} jobs',
          profile.level(0, 0.84),
          10,
          300,
        ),
        _contributor(
          'tick-ms-p95',
          'World tick time',
          0.30,
          profile.level(18.6, 42.8),
          '${profile.level(18.6, 42.8).toStringAsFixed(1)} ms',
          profile.level(0, 0.72),
          50,
          150,
        ),
        _contributor(
          'gc-time-percent',
          'Memory pressure',
          0.10,
          profile.level(3.1, 18.7),
          '${profile.level(3.1, 18.7).toStringAsFixed(1)}%',
          profile.level(0, 0.61),
          2,
          25,
        ),
        _contributor(
          'entity-ai-active-count',
          'Active entity AI',
          0.18,
          profile.level(734, 3184),
          '${profile.level(734, 3184).round()}',
          profile.level(0.05, 0.66),
          1500,
          6000,
        ),
        _contributor(
          'player-ping-p95',
          'Player ping',
          0.08,
          profile.level(47, 238),
          '${profile.level(47, 238).round()} ms',
          profile.level(0, 0.48),
          150,
          400,
        ),
        _contributor(
          'chunks-generated',
          'Chunk generation',
          0.12,
          profile.level(12, 48),
          '${profile.level(12, 48).round()}/min',
          profile.level(0, 0.40),
          30,
          120,
        ),
      ],
      'incidents': <Map<String, Object?>>[
        for (int index = 0; index < count; index++)
          _incident(profile, index, nowMs - index * 7 * 60 * 1000 - 45000),
      ],
    };
  }

  static Map<String, Object?> _incident(
    FakeServerProfile profile,
    int index,
    int occurredAtMs,
  ) {
    final (
      String kind,
      String source,
      String title,
      String summary,
      String cause,
    ) = _incidentKinds[(index + profile.index) % _incidentKinds.length];
    final bool open =
        profile.isStressed && index < (profile.isCritical ? 3 : 1);
    // The older one of two is how it began.
    final bool ended = !open && index.isEven;
    final String severity = open
        ? (profile.isCritical && index == 0 ? 'CRITICAL' : 'WARNING')
        : (index.isEven ? 'INFO' : 'WARNING');
    final String world = FakeFixtures.worldNames[index % 3];
    return <String, Object?>{
      'id': '${profile.slug}-event-$index',
      'incidentId': '${profile.slug}-incident-${index ~/ 2}',
      'kind': kind,
      'phase': ended ? 'RESOLVED' : 'STARTED',
      'severity': severity,
      'occurredAtMs': occurredAtMs,
      'startedAtMs': occurredAtMs - 60000 - index * 15000,
      'source': source,
      'title': ended ? '$title resolved' : title,
      'summary': summary,
      'cause': cause,
      'location': index % 3 == 2
          ? null
          : <String, Object?>{
              'worldId': 'minecraft:$world',
              'world': world,
              'x': 2368 + index * 97,
              'y': 64,
              'z': -1168 - index * 53,
            },
      'evidence': <Map<String, Object?>>[
        <String, Object?>{
          'metricId': 'tick-ms-p95',
          'label': 'World tick time',
          'available': true,
          'value': profile.level(44.8, 82.6),
          'display': '${profile.level(44.8, 82.6).toStringAsFixed(1)} ms',
          'pressure': profile.level(0.2, 0.72),
          'weight': 0.30,
          'scorePoints': profile.level(6.0, 21.6),
          'minimum': 50.0,
          'maximum': 150.0,
        },
      ],
      'actions': <Map<String, Object?>>[
        <String, Object?>{
          'id': '$source-guard',
          'label': 'Runtime rate guardrails',
          'status': open ? 'ACTIVE' : 'COMPLETED',
          'detail': open
              ? 'Excess events are limited.'
              : 'The incident window ended.',
          'occurredAtMs': occurredAtMs,
        },
      ],
      'context': <String, String>{'server': profile.label, 'world': world},
    };
  }
}
