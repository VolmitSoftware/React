library;

import 'package:react_web/state/notifier.dart';
import 'package:test/test.dart';

void main() {
  late Notifier notifier;
  late List<String> told;

  setUp(() {
    notifier = Notifier();
    told = <String>[];
  });

  test('tells the listeners in the order in which they were added', () {
    notifier
      ..addListener(() => told.add('a'))
      ..addListener(() => told.add('b'))
      ..notifyListeners();
    expect(told, <String>['a', 'b']);
  });

  test('one that is removed while they are told is not told', () {
    void second() => told.add('second');
    notifier
      ..addListener(() {
        told.add('first');
        notifier.removeListener(second);
      })
      ..addListener(second)
      ..addListener(() => told.add('third'))
      ..notifyListeners()
      ..notifyListeners();
    expect(told, <String>['first', 'third', 'first', 'third']);
  });

  test('one that is added while they are told waits for the next change', () {
    bool added = false;
    notifier.addListener(() {
      told.add('first');
      if (added) return;
      added = true;
      notifier.addListener(() => told.add('late'));
    });
    notifier.notifyListeners();
    expect(told, <String>['first']);
    notifier.notifyListeners();
    expect(told, <String>['first', 'first', 'late']);
  });

  test('a listener may dispose it', () {
    notifier
      ..addListener(notifier.dispose)
      ..addListener(() => told.add('after'))
      ..notifyListeners();
    expect(notifier.disposed, isTrue);
    expect(told, isEmpty);
  });

  test('removing a listener after dispose is harmless', () {
    void listener() {}
    notifier
      ..addListener(listener)
      ..dispose()
      ..removeListener(listener);
  });
}
