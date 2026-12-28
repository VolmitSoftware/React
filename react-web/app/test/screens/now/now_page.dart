import 'package:react_web/sample/sample_metrics.dart' show SampleJson;

import '../../support/screen_tester.dart';

/// Now, as a person has it before them.
final class NowPage {
  NowPage({
    TestServer? server,
    void Function(SampleJson answers)? change,
    String address = '/server/s1',
    double width = 1600,
    Map<String, String> kept = const <String, String>{},
    List<TestServer> others = const <TestServer>[],
    Duration settles = const Duration(seconds: 4),
  }) : server = server ?? TestServer.named('Survival', change: change) {
    tester = ScreenTester.open(
      servers: <TestServer>[this.server, ...others],
      address: address,
      width: width,
      hovers: width > 760,
      kept: kept,
    );
    if (settles > Duration.zero) tester.wait(settles);
  }

  /// With low TPS, long ticks, a full heap and an open incident.
  factory NowPage.troubled({
    String address = '/server/s1',
    String role = 'admin',
    double width = 1600,
    bool stores = true,
    Map<String, String> kept = const <String, String>{},
    List<TestServer> others = const <TestServer>[],
  }) {
    final TestServer server = TestServer.named(
      'Survival',
      health: ServerHealth.critical,
      role: role,
    );
    if (!stores) server.faults['metrics/catalog'] = (404, 'not_found');
    return NowPage(
      server: server,
      address: address,
      width: width,
      kept: kept,
      others: others,
    );
  }

  final TestServer server;
  late final ScreenTester tester;

  PageDriver get page => tester.page;
  PageFind get main => page.role('main');
  PageFind get dock => page.role('complementary');

  /// The name that the dock has.
  String get dockTitle => dock.heading().first.words;

  /// What the header says about the server.
  String get lead => page.byId('place-title').exists
      ? main.text(_leads).first.words
      : throw StateError('No header');

  static final RegExp _leads = RegExp(
    '^(Healthy|Critical for .*|Warning for .*|Waiting for the first values)\$',
  );

  /// The open problems as they are read out.
  List<String> get problems => _rows('Problems');
  List<String> get earlier => _rows('Earlier');

  List<String> _rows(String group) {
    final PageFind rows = page.role('group', group);
    return rows.exists
        ? <String>[
            for (final PageFind row in rows.button().all)
              // The tool of a row names it as well.
              if (row.name.contains(', ') &&
                  !row.name.startsWith('Acknowledge, '))
                row.name,
          ]
        : const <String>[];
  }

  /// How bad each open problem is, from the first to the last.
  List<String> get marks => <String>[
    for (final PageFind mark in page.role('group', 'Problems').role('img').all)
      mark.name,
  ];

  PageFind row(String title) =>
      page.role('group', 'Problems').button(RegExp('^$title, '));
}

/// Moves the reading of [sampler] in recorded [answers].
void setSampler(SampleJson answers, String sampler, double value) {
  for (final SampleJson each
      in (answers['metrics']! as List<Object?>).cast<SampleJson>()) {
    if (each['id'] == sampler) each['value'] = value;
  }
}

/// A server that cannot measure [sampler], as Folia has no tick time.
void refuseSampler(SampleJson answers, String sampler) {
  for (final SampleJson each
      in (answers['metrics']! as List<Object?>).cast<SampleJson>()) {
    if (each['id'] != sampler) continue;
    each['available'] = false;
    each['unavailableReason'] = 'unsupported';
  }
}
