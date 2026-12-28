import 'package:react_web/model/metric_catalog.dart';
import 'package:react_web/model/metric_history.dart';
import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/screens/metrics/metric_rows.dart';
import 'package:test/test.dart';

ServerSnapshot _of(List<String> ids) => ServerSnapshot(
  at: DateTime(2026),
  byId: <String, SamplerSample>{
    for (final String id in ids)
      id: SamplerSample(
        id: id,
        name: id,
        suffix: '',
        value: 1,
        display: '1',
        min: 1,
        max: 1,
        history: const <double>[],
      ),
  },
);

List<String> _ids(
  ServerSnapshot snapshot, {
  List<MetricHistoryDescriptor> catalog = const <MetricHistoryDescriptor>[],
}) => <String>[
  for (final MetricHeading heading in MetricSource(
    snapshot: snapshot,
    seen: FirstSeen(),
    catalog: catalog,
  ).headings(MetricGroup.ticks))
    for (final MetricLine line in heading.lines) line.id,
];

void main() {
  test('should list every row until the first values are there', () {
    expect(_ids(_of(const <String>[])).length, greaterThan(5));
  });

  test('should leave out what the server never filled', () {
    expect(_ids(_of(<String>['ticks-per-second'])), <String>[
      'ticks-per-second',
    ]);
  });

  test('should keep what only the history has', () {
    final MetricHistoryDescriptor stored = MetricHistoryDescriptor(
      id: 'tick-time',
      name: 'Tick time',
      suffix: 'ms',
      firstAt: DateTime(2026),
      lastAt: DateTime(2026, 1, 2),
    );
    expect(
      _ids(
        _of(<String>['ticks-per-second']),
        catalog: <MetricHistoryDescriptor>[stored],
      ),
      containsAll(<String>['ticks-per-second', 'tick-time']),
    );
  });
}
