import 'dart:async';

import 'package:fake_async/fake_async.dart';
import 'package:react_web/model/environment_info.dart';
import 'package:react_web/model/host_facts.dart';
import 'package:react_web/model/series_view.dart';
import 'package:react_web/screens/metrics/fact_list.dart';
import 'package:react_web/screens/metrics/host_watch.dart';
import 'package:react_web/screens/metrics/metric_rows.dart';
import 'package:react_web/screens/metrics/series_sum.dart';
import 'package:react_web/service/client_interfaces.dart';
import 'package:react_web/state/polled.dart';
import 'package:test/test.dart';

final class _Sight implements PageSight {
  @override
  bool get visible => true;
  @override
  Stream<bool> get visibleChanges => const Stream<bool>.empty();
}

/// A machine whose counters go on by [step] with each answer.
final class _Machine implements IEnvironmentClient {
  int read = 1000;
  int step = 5000;

  @override
  Future<EnvironmentInfo> environment() async {
    read += step;
    return EnvironmentInfo.fromJson(<String, Object?>{
      'memory': <String, Object?>{'physicalUsed': 5, 'physicalTotal': 9},
      'disks': <Map<String, Object?>>[
        <String, Object?>{
          'name': 'sda',
          'model': 'Fast',
          'sizeBytes': 2048,
          'readBytes': read,
          'writeBytes': 10,
        },
      ],
      'mounts': <Map<String, Object?>>[
        <String, Object?>{
          'mount': '/srv',
          'type': 'ext4',
          'totalBytes': 100,
          'freeBytes': 25,
        },
      ],
    });
  }
}

void main() {
  void watch(
    void Function(_Machine machine, HostWatch host, FakeAsync time) run,
  ) => fakeAsync((FakeAsync time) {
    final _Machine machine = _Machine();
    final HostWatch host = HostWatch(machine, _Sight());
    host.facts.start();
    time.flushMicrotasks();
    run(machine, host, time);
    host.dispose();
  });

  test('a rate is what was added since the last answer, per second', () {
    watch((_Machine _, HostWatch host, FakeAsync time) {
      expect(host.rates, <String>{HostWatch.diskRead, HostWatch.diskWrite});
      expect(host.sample(HostWatch.diskRead), isNull);
      time.elapse(const Duration(seconds: 5));
      expect(host.sample(HostWatch.diskRead)!.value, closeTo(1000, 1));
      expect(host.sample(HostWatch.diskWrite)!.value, 0);
    });
  });

  test('a counter that starts again is no rate below zero', () {
    watch((_Machine machine, HostWatch host, FakeAsync time) {
      machine.read = 0;
      time.elapse(const Duration(seconds: 5));
      expect(host.sample(HostWatch.diskRead)!.value, 0);
    });
  });

  test('a disk has its used share from the first answer on', () {
    watch((_Machine _, HostWatch host, FakeAsync time) {
      expect(host.sample(mountId('/srv'))!.value, 75);
      expect(host.mount(mountId('/srv'))!.usedBytes, 75);
    });
  });

  test('two lines of one chart share their times', () {
    watch((_Machine _, HostWatch host, FakeAsync time) {
      time.elapse(const Duration(seconds: 15));
      final SeriesView both = host.series(
        HostWatch.diskRead,
        companions: const <String>[HostWatch.diskWrite],
      );
      expect(both.times, hasLength(3));
      expect(both.lines, hasLength(2));
      expect(
        host.series(
          HostWatch.diskRead,
          companions: const <String>[HostWatch.diskWrite],
        ),
        same(both),
      );
    });
  });

  test('the facts leave out what the server measures', () {
    watch((_Machine _, HostWatch host, FakeAsync time) {
      List<String> names({required bool measured}) => <String>[
        for (final HostSection section in factList(
          host.facts.value!,
          measures: (String id) => measured && id == 'physical-memory-used',
        ))
          for (final (String name, String _) in section.facts) name,
      ];
      expect(names(measured: true), <String>['physicalTotal', 'sda (Fast)']);
      expect(names(measured: false), contains('physicalUsed'));
      expect(
        factLines(factList(host.facts.value!, measures: (String _) => true)),
        allOf(contains('\n\nDisk\nsda (Fast): 2.0 KB, Read ')),
      );
    });
  });

  test('the figures of a chart use the readings behind its averages', () {
    final SeriesSum sum = SeriesSum.of(
      SeriesView(
        times: <DateTime>[DateTime(2026), DateTime(2026, 2)],
        lines: const <SeriesLine>[
          SeriesLine('a', <double>[4, 6]),
          SeriesLine('a', <double>[1, 5], bound: SeriesBound.lowest),
          SeriesLine('a', <double>[7, 9], bound: SeriesBound.highest),
          SeriesLine('b', <double>[0, 99]),
        ],
      ),
    )!;
    expect((sum.average, sum.lowest, sum.highest, sum.count), (5, 1, 9, 2));
    expect(SeriesSum.of(const SeriesView()), isNull);
  });
}
