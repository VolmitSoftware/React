library;

import 'package:react_web/model/range_history.dart';
import 'package:react_web/state/fleet_storage.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/range_pick.dart';
import 'package:test/test.dart';

import 'support/broken_storage.dart';

void main() {
  test('a pick is remembered and the next page opens on it', () {
    final FleetStorage storage = InMemoryFleetStorage();
    RangePick(storage).select(ChartRange.week);
    expect(storage.read(chartRangeStorageKey), '7d');
    expect(RangePick(storage).range, ChartRange.week);
  });

  test('an unknown remembered range opens on Live', () {
    final FleetStorage storage = InMemoryFleetStorage()
      ..write(chartRangeStorageKey, '9d');
    expect(RangePick(storage).range, ChartRange.live);
  });

  test('tells its listeners once per change', () {
    final RangePick pick = RangePick();
    int told = 0;
    pick.addListener(() => told++);
    pick.select(ChartRange.day);
    pick.select(ChartRange.day);
    expect(told, 1);
  });

  test('a chart without the picked range shows its first one', () {
    final RangePick pick = RangePick()..select(ChartRange.day);
    expect(
      pick.within(const <ChartRange>[ChartRange.week, ChartRange.all]),
      ChartRange.week,
    );
    expect(pick.within(ChartRange.values), ChartRange.day);
    expect(pick.range, ChartRange.day);
  });

  test('works without storage', () {
    final RangePick pick = RangePick(const BrokenStorage());
    pick.select(ChartRange.hour);
    expect(pick.range, ChartRange.hour);
  });
}
