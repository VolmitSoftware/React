import 'package:arcane_ui/workbench.dart';
import 'package:react_web/frame/page_footer.dart';
import 'package:react_web/frame/page_frame.dart';
import 'package:react_web/frame/place_header.dart';
import 'package:react_web/frame/place_rows.dart';
import 'package:react_web/frame/side_column.dart';
import 'package:react_web/frame/toolbar.dart';
import 'package:react_web/plot/small_lines.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  ScreenTester open({ServerHealth health = ServerHealth.critical}) {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[
        TestServer.named('Survival', health: health),
        TestServer.named('Creative', index: 3),
        TestServer.named('Events', index: 6),
      ],
      address: '/server/s1',
    );
    tester.wait(const Duration(seconds: 6));
    return tester;
  }

  void leavesFrame(PageBuilds builds) {
    expect(builds.of<PageFrame>(), 0);
    expect(builds.of<WorkFrame>(), 0);
    expect(builds.of<Toolbar>(), 0);
    expect(builds.of<SideColumn>(), 0);
    expect(builds.of<PlaceRows>(), 0);
    expect(builds.of<PageFooter>(), 0);
    expect(builds.of<WorkBar>(), 0);
    expect(builds.of<WorkTabs<String>>(), 0);
  }

  test('should draw only the rows of the servers for new values', () {
    // Without problems, whose rows on this place show values as well.
    final ScreenTester tester = open(health: ServerHealth.healthy);
    final PageBuilds builds = tester.page.buildsDuring(
      () => tester.wait(const Duration(seconds: 2)),
    );
    leavesFrame(builds);
    expect(builds.of<PlaceHeader>(), 0);
    // One frame for all three servers, not one for each answer.
    expect(builds.of<WorkRow>(), 3);
    expect(builds.of<TickLine>(), 3);
  });

  test('should draw nothing while the page is out of sight', () {
    final ScreenTester tester = open(health: ServerHealth.healthy);
    tester.page.run(() => tester.host.visible = false);
    tester.wait();
    final PageBuilds builds = tester.page.buildsDuring(
      () => tester.wait(const Duration(seconds: 10)),
    );
    leavesFrame(builds);
    expect(builds.of<TickLine>(), 0);
    tester.page.run(() => tester.host.visible = true);
    expect(
      tester.page.buildsDuring(() => tester.wait()).of<TickLine>(),
      greaterThan(0),
    );
  });

  test('should leave the frame alone for another place', () {
    final ScreenTester tester = open();
    final PageBuilds builds = tester.page.buildsDuring(
      () => tester.go(const MetricsPlace('s1')),
    );
    expect(builds.of<PageFrame>(), 0);
    expect(builds.of<Toolbar>(), 0);
    expect(builds.of<SideColumn>(), 0);
  });

  test('should leave the frame alone for Simple and Advanced', () {
    final ScreenTester tester = open();
    final PageBuilds builds = tester.page.buildsDuring(
      () => tester.page.run(
        () => tester.console.preferences.mode = ReactorMode.advanced,
      ),
    );
    leavesFrame(builds);
    expect(builds.of<IconButton>(), 0);
  });
}
