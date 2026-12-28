import 'package:arcane_ui_test/arcane_ui_test.dart';
import 'package:clock/clock.dart';
import 'package:react_web/console.dart';
import 'package:react_web/react_app.dart';
import 'package:react_web/routes/place.dart';
import 'package:test/test.dart';

import 'test_host.dart';
import 'test_server.dart';

export 'package:arcane_ui_test/arcane_ui_test.dart';

export 'reach.dart';
export 'reading_side.dart';
export 'test_host.dart';
export 'test_link.dart';
export 'test_server.dart';

/// The whole page in memory, as a person sees it at [address].
final class ScreenTester {
  ScreenTester._(this.host, this.page);

  final TestHost host;
  final PageDriver page;
  late final ReactConsole console;

  /// When the page opens: an afternoon in November.
  static final DateTime openedAt = DateTime(2026, 11, 20, 14, 30);

  /// Without [slots] a chart or map is an empty box of its size.
  static ScreenTester open({
    List<TestServer> servers = const <TestServer>[],
    String address = '/',
    double width = 1600,
    double height = 1000,
    bool hovers = true,
    Map<String, String> kept = const <String, String>{},
    TestHost? host,
    SlotRegistry<Widget>? slots,
  }) {
    final TestHost browser =
        host ?? TestHost(servers: servers, address: address, kept: kept);
    PageDriver? driver;
    final ScreenTester tester = withClock(
      Clock(() => openedAt.add(driver?.host.time.now ?? Duration.zero)),
      () => ScreenTester._(
        browser,
        driver = PageDriver(
          const SizedBox(),
          width: width,
          height: height,
          hovers: hovers,
          slots: slots,
        ),
      ),
    );
    addTearDown(tester._close);
    tester.page.run(() {
      tester.console = ReactConsole(browser);
      tester.console.start().ignore();
    });
    tester.page.show(ReactApp(tester.console));
    tester.wait(const Duration(milliseconds: 400));
    return tester;
  }

  /// Lets time pass, with every timer and answer in it.
  void wait([Duration time = const Duration(seconds: 1)]) => page.pump(time);

  /// Opens [place] as a click on a link does.
  void go(Place place) {
    page.run(() => console.route.go(place));
    wait(const Duration(milliseconds: 400));
  }

  /// Shows only [part] in place of the frame, with the dialogs and toasts of
  /// the page over it.
  void showPart(Widget part) => page.show(ReactApp(console, child: part));

  String get address => '${host.history.location}';

  bool _closed = false;

  void _close() {
    if (_closed) return;
    _closed = true;
    page.dispose();
    console.dispose();
  }
}
