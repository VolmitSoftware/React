library;

import 'package:react_web/model/action_descriptor.dart';
import 'package:react_web/state/fleet_storage.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/use_counts.dart';
import 'package:test/test.dart';

import 'support/broken_storage.dart';

ActionDescriptor _action(String id) => ActionDescriptor.fromJson(
  <String, Object?>{'id': id, 'name': id, 'description': ''},
);

void main() {
  final List<ActionDescriptor> actions = <ActionDescriptor>[
    _action('a'),
    _action('b'),
    _action('c'),
  ];
  List<String> ids(List<ActionDescriptor> list) => <String>[
    for (final ActionDescriptor action in list) action.id,
  ];

  test('the most used lead, ties keep the order of the server', () {
    final UseCounts counts = UseCounts(InMemoryFleetStorage())
      ..count('c')
      ..count('c')
      ..count('b');
    expect(ids(counts.order(actions)), <String>['c', 'b', 'a']);
    expect(ids(UseCounts(InMemoryFleetStorage()).order(actions)), <String>[
      'a',
      'b',
      'c',
    ]);
  });

  test('is kept under its key', () {
    final FleetStorage storage = InMemoryFleetStorage();
    UseCounts(storage).count('gc');
    expect(storage.read('reactor.actions.used'), '{"gc":1}');
    expect(UseCounts(storage).read(), <String, int>{'gc': 1});
  });

  test('broken storage and broken content count as unused', () {
    final FleetStorage storage = InMemoryFleetStorage()
      ..write('reactor.actions.used', '[1');
    expect(UseCounts(storage).read(), isEmpty);
    final UseCounts broken = UseCounts(const BrokenStorage());
    broken.count('gc');
    expect(ids(broken.order(actions)), <String>['a', 'b', 'c']);
  });
}
