import 'package:react_web/sample/sample_metrics.dart' show SampleJson;

import '../../support/screen_tester.dart';

const Map<String, String> kAdvanced = <String, String>{
  'reactor.mode': 'advanced',
};

/// Metrics, as a person has it on screen.
final class MetricsPage {
  MetricsPage({
    TestServer? server,
    void Function(SampleJson answers)? change,
    String query = '',
    double width = 1600,
    double height = 1000,
    String language = 'en-US',
    Map<String, String> kept = const <String, String>{},
    List<TestServer> others = const <TestServer>[],
    Duration settles = const Duration(seconds: 3),
  }) : server = server ?? TestServer.named('Survival', change: change) {
    tester = ScreenTester.open(
      host: TestHost(
        servers: <TestServer>[this.server, ...others],
        address: '/server/s1/metrics$query',
        kept: kept,
        languages: <String>[language],
      ),
      width: width,
      height: height,
      hovers: width > 760,
    );
    if (settles > Duration.zero) tester.wait(settles);
  }

  final TestServer server;
  late final ScreenTester tester;

  PageDriver get page => tester.page;
  PageFind get main => page.role('main');
  PageFind get table => page.role('group', 'Metrics');
  PageFind get chart => page.byId('metric-chart');

  /// The names of the rows, from the first to the last.
  List<String> get rows => <String>[
    for (final String row in read) row.split(', Now ').first,
  ];

  /// The rows as they are read out.
  List<String> get read => <String>[
    if (table.exists)
      for (final PageFind row in table.button().all)
        if (row.name.contains(', Now ')) row.name,
  ];

  List<String> get headings => <String>[
    if (table.exists)
      for (final PageFind heading in table.heading().all) heading.words,
  ];

  PageFind row(String name) =>
      table.button(RegExp('^${RegExp.escape(name)}, Now '));

  void search(String text) {
    page.field('Search metrics').edit(text);
    tester.wait();
  }

  void range(String name) {
    main.role('radio', name).tap();
    tester.wait(const Duration(seconds: 2));
  }

  /// What the server was asked about stored values since the last look.
  List<String> asked() {
    final List<String> calls = <String>[
      for (final String call in server.calls)
        if (call.startsWith('GET metrics/range') ||
            call.startsWith('GET metrics/history'))
          Uri.decodeFull(call),
    ];
    server.calls.clear();
    return calls;
  }
}

/// Adds a sampler to recorded [answers], or changes the one that is there.
void putSampler(
  SampleJson answers,
  String id, {
  double value = 7,
  String? name,
  String suffix = '',
  bool available = true,
  String? reason,
}) {
  final List<Object?> all = answers['metrics']! as List<Object?>;
  dropSamplers(answers, (String each) => each == id);
  all.add(<String, Object?>{
    'id': id,
    'name': name ?? id,
    'suffix': suffix,
    'value': value,
    'display': value == value.roundToDouble() ? '${value.round()}' : '$value',
    'min': value,
    'max': value,
    'history': <double>[value],
    'available': available,
    'unavailableReason': reason,
  });
}

void dropSamplers(SampleJson answers, bool Function(String id) which) =>
    (answers['metrics']! as List<Object?>).removeWhere(
      (Object? each) => which((each! as SampleJson)['id']! as String),
    );
