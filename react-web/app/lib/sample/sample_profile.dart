import 'sample_metrics.dart' show SampleJson;
import 'sample_refusal.dart';

/// The profiler of a sample server: one recorded run, whose counts follow
/// the time that the profiler has been running.
final class SampleProfile {
  SampleProfile(this._answers);

  /// Holds `profiler`, its status, and each view as `profiler/<view>` and
  /// `profiler/<view>?idle=true`.
  final SampleJson _answers;

  SampleJson get _status => _answers['profiler']! as SampleJson;

  SampleJson status(int nowMs) {
    final SampleJson status = _status;
    final int? started = status['startedAt'] as int?;
    final int? stops = status['stopsAt'] as int?;
    if (status['running'] == true && started != null) {
      final int until = stops != null && stops < nowMs ? stops : nowMs;
      status['durationMs'] = until - started;
      status['samples'] = (until - started) ~/ (status['intervalMs']! as int);
      if (until == stops) {
        status
          ..['running'] = false
          ..['stopsAt'] = null;
      }
    }
    return status;
  }

  SampleJson apply(SampleJson body, int nowMs) {
    final SampleJson now = status(nowMs);
    void begin() => now
      ..['startedAt'] = nowMs
      ..['stopsAt'] = nowMs + (body['maxSeconds'] as int? ?? 600) * 1000
      ..['samples'] = 0
      ..['durationMs'] = 0;
    switch (body['action']) {
      case 'start':
        now
          ..['running'] = true
          ..['intervalMs'] = body['intervalMs'] ?? 10
          ..['threads'] = body['threads'] ?? 'server';
        begin();
      case 'stop':
        now
          ..['running'] = false
          ..['stopsAt'] = null;
      case 'reset':
        final Object? running = now['running'];
        begin();
        if (running != true) {
          now
            ..['startedAt'] = null
            ..['stopsAt'] = null;
        }
      default:
        throw const SampleRefusal(400, 'bad_request', 'Unknown action');
    }
    return now;
  }

  SampleJson view(String name, Map<String, String> query, int nowMs) {
    final String path = 'profiler/$name';
    final Object? recorded = query['idle'] == 'true'
        ? _answers['$path?idle=true'] ?? _answers[path]
        : _answers[path];
    if (recorded is! SampleJson) throw SampleRefusal.unknown(path);
    final int samples = status(nowMs)['samples'] as int? ?? 0;
    final int before =
        (_answers['profiler/owners'] as SampleJson?)?['samples'] as int? ?? 0;
    final SampleJson view =
        _scaled(recorded, before == 0 ? 1 : samples / before)! as SampleJson;
    if (samples == 0) {
      return <String, Object?>{
        for (final MapEntry<String, Object?> entry in view.entries)
          entry.key: entry.value is List<Object?>
              ? const <Object?>[]
              : entry.value,
      };
    }
    final String? owner = query['owner'];
    final String? thread = query['thread'];
    if (view['methods'] case final List<Object?> methods) {
      final Iterable<Object?> wanted = methods.where(
        (Object? row) =>
            owner == null || (row! as SampleJson)['owner'] == owner,
      );
      view['methods'] = wanted
          .take(int.tryParse(query['limit'] ?? '') ?? 50)
          .toList();
    }
    if (view['roots'] case final List<Object?> roots) {
      view['roots'] = <Object?>[
        for (final Object? root in roots)
          if (thread == null || (root! as SampleJson)['method'] == thread)
            if (owner == null)
              root
            else
              ?_leadingTo(root! as SampleJson, owner),
      ];
    }
    return view;
  }

  static const Set<String> _counts = <String>{'samples', 'self', 'total'};

  static Object? _scaled(Object? json, double by, [String key = '']) =>
      switch (json) {
        final int value when _counts.contains(key) => (value * by).round(),
        final Map<String, Object?> map => <String, Object?>{
          for (final MapEntry<String, Object?> entry in map.entries)
            entry.key: _scaled(entry.value, by, entry.key),
        },
        final List<Object?> list => <Object?>[
          for (final Object? item in list) _scaled(item, by),
        ],
        _ => json,
      };

  /// [frame] with only the frames of [owner] and what leads to them.
  static SampleJson? _leadingTo(SampleJson frame, String owner) {
    if (frame['owner'] == owner) return frame;
    final List<SampleJson> kept = <SampleJson>[
      for (final Object? child
          in frame['children'] as List<Object?>? ?? const <Object?>[])
        ?_leadingTo(child! as SampleJson, owner),
    ];
    if (kept.isEmpty) return null;
    return <String, Object?>{
      ...frame,
      'self': 0,
      'total': kept.fold<int>(
        0,
        (int sum, SampleJson child) => sum + (child['total'] as int? ?? 0),
      ),
      'children': kept,
    };
  }

  /// What a snapshot of the profiler keeps.
  SampleJson freeze(int nowMs, {required bool idle}) {
    if (status(nowMs)['samples'] == 0) {
      throw const SampleRefusal(
        409,
        'conflict',
        'The profiler has no samples yet',
      );
    }
    final Map<String, String> query = <String, String>{'idle': '$idle'};
    return <String, Object?>{
      'profiler': Map<String, Object?>.of(status(nowMs)),
      for (final String name in const <String>[
        'owners',
        'hot',
        'tree',
        'threads',
      ])
        name: view(name, query, nowMs),
    };
  }
}
