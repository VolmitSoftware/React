import 'dart:math';

/// How long a page waits before it connects to its relay again. There is
/// chance in it: a relay that stops loses all its pages in one moment, and
/// they must not all come back in one.
final class RelayRetry {
  RelayRetry([Random? random]) : _random = random ?? Random();

  /// The wait doubles from one second up to this.
  static const int _longest = 8000;

  final Random _random;
  int _tries = 0;

  Duration next() {
    final int turn = _tries++;
    if (turn == 0) return Duration(milliseconds: _between(200, 1000));
    final int most = min(1000 << min(turn - 1, 3), _longest);
    return Duration(milliseconds: _between(most ~/ 2, most));
  }

  /// The relay has answered.
  void reset() => _tries = 0;

  int _between(int least, int most) =>
      least + _random.nextInt(most - least + 1);
}
