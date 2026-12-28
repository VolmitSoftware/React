import 'dart:math' as math;

typedef SampleJson = Map<String, Object?>;

/// The readings of a sample server at any moment, past or present: the
/// recorded level of each sampler on slow waves, the same for the same
/// instant, so that a chart and the live value agree.
final class SampleMetrics {
  SampleMetrics({
    required this.samplers,
    required this.calm,
    required this.troubleSinceMs,
  });

  /// Every sampler as `GET /metrics` lists it.
  final List<SampleJson> samplers;

  /// The level of a sampler before the trouble began.
  final Map<String, double> calm;
  final int? troubleSinceMs;

  static const int _dayMs = 86400000;
  static const int _troubleRiseMs = 240000;

  /// How much a level moves, and the period in seconds.
  static const List<(double, double)> _waves = <(double, double)>[
    (0.08, 86400),
    (0.05, 7200),
    (0.03, 300),
    (0.015, 20),
  ];

  static const Map<String, int> _rangeStepsMs = <String, int>{
    '1h': 10000,
    '6h': 60000,
    '24h': 240000,
  };

  static const List<int> _tiersMs = <int>[1000, 10000, 60000, 900000, 3600000];

  static const List<String> _units = <String>['B', 'KB', 'MB', 'GB', 'TB'];

  late final Map<String, SampleJson> _byId = <String, SampleJson>{
    for (final SampleJson sampler in samplers) _text(sampler, 'id'): sampler,
  };

  static String _text(SampleJson json, String key) =>
      json[key] as String? ?? '';

  static bool _isShare(SampleJson sampler) =>
      _text(sampler, 'display').endsWith('%');

  static bool _isSize(SampleJson sampler) =>
      _units.contains(_text(sampler, 'suffix').split('/').first);

  /// The available samplers as the compact form lists them.
  List<SampleJson> frame(DateTime now) => <SampleJson>[
    for (final SampleJson sampler in samplers)
      if (sampler['available'] != false) _reading(sampler, now),
  ];

  SampleJson _reading(SampleJson sampler, DateTime now) {
    final String display = _text(sampler, 'display');
    double value = valueAt(_text(sampler, 'id'), now.millisecondsSinceEpoch);
    String suffix = _text(sampler, 'suffix');
    final String text;
    if (_isSize(sampler)) {
      value = value.roundToDouble();
      final (String figure, String unit) = _size(value);
      text = figure;
      suffix = suffix.endsWith('/s') ? '$unit/s' : unit;
    } else if (_isShare(sampler)) {
      text = '${value.round()}%';
    } else if (display.contains('.')) {
      text = value.toStringAsFixed(1);
    } else {
      value = value.roundToDouble();
      text = value.round().toString();
    }
    return <String, Object?>{
      'id': sampler['id'],
      'name': sampler['name'],
      'suffix': suffix,
      'value': value,
      'display': text,
    };
  }

  static (String, String) _size(double bytes) {
    double value = bytes;
    int power = 0;
    while (value >= 1024 && power < _units.length - 1) {
      value /= 1024;
      power++;
    }
    final String text = power == 0 || _units[power] == 'MB'
        ? value.round().toString()
        : value.toStringAsFixed(1).replaceFirst(RegExp(r'\.0$'), '');
    return (text, _units[power]);
  }

  double _level(String id, int ms) {
    final double level = (_byId[id]?['value'] as num? ?? 0).toDouble();
    final int? since = troubleSinceMs;
    final double before = calm[id] ?? level;
    if (since == null || ms >= since + _troubleRiseMs) return level;
    if (ms <= since) return before;
    return before + (level - before) * (ms - since) / _troubleRiseMs;
  }

  /// The value at [ms], averaged over [windowMs]: waves shorter than four
  /// windows drop out, as they do in a real server's stored history.
  double valueAt(String id, int ms, {int windowMs = 1000}) {
    final double level = _level(id, ms);
    double wave() => _wave(id, ms, windowMs);
    // The three readings of the heap tell the same share of its size.
    double filled() =>
        valueAt(_heapShare, ms, windowMs: windowMs) / 100 * _heapSize;
    switch (id) {
      // Nobody joins or leaves: the list of players and the count of a proxy
      // are as they were recorded. A heap keeps its size.
      case 'players' || 'jvm-heap-max':
        return level;
      // A server that keeps up stays at 20 ticks, only one in trouble moves.
      case 'ticks-per-second':
        return level + (20 - level) * wave() / 2;
      // It is the sum of what the list of causes tells, which stands still.
      case 'incident-score':
        return level * (1 + wave() / 8);
      case _heapShare:
        return level + math.min(level, 100 - level) * wave();
      case 'memory-used' when _heapSize > 0:
        return filled();
      case 'memory-free' when _heapSize > 0:
        return _heapSize - filled();
      case 'memory-used-after-gc' when _heapSize > 0:
        return filled() * .86;
    }
    final double value = math.max(0, level * (1 + wave()));
    final SampleJson? sampler = _byId[id];
    return sampler != null && _isShare(sampler) ? math.min(value, 100) : value;
  }

  static const String _heapShare = 'jvm-heap-utilization';

  /// 0 for a server that does not tell it.
  late final double _heapSize = _byId.containsKey(_heapShare)
      ? (_byId['jvm-heap-max']?['value'] as num? ?? 0).toDouble()
      : 0;

  static double _wave(String id, int ms, int windowMs) {
    final int seed = id.codeUnits.fold(
      7,
      (int sum, int unit) => (sum * 31 + unit) & 0x3fffffff,
    );
    double wave = 0;
    for (final (int index, (double size, double period)) in _waves.indexed) {
      if (period * 1000 < windowMs * 4) continue;
      wave +=
          size *
          math.sin(2 * math.pi * ms / 1000 / period + (seed >> index) % 13);
    }
    return wave;
  }

  List<SampleJson> catalog(DateTime now) => <SampleJson>[
    for (final SampleJson sampler in samplers)
      <String, Object?>{
        'id': sampler['id'],
        'name': sampler['name'],
        'suffix': sampler['suffix'],
        'firstTimestampMs': now.millisecondsSinceEpoch - 30 * _dayMs,
        'lastTimestampMs': now.millisecondsSinceEpoch,
        'active': true,
        'available': sampler['available'] != false,
        'unavailableReason': sampler['unavailableReason'],
      },
  ];

  /// The body of `metrics/range`, null for a range without buckets.
  SampleJson? range(String range, List<String> ids, DateTime now) {
    final int? step = _rangeStepsMs[range];
    if (step == null) return null;
    final int to = now.millisecondsSinceEpoch ~/ step * step;
    final int from = to - 360 * step;
    return <String, Object?>{
      'range': range,
      'stepMs': step,
      'fromMs': from,
      'toMs': to,
      'series': <SampleJson>[
        for (final String id in ids)
          // What a plugin that is gone has told stays stored.
          if (_byId[id]?['value'] != null)
            <String, Object?>{
              'id': id,
              'values': <double>[
                for (int at = from; at < to; at += step)
                  _rounded(valueAt(id, at + step ~/ 2, windowMs: step)),
              ],
            },
      ],
    };
  }

  /// One page of `metrics/history`, null when no id is known. The cursor
  /// holds the query and the start of the next page.
  SampleJson? history(Map<String, String> query, DateTime now, int sequence) {
    final List<String> parts = (query['cursor'] ?? '').split('~');
    final bool next = parts.length == 6;
    int number(int part, String key, int otherwise) =>
        int.tryParse(next ? parts[part] : query[key] ?? '') ?? otherwise;
    final int from = number(0, 'from', 0);
    final int to = number(1, 'to', 0);
    final int points = number(2, 'pageSize', 256).clamp(1, 1200);
    final int step = next
        ? int.parse(parts[3])
        : _stepFor(to - from, number(2, 'maxPoints', 1200));
    final int pageFrom = next ? int.parse(parts[4]) : from;
    final String ids = next ? parts[5] : query['ids'] ?? '';
    final int pageTo = math.min(to, pageFrom + step * points);
    final List<SampleJson> series = <SampleJson>[
      for (final String id in ids.split(','))
        if (_byId[id] case final SampleJson sampler?)
          <String, Object?>{
            'id': id,
            'name': sampler['name'],
            'suffix': sampler['suffix'],
            'points': <List<num>>[
              if (sampler['value'] != null)
                for (int at = pageFrom ~/ step * step; at < pageTo; at += step)
                  if (at >= pageFrom && at <= now.millisecondsSinceEpoch)
                    _point(id, at, step),
            ],
          },
    ];
    if (series.isEmpty || to <= from) return null;
    return <String, Object?>{
      'requestedFromMs': from,
      'requestedToMs': to,
      'pageFromMs': pageFrom,
      'pageToMs': pageTo,
      'actualResolutionMs': step,
      'throughSequence': sequence,
      'throughMs': now.millisecondsSinceEpoch,
      'nextCursor': pageTo >= to
          ? null
          : <Object>[from, to, points, step, pageTo, ids].join('~'),
      'series': series,
    };
  }

  static int _stepFor(int span, int maxPoints) {
    final int needed = (span / math.max(1, maxPoints)).ceil();
    for (final int tier in _tiersMs) {
      if (needed <= tier) return tier;
    }
    return (needed / _tiersMs.last).ceil() * _tiersMs.last;
  }

  List<num> _point(String id, int at, int step) {
    final double average = valueAt(id, at + step ~/ 2, windowMs: step);
    final double last = valueAt(id, at + step - 1);
    double share = 0;
    for (final (double size, double period) in _waves) {
      if (period * 1000 < step * 4) share += size;
    }
    final double spread = average * share;
    return <num>[
      at,
      _rounded(average),
      _rounded(math.max(0, math.min(average - spread, last))),
      _rounded(math.max(average + spread, last)),
      _rounded(last),
      math.max(1, step ~/ 1000),
    ];
  }

  static double _rounded(double value) => (value * 1000).roundToDouble() / 1000;
}
