import 'dart:async';

import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/notifier.dart';
import 'package:react_web/state/polled.dart';
import 'package:react_web/ui/ui.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  late ScreenTester tester;
  late List<Completer<List<String>>> reads;
  late Polled<List<String>> worlds;

  setUp(() {
    tester = ScreenTester.open(address: '/pair');
    reads = <Completer<List<String>>>[];
    worlds = Polled<List<String>>(
      () {
        final Completer<List<String>> read = Completer<List<String>>();
        reads.add(read);
        return read.future;
      },
      every: const Duration(seconds: 30),
      sight: tester.host,
    );
    addTearDown(worlds.dispose);
    tester
      ..showPart(
        LoadArea(
          source: worlds,
          loading: 'Loading worlds',
          failed: 'Could not load the worlds',
          height: 120,
          isEmpty: () => worlds.value!.isEmpty,
          empty: (BuildContext context) => const TextRun('No worlds'),
          builder: (BuildContext context) => Follow<int>(
            of: <Watchable>[worlds],
            pick: () => worlds.stamp,
            builder: (BuildContext context, int _) =>
                TextRun(worlds.value!.join(', ')),
          ),
        ),
      )
      ..page.run(worlds.start);
  });

  void answer(List<String> value) {
    tester.page.run(() => reads.last.complete(value));
    tester.wait(const Duration(milliseconds: 10));
  }

  void fail(Object error) {
    tester.page.run(() => reads.last.completeError(error));
    tester.wait(const Duration(milliseconds: 10));
  }

  test('should say that it loads, then show what came', () {
    tester.wait(const Duration(milliseconds: 300));
    tester.page.text('Loading worlds').mustExist();
    answer(<String>['world', 'world_nether']);
    tester.page.text('world, world_nether').mustExist();
    tester.page.text('Loading worlds').mustBeGone();
  });

  test('should tell nothing from not there yet', () {
    answer(<String>[]);
    tester.page.text('No worlds').mustExist();
    tester.wait(const Duration(seconds: 30));
    answer(<String>['world']);
    tester.page.text('No worlds').mustBeGone();
    tester.page.text('world').mustExist();
  });

  test('should offer another try after an error, and keep it until then', () {
    fail(const ReactUnavailable('gone'));
    tester.page.text('Could not load the worlds').mustExist();
    tester.page.button('Try again').tap();
    expect(reads, hasLength(2));
    tester.page.text('Could not load the worlds').mustExist();
    answer(<String>['world']);
    tester.page.text('Could not load the worlds').mustBeGone();
    tester.page.text('world').mustExist();
  });

  test('should offer no other try where it cannot help', () {
    fail(const ReactAuthException());
    tester.page.text('Could not load the worlds').mustExist();
    tester.page.button('Try again').mustBeGone();
  });

  test('should keep what is there when a later read fails', () {
    answer(<String>['world']);
    tester.wait(const Duration(seconds: 30));
    fail(const ReactUnavailable('gone'));
    expect(worlds.stale, isTrue);
    tester.page.text('world').mustExist();
    tester.page.text('Could not load the worlds').mustBeGone();
  });
}
