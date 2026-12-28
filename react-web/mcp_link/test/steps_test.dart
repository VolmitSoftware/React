import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

void main() {
  test('steps go back and forth while nothing else has changed', () {
    final EditSteps<String> steps = EditSteps<String>();
    steps.add('a', 'b', from: 'r1', to: 'r2');
    steps.add('b', 'c', from: 'r2', to: 'r3');
    expect(steps.back('r3'), 'b');
    expect(steps.back('r2'), 'a');
    expect(steps.back('r1'), isNull);
    expect(steps.forth('r1'), 'b');
    expect(steps.forth('r2'), 'c');
    expect(steps.forth('r3'), isNull);
  });

  test('a change by a person in between ends both ways', () {
    final EditSteps<String> steps = EditSteps<String>()
      ..add('a', 'b', from: 'r1', to: 'r2');
    expect(steps.back('r9'), isNull);
    expect(steps.back('r2'), 'a');
    expect(steps.forth('r9'), isNull);
    expect(steps.forth('r1'), 'b');
  });

  test('a new step ends what was taken back', () {
    final EditSteps<String> steps = EditSteps<String>()
      ..add('a', 'b', from: 'r1', to: 'r2');
    steps.back('r2');
    steps.add('a', 'x', from: 'r1', to: 'r3');
    expect(steps.forth('r1'), isNull);
    expect(steps.back('r3'), 'a');
  });

  test('old steps are forgotten', () {
    final EditSteps<int> steps = EditSteps<int>(most: 2);
    for (int at = 0; at < 3; at += 1) {
      steps.add(at, at + 1, from: 'r$at', to: 'r${at + 1}');
    }
    expect(
      <int?>[steps.back('r3'), steps.back('r2'), steps.back('r1')],
      <int?>[2, 1, null],
    );
  });

  test('a long list comes in pages', () {
    final List<int> all = <int>[for (int at = 0; at < 250; at += 1) at];
    final Json first = paged(all, const <String, Object?>{});
    expect((first['items']! as List<Object?>).length, 100);
    expect(first['total'], 250);
    expect(first['next'], 100);
    final Json last = paged(all, const <String, Object?>{
      'offset': 200,
      'limit': 100,
    });
    expect((last['items']! as List<Object?>).first, 200);
    expect(last.containsKey('next'), isFalse);
    expect(
      paged(all, const <String, Object?>{'offset': 900})['items'],
      isEmpty,
    );
  });
}
