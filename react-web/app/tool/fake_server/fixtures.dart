import 'dart:math' as math;

import 'metric_fixtures.dart';
import 'plugin_source.dart';
import 'server_profile.dart';

/// The plugin's `HistoryTier` intervals.
const List<int> historyTiersMs = <int>[1000, 10000, 60000, 900000, 3600000];

abstract final class FakeFixtures {
  static const List<String> worldNames = <String>[
    'world',
    'world_nether',
    'world_the_end',
    'resources',
    'spawn',
  ];

  static Map<String, Object?> identity(FakeServerProfile profile) =>
      <String, Object?>{
        'serverName': profile.label,
        'folia': profile.folia,
        'serverId': profile.fingerprint,
      };

  static Map<String, Object?> capabilities(FakeServerProfile profile) =>
      <String, Object?>{
        'protocolVersion': 3,
        'serverFingerprint': profile.fingerprint,
        'serverName': profile.label,
        'relayAvailable': false,
      };

  static const List<String> _firstNames = <String>[
    'Alex', 'Morgan', 'Riley', 'Jordan', 'Casey', 'Quinn', 'Avery', 'Rowan', //
    'Skyler', 'Harper', 'Emery', 'Finley', 'Sage', 'Reese', 'Dakota', 'Ellis',
  ];
  static const List<String> _suffixes = <String>[
    'Builds', 'Miner', 'TheBold', '_mc', 'Craft', 'Smith', 'Fox', 'Pvp', //
    '', 'Redstone', 'Farmer', 'Wolf', '2009', 'xX', 'Scout', 'Arrow',
  ];

  static List<Map<String, Object?>> players(
    FakeServerProfile profile,
  ) => List<Map<String, Object?>>.generate(profile.playerCount, (int index) {
    final int n = profile.index * 1000 + index;
    final String hex = (n * 2654435761 % 0xffffffff)
        .toRadixString(16)
        .padLeft(8, '0');
    return <String, Object?>{
      'id':
          '$hex-${(4000 + index).toRadixString(16).padLeft(4, '0')}-4${(n % 4096).toRadixString(16).padLeft(3, '0')}-8${(index * 37 % 4096).toRadixString(16).padLeft(3, '0')}-${(n * 97 + 4096).toRadixString(16).padLeft(12, '0')}',
      'name':
          '${_firstNames[n % _firstNames.length]}${_suffixes[(n ~/ _firstNames.length + index) % _suffixes.length]}',
    };
  });

  /// One live snapshot. Values drift with [now] so charts move between
  /// frames, as a real server's do.
  static Map<String, Object?> metrics(
    FakeServerProfile profile, {
    required int sequence,
    required DateTime now,
  }) => <String, Object?>{
    'data': <String, Object?>{
      'sequence': sequence,
      'capturedAtMs': now.millisecondsSinceEpoch,
      'samplers': metricData(profile, now),
    },
  };

  static List<Map<String, Object?>> metricData(
    FakeServerProfile profile,
    DateTime now,
  ) {
    return metricFixtures.map((MetricFixture fixture) {
      final double level = fixture.id == 'players'
          ? profile.playerCount.toDouble()
          : profile.folia && kFoliaZero.contains(fixture.id)
          ? 0
          : sample(profile, fixture, now.millisecondsSinceEpoch);
      final double value = wireValue(fixture, level);
      return <String, Object?>{
        'id': fixture.id,
        'name': displayName(fixture.id),
        'suffix': wireSuffix(fixture, value),
        'value': value,
        'display': _display(fixture, value),
        'available': true,
      };
    }).toList();
  }

  /// [level] as the plugin sends it: sizes in bytes.
  static double wireValue(MetricFixture fixture, double level) =>
      _isSize(fixture) ? (level * 1048576).roundToDouble() : level;

  /// The suffix the plugin sends with [value]: a size's unit is the one its
  /// figure is written in ("GB", "MB/s").
  static String wireSuffix(MetricFixture fixture, double value) {
    if (!_isSize(fixture)) return fixture.suffix;
    final String unit = _sizeSplit(value).$2;
    return fixture.suffix == kBytesPerSecond ? '$unit/s' : unit;
  }

  static bool _isSize(MetricFixture fixture) =>
      fixture.suffix == kBytes || fixture.suffix == kBytesPerSecond;

  /// The plugin's `Form.memSizeSplit(bytes, 1)`: one decimal without a
  /// trailing ".0", whole megabytes.
  static (String, String) _sizeSplit(double bytes) {
    const List<String> units = <String>['B', 'KB', 'MB', 'GB', 'TB'];
    double v = bytes;
    int power = 0;
    while (v >= 1024 && power < units.length - 1) {
      v /= 1024;
      power++;
    }
    final String text = units[power] == 'MB' || power == 0
        ? v.round().toString()
        : v.toStringAsFixed(1).replaceFirst(RegExp(r'\.0$'), '');
    return (text, units[power]);
  }

  /// The figure the plugin shows for [value]: sizes in their unit, CPU
  /// loads with their "%", counts whole, the rest with one decimal.
  static String _display(MetricFixture fixture, double value) {
    if (_isSize(fixture)) return _sizeSplit(value).$1;
    if (const <String>{'CPU', 'pCPU', 'xCPU'}.contains(fixture.suffix)) {
      return '${value.round()}%';
    }
    return _displayValue(value, count: _isCount(fixture));
  }

  /// The waves a sampler drifts with: (amplitude, period in seconds): a
  /// day, a couple of hours, a few minutes and a short ripple.
  static const List<(double, double)> _waves = <(double, double)>[
    (0.08, 86400),
    (0.05, 7200),
    (0.03, 300),
    (0.015, 20),
  ];

  /// The value of [fixture] at [timestampMs], the same for the same instant.
  /// Averaged over [windowMs], waves shorter than four windows drop out, as
  /// they do in a real server's rolled-up history.
  static double sample(
    FakeServerProfile profile,
    MetricFixture fixture,
    int timestampMs, {
    int windowMs = 1000,
  }) {
    final double base = profile.level(fixture.alpha, fixture.beta);
    final int seed = fixture.id.codeUnits.fold(
      profile.index * 131,
      (int sum, int unit) => (sum * 31 + unit) & 0x7fffffff,
    );
    final double t = timestampMs / 1000.0;
    double wave = 0;
    for (int index = 0; index < _waves.length; index++) {
      final (double amplitude, double period) = _waves[index];
      if (period * 1000 < windowMs * 4) continue;
      wave +=
          amplitude * math.sin(2 * math.pi * t / period + (seed >> index) % 13);
    }
    return (base * (1.0 + wave)).clamp(0.0, fixture.max).toDouble();
  }

  /// The share of [fixture]'s level that moves inside one [windowMs] bucket.
  static double _spread(int windowMs) => _waves
      .where(((double, double) wave) => wave.$2 * 1000 < windowMs * 4)
      .fold(0.0, (double sum, (double, double) wave) => sum + wave.$1);

  static List<Map<String, Object?>> metricHistoryCatalog(DateTime now) {
    final int nowMs = now.millisecondsSinceEpoch;
    return metricFixtures.map((MetricFixture fixture) {
      return <String, Object?>{
        'id': fixture.id,
        'name': displayName(fixture.id),
        'suffix': wireSuffix(fixture, wireValue(fixture, fixture.alpha)),
        'firstTimestampMs': nowMs - const Duration(days: 30).inMilliseconds,
        'lastTimestampMs': nowMs,
        'active': true,
      };
    }).toList();
  }

  /// The plugin's `HistoryQueryEngine.selectResolution` for a viewport.
  static int resolutionFor(int fromMs, int toMs, int maxPoints) {
    final int range = math.max(1, toMs - fromMs);
    final int required = (range + maxPoints - 1) ~/ math.max(1, maxPoints);
    for (final int tier in historyTiersMs) {
      if (required <= tier) return tier;
    }
    return (required + 3599999) ~/ 3600000 * 3600000;
  }

  /// One page of history for [ids] from [pageFromMs], at most [pagePoints]
  /// points per series; `null` when no id is known.
  static Map<String, Object?>? metricHistoryPage(
    FakeServerProfile profile, {
    required List<String> ids,
    required int requestedFromMs,
    required int requestedToMs,
    required int pageFromMs,
    required int resolutionMs,
    required int pagePoints,
    required int throughSequence,
    required int throughMs,
    required String? Function(int pageToMs) nextCursor,
  }) {
    final List<MetricFixture> known = <MetricFixture>[
      for (final String id in ids)
        ...metricFixtures.where((MetricFixture fixture) => fixture.id == id),
    ];
    if (known.isEmpty) return null;
    final int pageToMs = math.min(
      requestedToMs,
      pageFromMs + resolutionMs * pagePoints,
    );
    final int firstBucket = (pageFromMs ~/ resolutionMs) * resolutionMs;
    return <String, Object?>{
      'requestedFromMs': requestedFromMs,
      'requestedToMs': requestedToMs,
      'pageFromMs': pageFromMs,
      'pageToMs': pageToMs,
      'actualResolutionMs': resolutionMs,
      'throughSequence': throughSequence,
      'throughMs': throughMs,
      'nextCursor': pageToMs >= requestedToMs ? null : nextCursor(pageToMs),
      'series': <Map<String, Object?>>[
        for (final MetricFixture fixture in known)
          <String, Object?>{
            'id': fixture.id,
            'name': displayName(fixture.id),
            'suffix': wireSuffix(
              fixture,
              wireValue(fixture, profile.level(fixture.alpha, fixture.beta)),
            ),
            'points': <List<num>>[
              for (
                int bucket = firstBucket;
                bucket < pageToMs;
                bucket += resolutionMs
              )
                if (bucket >= pageFromMs)
                  _point(profile, fixture, bucket, resolutionMs),
            ],
          },
      ],
    };
  }

  /// The samplers the plugin keeps chart ranges for, in its order.
  static const List<String> chartSamplerIds = <String>[
    'tick-time',
    'tick-ms-p50',
    'tick-ms-p95',
    'tick-ms-p99',
    'memory-used',
    'memory-free',
    'memory-used-after-gc',
    'disk-read-rate',
    'disk-write-rate',
    'network-receive-rate',
    'network-send-rate',
    'react-async-tick-time',
    'react-sync-tick-time',
  ];

  /// The plugin's chart ranges: id to bucket length; 360 buckets each.
  static const Map<String, int> chartRangeStepsMs = <String, int>{
    '1h': 10000,
    '6h': 60000,
    '24h': 240000,
  };

  /// `GET /metrics/range`: 360 bucket averages of each kept sampler that
  /// has a fixture, ending at the last closed bucket; null for an unknown
  /// range.
  static Map<String, Object?>? metricRange(
    FakeServerProfile profile, {
    required String range,
    required List<String>? ids,
    required int nowMs,
  }) {
    final int? step = chartRangeStepsMs[range];
    if (step == null) return null;
    final int toMs = nowMs ~/ step * step;
    final int fromMs = toMs - 360 * step;
    final List<String> wanted = <String>[
      for (final String id in ids ?? chartSamplerIds)
        if (chartSamplerIds.contains(id)) id,
    ];
    return <String, Object?>{
      'range': range,
      'stepMs': step,
      'fromMs': fromMs,
      'toMs': toMs,
      'series': <Map<String, Object?>>[
        for (final String id in wanted)
          for (final MetricFixture fixture in metricFixtures.where(
            (MetricFixture fixture) => fixture.id == id,
          ))
            <String, Object?>{
              'id': id,
              'values': <double>[
                for (int bucket = fromMs; bucket < toMs; bucket += step)
                  wireValue(
                    fixture,
                    _round(
                      sample(
                        profile,
                        fixture,
                        bucket + step ~/ 2,
                        windowMs: step,
                      ),
                    ),
                  ),
              ],
            },
      ],
    };
  }

  static List<num> _point(
    FakeServerProfile profile,
    MetricFixture fixture,
    int bucket,
    int resolutionMs,
  ) {
    final double average = sample(
      profile,
      fixture,
      bucket + resolutionMs ~/ 2,
      windowMs: resolutionMs,
    );
    final double spread =
        _spread(resolutionMs) * profile.level(fixture.alpha, fixture.beta);
    final double last = sample(profile, fixture, bucket + resolutionMs - 1);
    double wire(double level) => wireValue(fixture, _round(level));
    return <num>[
      bucket,
      wire(average),
      wire(math.max(0.0, math.min(average - spread, last))),
      wire(math.min(fixture.max, math.max(average + spread, last))),
      wire(last),
      math.max(1, resolutionMs ~/ 1000),
    ];
  }

  static double _round(double value) => (value * 1000).roundToDouble() / 1000;

  static List<Map<String, Object?>> worlds(FakeServerProfile profile) =>
      <Map<String, Object?>>[
        for (int index = 0; index < worldNames.length; index++)
          <String, Object?>{
            'key': 'minecraft:${worldNames[index]}',
            'name': worldNames[index],
            'pressureMode': switch ((profile.health, index)) {
              (ServerHealth.critical, 0) => 'PANIC',
              (ServerHealth.critical, 1) ||
              (ServerHealth.degraded, 0) => 'PRESSURE',
              _ => 'NORMAL',
            },
            'budgetMs': <double>[32.0, 18.0, 12.0, 14.0, 8.0][index],
            'panicMs': <double>[48.0, 30.0, 22.0, 24.0, 16.0][index],
            'releaseMs': <double>[28.0, 15.0, 10.0, 12.0, 6.0][index],
          },
      ];

  static Map<String, Object?> _param(
    String key,
    String label,
    String type, {
    bool required = true,
    Object? defaultValue,
    List<String> options = const <String>[],
  }) => <String, Object?>{
    'key': key,
    'label': label,
    'type': type,
    'required': required,
    'default': defaultValue,
    'options': options,
  };

  /// The plugin's action catalog (`content/action`).
  static List<Map<String, Object?>> actions() => <Map<String, Object?>>[
    <String, Object?>{
      'id': 'action-incident-playbook',
      'name': 'Incident Playbook',
      'description': 'Runs relevant incident mitigations one at a time, observes pressure between actions, and completes after their terminal outcomes.',
      'destructive': false,
      'params': <Map<String, Object?>>[],
    },
    <String, Object?>{
      'id': 'action-prewarm-critical-chunks',
      'name': 'Prewarm Critical Chunks',
      'description': 'Loads the chunks around spawn and busy players ahead of a join wave.',
      'destructive': false,
      'params': <Map<String, Object?>>[
        _param(
          'world',
          'World',
          'enum',
          defaultValue: 'world',
          options: worldNames,
        ),
        _param('radius', 'Radius', 'int', defaultValue: 8),
      ],
    },
    <String, Object?>{
      'id': 'action-quarantine-hot-chunks',
      'name': 'Quarantine Hot Chunks',
      'description':
          'Freezes ticking in the costliest chunks until they cool down.',
      'destructive': true,
      'params': <Map<String, Object?>>[
        _param(
          'world',
          'World',
          'enum',
          defaultValue: 'world',
          options: worldNames,
        ),
        _param('limit', 'Chunks', 'int', defaultValue: 16),
      ],
    },
    <String, Object?>{
      'id': 'action-trim-entities-by-age-priority',
      'name': 'Trim Entities By Age',
      'description': 'Removes the oldest low-value entities first until the target count is met.',
      'destructive': true,
      'params': <Map<String, Object?>>[
        _param(
          'world',
          'World',
          'enum',
          defaultValue: 'world',
          options: worldNames,
        ),
        _param('target', 'Target count', 'int', defaultValue: 4000),
      ],
    },
    <String, Object?>{
      'id': 'action-hopper-network-normalize',
      'name': 'Normalize Hopper Networks',
      'description':
          'Rebuilds hopper indexes and resets stalled transfer chains.',
      'destructive': false,
      'params': <Map<String, Object?>>[],
    },
    <String, Object?>{
      'id': 'capture-profile',
      'name': 'Capture Profile',
      'description': 'Captures an on-demand local JDK Flight Recorder profile with execution, allocation, and GC events. Retains three captures; never uploads recordings.',
      'destructive': false,
      'params': <Map<String, Object?>>[
        _param('seconds', 'Duration', 'int', defaultValue: 30),
      ],
    },
    <String, Object?>{
      'id': 'collect-garbage',
      'name': 'Collect Garbage',
      'description': 'Queues a controlled garbage collection request.',
      'destructive': false,
      'params': <Map<String, Object?>>[],
    },
    <String, Object?>{
      'id': 'purge-chunks',
      'name': 'Purge Chunks',
      'description':
          'Unloads idle chunks with no players or force-load tickets.',
      'destructive': true,
      'params': <Map<String, Object?>>[
        _param(
          'world',
          'World',
          'enum',
          defaultValue: 'world',
          options: worldNames,
        ),
      ],
    },
    <String, Object?>{
      'id': 'purge-entities',
      'name': 'Purge Entities',
      'description': 'Removes eligible entities in a bounded radius.',
      'destructive': true,
      'params': <Map<String, Object?>>[
        _param('radius', 'Radius', 'int', defaultValue: 64),
        _param(
          'type',
          'Entity type',
          'string',
          required: false,
          defaultValue: '',
        ),
      ],
    },
  ];

  static const List<String> _logTemplates = <String>[
    '[INFO] {player} joined the game',
    '[INFO] {player} left the game',
    '[INFO] Saving chunks for level \'ServerLevel[{world}]\'/minecraft:{world}',
    '[INFO] ThreadedAnvilChunkStorage ({world}): All chunks are saved',
    '[INFO] [React] Metrics sampler published {samplers} values in 1.8 ms',
    '[INFO] [React] Feature mob-stacking merged 14 entities near {x}, {z}',
    '[INFO] {player} issued server command: /home base',
    '[INFO] [Adapt] Saved 40 player profiles',
    '[INFO] [Iris] Generated 64 chunks in {world} (12.4 chunks/s)',
    '[WARN] Can\'t keep up! Is the server overloaded? Running 2051ms or 41 ticks behind',
    '[INFO] [React] Lazy gravity skipped 312 falling-block ticks',
    '[WARN] [React] Redstone clock at {x}, {z} throttled to 4 Hz',
    '[INFO] <{player}> anyone want to trade diamonds?',
    '[INFO] [Wormholes] Portal frame "spawn-gate" rendered for 6 players',
  ];

  /// Log line [n] of [profile], the same text for the same number.
  static String logLine(FakeServerProfile profile, int n, DateTime at) {
    final List<String> pool = <String>[
      for (final String line in _logTemplates)
        if (profile.isStressed || !line.startsWith('[WARN]')) line,
    ];
    final String template =
        pool[(n * 5 + n ~/ 7 + profile.index) % pool.length];
    final String time =
        '${at.hour.toString().padLeft(2, '0')}:${at.minute.toString().padLeft(2, '0')}:${at.second.toString().padLeft(2, '0')}';
    final Map<String, Object?> player = players(
      profile,
    )[(n * 13) % profile.playerCount];
    final String body = template
        .replaceAll('{player}', player['name'] as String)
        .replaceAll('{world}', worldNames[n % 3])
        .replaceAll('{samplers}', '${metricFixtures.length}')
        .replaceAll('{x}', '${(n * 37) % 4000 - 2000}')
        .replaceAll('{z}', '${(n * 53) % 4000 - 2000}');
    final int close = body.indexOf('] ');
    return '[$time ${body.substring(1, close)}]: ${body.substring(close + 2)}';
  }

  /// The [count] lines a server has logged up to [now], oldest first, one
  /// every two seconds.
  static List<String> logBacklog(
    FakeServerProfile profile,
    DateTime now,
    int count,
  ) => <String>[
    for (int n = 0; n < count; n++)
      logLine(profile, n, now.subtract(Duration(seconds: (count - n) * 2))),
  ];

  /// A copy of the plugin's controls for [profile]: map and overlay
  /// features off (they cost a map item each), incident mode on only where
  /// the server is under pressure, the rest on.
  static List<Map<String, Object?>> controls(
    FakeServerProfile profile,
    List<Map<String, Object?>> source,
  ) => <Map<String, Object?>>[
    for (final Map<String, Object?> control in source)
      <String, Object?>{
        ...control,
        'enabled': switch (control['id'] as String) {
          final String id when id.contains('incident-mode') =>
            profile.isStressed,
          final String id
              when PluginControlSource.categoryFor(id) == 'Diagnostics' =>
            profile.index.isEven,
          _ => true,
        },
        'knobs': <Map<String, Object?>>[
          for (final Object? knob in control['knobs'] as List<Object?>)
            Map<String, Object?>.of(knob as Map<String, Object?>),
        ],
      },
  ];

  /// Whether a sampler counts things (players, jobs, chunks): the plugin
  /// shows those as whole numbers. Their suffix is a tag, not a unit.
  static bool _isCount(MetricFixture fixture) =>
      const <String>{
        '',
        'PLR',
        'ENT',
        'CHK',
        'AI',
        'LISTENERS',
        'JOBS',
        'BACKLOG',
        'chunks',
        'events',
        'plugins',
      }.contains(fixture.suffix) &&
      fixture.id != 'incident-score' &&
      !fixture.id.contains('per-tick');

  static String _displayValue(double value, {bool count = false}) {
    if (count || value.abs() >= 100.0 || value == value.roundToDouble()) {
      return value.round().toString();
    }
    return value.toStringAsFixed(1);
  }

  static String displayName(String id) {
    const Map<String, String> specialWords = <String, String>{
      'ai': 'AI',
      'gc': 'GC',
      'io': 'IO',
      'iris': 'Iris',
      'jvm': 'JVM',
      'mb': 'MB',
      'ms': 'MS',
      'p50': 'P50',
      'p95': 'P95',
      'p99': 'P99',
      'pdc': 'PDC',
      'react': 'React',
      'tps': 'TPS',
      'wormholes': 'Wormholes',
      'adapt': 'Adapt',
    };
    return id
        .split('-')
        .map((String word) {
          final String? special = specialWords[word];
          if (special != null) return special;
          return '${word[0].toUpperCase()}${word.substring(1)}';
        })
        .join(' ');
  }
}
