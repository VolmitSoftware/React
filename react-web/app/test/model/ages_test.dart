library;

import 'package:react_web/model/ages.dart';
import 'package:test/test.dart';

void main() {
  final DateTime now = DateTime(2026, 12, 27, 14, 3, 9);

  test('ageText counts in the largest unit that fits', () {
    final Map<Duration, String> ages = <Duration, String>{
      Duration.zero: '0 s',
      const Duration(seconds: 59): '59 s',
      const Duration(seconds: 60): '1 min',
      const Duration(minutes: 59, seconds: 59): '59 min',
      const Duration(hours: 1): '1 h',
      const Duration(hours: 23, minutes: 59): '23 h',
      const Duration(days: 1): '1 d',
      const Duration(days: 40): '40 d',
    };
    for (final MapEntry<Duration, String> each in ages.entries) {
      expect(ageText(now.subtract(each.key), now), each.value);
    }
  });

  test('ageText of a clock that runs ahead is zero', () {
    expect(ageText(now.add(const Duration(minutes: 5)), now), '0 s');
  });

  test('stampText is the full local time', () {
    expect(stampText(now), '2026-12-27 14:03:09');
    expect(stampText(now.toUtc()), '2026-12-27 14:03:09');
  });
}
