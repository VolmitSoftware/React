/// What can be done about a problem, and where to look next.
library;

import '../../model/action_descriptor.dart';
import '../../model/health.dart';
import '../../model/incident_status.dart';
import '../../state/problem_desk.dart';

const String kPlaybook = 'action-incident-playbook';

/// How many steps a problem offers at most.
const int kSteps = 3;

const String _profile = 'capture-profile';
const String _quarantine = 'action-quarantine-hot-chunks';

/// The sampler behind [problem]. Null for an incident about something that no
/// sampler measures.
String? metricOf(Problem problem) {
  if (problem.alert case final alert?) return alert.metricId;
  final String kind = problem.incident?.latest.kind.toUpperCase() ?? '';
  if (kind.contains('PRESSURE')) return HealthMetric.incidentScore.samplerId;
  return kind.contains('TICK') ? HealthMetric.tickTime.samplerId : null;
}

/// The ids of the actions for [problem], the likelier to help first.
List<String> _idsFor(Problem problem) {
  final String? metric = problem.alert?.metricId;
  return switch (HealthMetric.ofSampler(metric ?? '')) {
    HealthMetric.tps ||
    HealthMetric.tickTime ||
    HealthMetric.incidentScore => const <String>[
      kPlaybook,
      _quarantine,
      'action-trim-entities-by-age-priority',
    ],
    HealthMetric.memoryPressure || HealthMetric.gcPercent => const <String>[
      'collect-garbage',
      'purge-chunks',
      _profile,
    ],
    // A slow line to a player is not the server's to mend.
    HealthMetric.pingP95 => const <String>[],
    null =>
      problem.place == null
          ? const <String>[kPlaybook, _profile]
          : const <String>[_quarantine, 'purge-entities'],
  };
}

/// The steps for [problem] that the server [offers], those that destroy
/// something after the others.
List<ActionDescriptor> stepsFor(
  Problem problem,
  List<ActionDescriptor> offers,
) {
  final List<ActionDescriptor> found = <ActionDescriptor>[
    for (final String id in _idsFor(problem))
      ...offers.where((ActionDescriptor each) => each.id == id).take(1),
  ];
  return <ActionDescriptor>[
    ...found.where((ActionDescriptor each) => !each.destructive),
    ...found.where((ActionDescriptor each) => each.destructive),
  ].take(kSteps).toList();
}

/// What the dialog of [action] starts with when the trouble has a [place].
Map<String, Object?> valuesAt(
  ActionDescriptor action,
  IncidentLocation? place,
) => <String, Object?>{
  if (place != null)
    for (final ActionParam param in action.params)
      if (param.key == 'world' && param.options.contains(place.world))
        param.key: place.world,
};

/// The place that shows more about [problem].
enum LookNext { profiler, memory }

LookNext? lookNext(Problem problem) =>
    switch (HealthMetric.ofSampler(metricOf(problem) ?? '')) {
      HealthMetric.tps || HealthMetric.tickTime => LookNext.profiler,
      HealthMetric.memoryPressure || HealthMetric.gcPercent => LookNext.memory,
      _ => null,
    };
