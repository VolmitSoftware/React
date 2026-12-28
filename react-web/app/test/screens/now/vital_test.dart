import 'package:arcane_ui/workbench.dart' show WorkTone;
import 'package:react_web/model/alert_thresholds.dart';
import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/screens/now/now_report.dart';
import 'package:react_web/screens/now/vital.dart';
import 'package:test/test.dart';

import '../../support/snapshots.dart';

const double _gigabyte = 1024 * 1024 * 1024;

SamplerSample _size(String id, double gigabytes) => testSample(
  id,
  gigabytes * _gigabyte,
  suffix: 'GB',
  display: gigabytes.toStringAsFixed(1),
);

VitalValue _heap(List<SamplerSample> samples) =>
    vitalOf(Vital.heap, testSnapshot(samples), AlertThresholds.defaults);

void main() {
  test('the heap reads in the unit of its maximum, once', () {
    final VitalValue heap = _heap(<SamplerSample>[
      _size('memory-used', 11.2),
      _size('jvm-heap-max', 16),
      testSample('jvm-heap-utilization', 70, suffix: '%', display: '70'),
    ]);
    expect(heap.reading.text, '11.2 of 16.0 GB');
    expect(heap.share, .7);
    expect(heap.tone, WorkTone.neutral);
  });

  test('a heap without a maximum shows what is known', () {
    expect(_heap(<SamplerSample>[_size('memory-used', 11.2)]).share, isNull);
    expect(
      _heap(<SamplerSample>[_size('memory-used', 11.2)]).reading.text,
      '11.2 GB',
    );
    expect(
      _heap(<SamplerSample>[
        testSample('jvm-heap-utilization', 70, suffix: '%', display: '70'),
      ]).reading.text,
      '70%',
    );
    expect(_heap(<SamplerSample>[]).reading.value, '--');
  });

  test('a value over its limit has a tone', () {
    VitalValue tps(double value) => vitalOf(
      Vital.tps,
      testSnapshot(<SamplerSample>[testSample('ticks-per-second', value)]),
      AlertThresholds.defaults,
    );
    expect(tps(20).tone, WorkTone.neutral);
    expect(tps(15).tone, WorkTone.warning);
    expect(tps(8).tone, WorkTone.problem);
  });

  test('the report stands alone in a chat', () {
    expect(
      nowReport(
        server: 'Survival',
        software: 'Paper 26.3',
        state: 'Critical for 12 min',
        at: DateTime(2026, 11, 20, 14, 30),
        problemsTitle: 'Problems',
        problems: <String>['Low TPS, 8.4, limit 10, 12 min'],
        vitals: <(String, String)>[('TPS', '8.4')],
      ),
      'Survival, Paper 26.3\n'
      'Critical for 12 min\n'
      '2026-11-20 14:30:00\n'
      '\n'
      'Problems\n'
      '- Low TPS, 8.4, limit 10, 12 min\n'
      '\n'
      'TPS: 8.4',
    );
  });
}
