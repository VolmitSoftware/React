/// Since when something is wrong.
library;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'ages.dart';
import 'metric_history.dart';

final class Onset {
  const Onset(this.at, {required this.exact});

  final DateTime at;

  /// False when it was wrong already at the first thing that is known.
  final bool exact;

  /// "12 min", or "1 h or longer".
  String text(DateTime now) {
    final String age = ageText(at, now);
    return exact
        ? age
        : reactorText(SharedText.ageOrLonger, <String, Object?>{'age': age});
  }

  Onset shifted(Duration by) => Onset(at.add(by), exact: exact);

  @override
  bool operator ==(Object other) =>
      other is Onset && other.at == at && other.exact == exact;

  @override
  int get hashCode => Object.hash(at, exact);
}

/// When the values of [points], oldest first, last began to pass [crosses].
/// Null without points.
Onset? onsetIn(
  List<MetricHistoryPoint> points,
  bool Function(double value) crosses,
) {
  if (points.isEmpty) return null;
  for (int index = points.length - 1; index >= 0; index--) {
    if (crosses(points[index].average)) continue;
    // Past the newest stored value it began after that.
    final int next = index + 1 < points.length ? index + 1 : index;
    return Onset(points[next].at, exact: true);
  }
  return Onset(points.first.at, exact: false);
}
