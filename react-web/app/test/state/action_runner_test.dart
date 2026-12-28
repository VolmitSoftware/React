import 'package:react_web/model/action_descriptor.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/state/action_runner.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  late TestServer survival;
  late ScreenTester tester;

  setUp(() {
    survival = TestServer.named('Survival');
    tester = ScreenTester.open(
      servers: <TestServer>[survival],
      address: '/server/s1',
    );
    tester.page.run(() => tester.console.stage.server!.actions.load().ignore());
    tester.wait(const Duration(seconds: 2));
  });

  /// One that runs at once, without a question.
  ActionDescriptor plain() => tester.console.stage.server!.actions.actions
      .firstWhere((ActionDescriptor action) => !asksFirst(action));

  void run(ActionDescriptor action) {
    tester.page.run(
      () => tester.console.runAction(tester.console.stage.server!, action),
    );
    tester.wait(const Duration(milliseconds: 200));
  }

  test('should queue it, say so, and count its use', () {
    final ActionDescriptor action = plain();
    run(action);
    expect(survival.writes, <String>['POST actions/${action.id}/execute']);
    tester.page.text('Queued ${action.name}').mustExist();
    expect(tester.console.used.read()[action.id], 1);
  });

  test('should tell the end of it on another place, with the way there', () {
    final ActionDescriptor action = plain();
    run(action);
    tester.wait(const Duration(seconds: 6));
    tester.page.button('Open').tap();
    tester.wait();
    expect(tester.address, '/server/s1/console');
  });

  test('should leave the end of it to the Console where that shows', () {
    tester.go(const ConsolePlace('s1'));
    run(plain());
    tester.wait(const Duration(seconds: 12));
    tester.page.button('Open').mustBeGone();
  });

  test('should say why it was not taken', () {
    final ActionDescriptor action = plain();
    survival.faults['POST actions/${action.id}/execute'] = (403, 'forbidden');
    run(action);
    tester.page.text('${action.name} failed on Survival').mustExist();
    expect(tester.console.used.read(), isEmpty);
  });

  test('should open the dialog for one that has to ask', () {
    final ActionDescriptor asks = tester.console.stage.server!.actions.actions
        .firstWhere(asksFirst);
    run(asks);
    expect(survival.writes, isEmpty);
    expect(tester.console.messages.layer.builder, isNotNull);
    tester.page.dialog().mustExist();
  });
}
