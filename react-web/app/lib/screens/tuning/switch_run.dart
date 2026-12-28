import 'feature_rows.dart';

/// Several switches that are written one after the other.
final class SwitchRun {
  SwitchRun(this.rows, {required this.on, this.back = false});

  final List<FeatureRow> rows;

  /// What each of them gets.
  final bool on;

  /// Whether it takes another run back.
  final bool back;

  int done = 0;
  bool stopped = false;
}
