import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';

class IncidentContributor {
  final String id;
  final String label;
  final bool available;
  final double weight;
  final double value;
  final String display;
  final double pressure;
  final double scorePoints;
  final double minimum;
  final double maximum;

  const IncidentContributor({
    required this.id,
    required this.label,
    required this.available,
    required this.weight,
    required this.value,
    required this.display,
    required this.pressure,
    required this.scorePoints,
    required this.minimum,
    required this.maximum,
  });

  factory IncidentContributor.fromJson(Map<String, Object?> json) =>
      IncidentContributor(
        id: json['id'] as String? ?? '',
        label: json['label'] as String? ?? json['id'] as String? ?? '',
        available: json['available'] as bool? ?? false,
        weight: (json['weight'] as num?)?.toDouble() ?? 0,
        value: (json['value'] as num?)?.toDouble() ?? 0,
        display: json['display'] as String? ?? '',
        pressure: (json['pressure'] as num?)?.toDouble() ?? 0,
        scorePoints: (json['scorePoints'] as num?)?.toDouble() ?? 0,
        minimum: (json['minimum'] as num?)?.toDouble() ?? 0,
        maximum: (json['maximum'] as num?)?.toDouble() ?? 0,
      );

  Map<String, Object?> toJson() => <String, Object?>{
    'id': id,
    'label': label,
    'available': available,
    'weight': weight,
    'value': value,
    'display': display,
    'pressure': pressure,
    'scorePoints': scorePoints,
    'minimum': minimum,
    'maximum': maximum,
  };
}

class IncidentLocation {
  final String worldId;
  final String world;
  final int x;
  final int y;
  final int z;

  const IncidentLocation({
    required this.worldId,
    required this.world,
    required this.x,
    required this.y,
    required this.z,
  });

  factory IncidentLocation.fromJson(Map<String, Object?> json) =>
      IncidentLocation(
        worldId: json['worldId'] as String? ?? '',
        world: json['world'] as String? ?? '',
        x: (json['x'] as num?)?.toInt() ?? 0,
        y: (json['y'] as num?)?.toInt() ?? 0,
        z: (json['z'] as num?)?.toInt() ?? 0,
      );

  Map<String, Object?> toJson() => <String, Object?>{
    'worldId': worldId,
    'world': world,
    'x': x,
    'y': y,
    'z': z,
  };
}

class IncidentAction {
  final String id;
  final String label;
  final String status;
  final String detail;
  final int occurredAtMs;

  const IncidentAction({
    required this.id,
    required this.label,
    required this.status,
    required this.detail,
    required this.occurredAtMs,
  });

  factory IncidentAction.fromJson(Map<String, Object?> json) => IncidentAction(
    id: json['id'] as String? ?? '',
    label: json['label'] as String? ?? '',
    status: json['status'] as String? ?? '',
    detail: json['detail'] as String? ?? '',
    occurredAtMs: (json['occurredAtMs'] as num?)?.toInt() ?? 0,
  );

  Map<String, Object?> toJson() => <String, Object?>{
    'id': id,
    'label': label,
    'status': status,
    'detail': detail,
    'occurredAtMs': occurredAtMs,
  };
}

class IncidentRecord {
  final String id;
  final String incidentId;
  final String kind;
  final String phase;
  final String severity;
  final int occurredAtMs;
  final int startedAtMs;
  final String source;
  final String title;
  final String summary;
  final String cause;
  final IncidentLocation? location;
  final List<IncidentContributor> evidence;
  final List<IncidentAction> actions;
  final Map<String, String> context;

  const IncidentRecord({
    required this.id,
    required this.incidentId,
    required this.kind,
    required this.phase,
    required this.severity,
    required this.occurredAtMs,
    required this.startedAtMs,
    required this.source,
    required this.title,
    required this.summary,
    required this.cause,
    required this.location,
    required this.evidence,
    required this.actions,
    required this.context,
  });

  factory IncidentRecord.fromJson(Map<String, Object?> json) {
    final Object? rawLocation = json['location'];
    final Object? rawContext = json['context'];
    return IncidentRecord(
      id: json['id'] as String? ?? '',
      incidentId: json['incidentId'] as String? ?? '',
      kind: json['kind'] as String? ?? '',
      phase: json['phase'] as String? ?? '',
      severity: json['severity'] as String? ?? '',
      occurredAtMs: (json['occurredAtMs'] as num?)?.toInt() ?? 0,
      startedAtMs: (json['startedAtMs'] as num?)?.toInt() ?? 0,
      source: json['source'] as String? ?? '',
      title: json['title'] as String? ?? '',
      summary: json['summary'] as String? ?? '',
      cause: json['cause'] as String? ?? '',
      location: rawLocation is Map<String, Object?>
          ? IncidentLocation.fromJson(rawLocation)
          : null,
      evidence: _objectList(json['evidence'])
          .map(IncidentContributor.fromJson)
          .toList(growable: false),
      actions: _objectList(json['actions'])
          .map(IncidentAction.fromJson)
          .toList(growable: false),
      context: rawContext is Map
          ? rawContext.map<String, String>(
              (Object? key, Object? value) =>
                  MapEntry<String, String>(key.toString(), value.toString()),
            )
          : const <String, String>{},
    );
  }

  Map<String, Object?> toJson() => <String, Object?>{
    'id': id,
    'incidentId': incidentId,
    'kind': kind,
    'phase': phase,
    'severity': severity,
    'occurredAtMs': occurredAtMs,
    'startedAtMs': startedAtMs,
    'source': source,
    'title': title,
    'summary': summary,
    'cause': cause,
    'location': location?.toJson(),
    'evidence': evidence
        .map((IncidentContributor item) => item.toJson())
        .toList(growable: false),
    'actions': actions
        .map((IncidentAction item) => item.toJson())
        .toList(growable: false),
    'context': context,
  };
}

class IncidentStatus {
  final double score;
  final bool scoreAvailable;
  final int sampledAtMs;
  final String state;
  final List<IncidentContributor> contributors;
  final List<IncidentRecord> incidents;

  const IncidentStatus({
    required this.score,
    required this.scoreAvailable,
    required this.sampledAtMs,
    required this.state,
    this.contributors = const <IncidentContributor>[],
    this.incidents = const <IncidentRecord>[],
  });

  factory IncidentStatus.fromJson(Map<String, Object?> json) => IncidentStatus(
    score: (json['score'] as num?)?.toDouble() ?? 0,
    scoreAvailable: json['scoreAvailable'] as bool? ?? false,
    sampledAtMs: (json['sampledAtMs'] as num?)?.toInt() ?? 0,
    state: json['state'] as String? ?? 'UNKNOWN',
    contributors: _objectList(json['contributors'])
        .map(IncidentContributor.fromJson)
        .toList(growable: false),
    incidents: _objectList(json['incidents'])
        .map(IncidentRecord.fromJson)
        .toList(growable: false),
  );

  Map<String, Object?> toJson() => <String, Object?>{
    'score': score,
    'scoreAvailable': scoreAvailable,
    'sampledAtMs': sampledAtMs,
    'state': state,
    'contributors': contributors
        .map((IncidentContributor item) => item.toJson())
        .toList(growable: false),
    'incidents': incidents
        .map((IncidentRecord item) => item.toJson())
        .toList(growable: false),
  };
}

/// One incident with everything the server has written about it.
final class Incident {
  const Incident(this.events);

  /// Newest first, never empty.
  final List<IncidentRecord> events;

  static const Set<String> _openPhases = <String>{'STARTED', 'ACTION'};

  IncidentRecord get latest => events.first;

  /// What the server wrote when it began. Its title names the trouble, the
  /// last one names the relief.
  IncidentRecord get start => events.lastWhere(
    (IncidentRecord event) => event.phase.toUpperCase() == 'STARTED',
    orElse: () => events.last,
  );

  String get id => latest.incidentId.isEmpty ? latest.id : latest.incidentId;

  bool get open => _openPhases.contains(latest.phase.toUpperCase());

  DateTime get startedAt =>
      DateTime.fromMillisecondsSinceEpoch(latest.startedAtMs);

  /// Null while it is open.
  DateTime? get endedAt =>
      open ? null : DateTime.fromMillisecondsSinceEpoch(latest.occurredAtMs);

  IncidentLocation? get location {
    for (final IncidentRecord event in events) {
      if (event.location case final IncidentLocation place) return place;
    }
    return null;
  }

  /// What React did, newest first, each with its last state.
  List<IncidentAction> get actions {
    final Map<String, IncidentAction> last = <String, IncidentAction>{};
    for (final IncidentRecord event in events) {
      for (final IncidentAction action in event.actions) {
        final IncidentAction? known = last[action.id];
        if (known == null || action.occurredAtMs > known.occurredAtMs) {
          last[action.id] = action;
        }
      }
    }
    return last.values.toList()..sort(
      (IncidentAction a, IncidentAction b) =>
          b.occurredAtMs.compareTo(a.occurredAtMs),
    );
  }
}

/// The records of [status] by incident, the one with the latest news first.
List<Incident> incidentsOf(IncidentStatus status) {
  final List<IncidentRecord> records = status.incidents.toList()
    ..sort(
      (IncidentRecord a, IncidentRecord b) =>
          b.occurredAtMs.compareTo(a.occurredAtMs),
    );
  final Map<String, List<IncidentRecord>> grouped =
      <String, List<IncidentRecord>>{};
  for (final IncidentRecord record in records) {
    final String id = record.incidentId.isEmpty ? record.id : record.incidentId;
    grouped.putIfAbsent(id, () => <IncidentRecord>[]).add(record);
  }
  return <Incident>[
    for (final List<IncidentRecord> events in grouped.values) Incident(events),
  ];
}

List<Map<String, Object?>> _objectList(Object? value) {
  if (value is! List) return const <Map<String, Object?>>[];
  return value
      .whereType<Map>()
      .map(
        (Map<Object?, Object?> item) => item.map<String, Object?>(
          (Object? key, Object? value) =>
              MapEntry<String, Object?>(key.toString(), value),
        ),
      )
      .toList(growable: false);
}

/// The words for a state such as `PRESSURE` or `INCIDENT_ACTIVE`; one that
/// this page does not know reads as the server wrote it.
String incidentStateLabel(String state) {
  final String upper = state.trim().toUpperCase();
  final SharedText? known = switch (upper) {
    _ when upper.contains('PANIC') => SharedText.pressurePanic,
    _ when upper.contains('PRESSURE') => SharedText.pressurePressure,
    _ when upper.contains('CRIT') => SharedText.statusCritical,
    _ when upper.contains('ACTIVE') => SharedText.commonActive,
    _ when upper.contains('ELEV') => SharedText.statusElevated,
    _ when upper.contains('WARN') => SharedText.commonWarning,
    _ when upper.contains('NORMAL') => SharedText.pressureNormal,
    _ when upper.contains('DISABLED') => SharedText.commonDisabled,
    _ => null,
  };
  if (known != null) return reactorText(known);
  return _sentence(state.trim().replaceAll('_', ' '));
}

/// The name of a fact such as `spawnerSpawnsBlocked` in words.
String factName(String key) => _sentence(
  key.trim().replaceAllMapped(
    RegExp('(?<=[a-z0-9])[A-Z]'),
    (Match capital) => ' ${capital[0]}',
  ),
);

String _sentence(String words) => words.isEmpty
    ? words
    : words[0].toUpperCase() + words.substring(1).toLowerCase();
