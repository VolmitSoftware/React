import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/messages.dart';
import 'package:react_web/state/undo.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  late ScreenTester tester;
  late Messages messages;

  setUp(() {
    tester = ScreenTester.open(
      servers: <TestServer>[TestServer.named('Survival')],
      address: '/settings',
    );
    messages = tester.console.messages;
  });

  test('should replace the earlier answer about the same thing', () {
    tester.page.run(() => messages.done('tags', 'Tags saved'));
    tester.page.run(() => messages.failed('tags', 'Tags were not saved'));
    tester.wait(const Duration(milliseconds: 400));
    tester.page.text('Tags saved').mustBeGone();
    tester.page.text('Tags were not saved').mustExist();
  });

  test('should not keep more than can be seen', () {
    tester.page.run(() {
      for (int index = 1; index <= 5; index++) {
        messages.done('$index', 'Done $index');
      }
    });
    tester.wait();
    tester.page.text('Done 5').mustExist();
    tester.wait(const Duration(seconds: 5));
    tester.page.text('Done 2').mustBeGone();
  });

  test('should show one at a time on a phone', () {
    final ScreenTester phone = ScreenTester.open(
      servers: <TestServer>[TestServer.named('Survival')],
      address: '/settings',
      width: 390,
      hovers: false,
    );
    phone.page.run(() {
      phone.console.messages.done('one', 'First');
      phone.console.messages.done('two', 'Second');
    });
    phone.wait();
    phone.page.text('Second').mustExist();
    phone.page.text('First').mustBeGone();
  });

  test('should cut a long name, and never inside a letter', () {
    expect(shortName('Survival'), 'Survival');
    expect(shortName('Two\n lines'), 'Two lines');
    final String long = shortName('\u{1F3F0}' * 60);
    expect(long.runes, hasLength(36));
    expect(long, endsWith('\u{1F3F0}…'));
  });

  test('should stay longer while it can be taken back', () {
    int undone = 0;
    tester.page.run(() {
      messages.done('plain', 'Saved');
      messages.done('undo', 'Forgot it', undo: Undo(() => undone++));
    });
    tester.wait(const Duration(seconds: 6));
    tester.page.text('Saved').mustBeGone();
    tester.page.button('Undo').tap();
    tester.wait();
    expect(undone, 1);
    tester.page.text('Forgot it').mustBeGone();
  });

  test('should say once that nobody can take it back any more', () {
    final List<String> told = <String>[];
    void offer(String name) => tester.page.run(
      () => messages.done(
        'undo',
        name,
        undo: Undo(
          () => told.add('$name undone'),
          whenGone: () => told.add('$name gone'),
        ),
      ),
    );
    offer('First');
    tester.wait(const Duration(seconds: 9));
    expect(told, isEmpty);
    tester.wait(const Duration(seconds: 2));
    expect(told, <String>['First gone']);

    offer('Second');
    offer('Third');
    expect(told, <String>['First gone', 'Second gone']);
    tester.wait();
    tester.page.button('Undo').tap();
    tester.wait(const Duration(seconds: 12));
    expect(told, <String>['First gone', 'Second gone', 'Third undone']);

    offer('Fourth');
    tester.wait();
    tester.page.button('Dismiss').tap();
    tester.wait();
    expect(told.last, 'Fourth gone');

    final Messages closing = Messages();
    closing
      ..done('undo', 'Fifth', undo: Undo(() {}, whenGone: () => told.add('?')))
      ..dispose();
    expect(told, hasLength(4), reason: 'a page that closes tells nobody');
  });

  test('should say why something failed', () {
    tester.page.run(
      () => messages.failed(
        'x',
        'Tick budget was not saved',
        error: const ReactForbidden('operator'),
      ),
    );
    tester.page.text('Tick budget was not saved').mustExist();
    tester.page.text('This account does not have access.').mustExist();
    tester.page.button('Dismiss, Tick budget was not saved').mustExist();
  });

  test('should answer a question with what was pressed', () async {
    Future<bool> ask() => messages.ask(
      const Question('Discard 3 changes?', action: 'Discard', danger: true),
    );
    bool? answer;
    tester.page.run(() => ask().then((bool yes) => answer = yes));
    final PageFind dialog = tester.page.role(
      'alertdialog',
      'Discard 3 changes?',
    );
    dialog.button('Discard').tap();
    tester.wait();
    expect(answer, isTrue);
    tester.page.run(() => ask().then((bool yes) => answer = yes));
    tester.page.press('Escape');
    tester.wait();
    expect(answer, isFalse);
  });
}
