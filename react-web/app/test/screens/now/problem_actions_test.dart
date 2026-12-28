import 'package:arcane_ui/workbench.dart' show WorkTone;
import 'package:react_web/model/action_descriptor.dart';
import 'package:react_web/model/incident_status.dart';
import 'package:react_web/model/knob.dart';
import 'package:react_web/model/onset.dart';
import 'package:react_web/screens/now/problem_actions.dart';
import 'package:react_web/state/problem_desk.dart';
import 'package:test/test.dart';

import '../../support/snapshots.dart';

final DateTime _at = DateTime(2026, 11, 20, 14);

Problem _alert(String metric) => Problem(
  id: metric,
  title: metric,
  tone: WorkTone.problem,
  since: Onset(_at, exact: true),
  alert: testAlert(metric: metric),
);

Problem _incident(String kind, {bool placed = false}) => Problem(
  id: kind,
  title: kind,
  tone: WorkTone.problem,
  since: Onset(_at, exact: true),
  incident: Incident(<IncidentRecord>[
    IncidentRecord.fromJson(<String, Object?>{
      'id': kind,
      'kind': kind,
      'phase': 'STARTED',
      'startedAtMs': _at.millisecondsSinceEpoch,
      'occurredAtMs': _at.millisecondsSinceEpoch,
      if (placed)
        'location': <String, Object?>{'world': 'world', 'x': 1, 'y': 2, 'z': 3},
    }),
  ]),
);

const List<ActionDescriptor> _offers = <ActionDescriptor>[
  ActionDescriptor(
    id: 'action-quarantine-hot-chunks',
    name: 'Quarantine',
    description: '',
    destructive: true,
  ),
  ActionDescriptor(
    id: kPlaybook,
    name: 'Playbook',
    description: '',
    destructive: false,
  ),
  ActionDescriptor(
    id: 'collect-garbage',
    name: 'Collect garbage',
    description: '',
    destructive: true,
  ),
  ActionDescriptor(
    id: 'capture-profile',
    name: 'Capture a profile',
    description: '',
    destructive: false,
  ),
  ActionDescriptor(
    id: 'purge-entities',
    name: 'Purge entities',
    description: '',
    destructive: true,
  ),
];

List<String> _steps(Problem problem) => <String>[
  for (final ActionDescriptor step in stepsFor(problem, _offers)) step.id,
];

void main() {
  test('low TPS offers the playbook before what destroys something', () {
    expect(_steps(_alert('ticks-per-second')), <String>[
      kPlaybook,
      'action-quarantine-hot-chunks',
    ]);
    expect(lookNext(_alert('ticks-per-second')), LookNext.profiler);
  });

  test('memory offers a profile before a collection', () {
    expect(_steps(_alert('jvm-heap-utilization')), <String>[
      'capture-profile',
      'collect-garbage',
    ]);
    expect(lookNext(_alert('gc-time-percent')), LookNext.memory);
  });

  test('a slow line to a player offers nothing', () {
    expect(_steps(_alert('player-ping-p95')), isEmpty);
    expect(lookNext(_alert('player-ping-p95')), isNull);
  });

  test('trouble at a place offers what works on that place', () {
    expect(_steps(_incident('REDSTONE_CLOCK', placed: true)), <String>[
      'action-quarantine-hot-chunks',
      'purge-entities',
    ]);
    expect(_steps(_incident('CHUNK_STORM')), <String>[
      kPlaybook,
      'capture-profile',
    ]);
  });

  test('an incident has the metric that its kind is about', () {
    expect(metricOf(_incident('PRESSURE')), 'incident-score');
    expect(metricOf(_incident('TICK_SPIKE')), 'tick-time');
    expect(metricOf(_incident('REDSTONE_CLOCK')), isNull);
    expect(metricOf(_alert('tick-time')), 'tick-time');
  });

  test('an action starts with the world of the trouble', () {
    const ActionDescriptor purge = ActionDescriptor(
      id: 'purge-entities',
      name: 'Purge',
      description: '',
      destructive: true,
      params: <ActionParam>[
        ActionParam(
          key: 'world',
          label: 'World',
          type: KnobType.enumType,
          required: true,
          defaultValue: null,
          options: <String>['world', 'world_nether'],
        ),
      ],
    );
    final IncidentLocation place = _incident('X', placed: true).place!;
    expect(valuesAt(purge, place), <String, Object?>{'world': 'world'});
    expect(valuesAt(purge, null), isEmpty);
  });
}
