import 'dart:math';

import 'package:react_web/service/relay_retry.dart';
import 'package:test/test.dart';

void main() {
  test('should come back within 0.2 to 1 s, not all pages at once', () {
    final Set<int> waits = <int>{
      for (int page = 0; page < 200; page++)
        RelayRetry(Random(page)).next().inMilliseconds,
    };
    expect(waits.reduce(min), inInclusiveRange(200, 250));
    expect(waits.reduce(max), inInclusiveRange(950, 1000));
    expect(waits.length, greaterThan(150));
  });

  test('should try twice within the first 2 s and then more rarely', () {
    for (int page = 0; page < 200; page++) {
      final RelayRetry retry = RelayRetry(Random(page));
      final List<int> waits = <int>[
        for (int turn = 0; turn < 8; turn++) retry.next().inMilliseconds,
      ];
      expect(waits[0] + waits[1], lessThanOrEqualTo(2000));
      expect(waits[2], inInclusiveRange(1000, 2000));
      expect(waits[3], inInclusiveRange(2000, 4000));
      for (final int late in waits.skip(4)) {
        expect(late, inInclusiveRange(4000, 8000));
      }
    }
  });

  test('should start over after a connection', () {
    final RelayRetry retry = RelayRetry(Random(1));
    for (int turn = 0; turn < 6; turn++) {
      retry.next();
    }
    retry.reset();
    expect(retry.next().inMilliseconds, inInclusiveRange(200, 1000));
  });
}
