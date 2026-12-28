/// The one place that turns a value into a colour.
library;

import 'package:arcane_ui/workbench.dart' show WorkTone;

import 'alert_thresholds.dart';
import 'health.dart';

/// Used space of a mount in percent. No sampler has this id: the value comes
/// from the host facts.
const String kDiskUse = 'disk-use';

/// From where a load is a warning and a problem, for values that a person
/// cannot set a limit for.
const Map<String, (double, double)> _fixed = <String, (double, double)>{
  'processor-process-load': (60, 85),
  'processor-system-load': (60, 85),
  kDiskUse: (80, 90),
};

/// The tone of [value] of the sampler [samplerId]. Neutral for one that has
/// no limit.
WorkTone toneOf(String samplerId, double value, AlertThresholds limits) {
  if (HealthMetric.ofSampler(samplerId) case final HealthMetric metric) {
    return toneOfHealth(metricHealth(metric, value, limits));
  }
  final (double, double)? fixed = _fixed[samplerId];
  if (fixed == null) return WorkTone.neutral;
  final double shown = shownValue(value);
  if (shown >= fixed.$2) return WorkTone.problem;
  return shown >= fixed.$1 ? WorkTone.warning : WorkTone.neutral;
}

/// A healthy value stands in plain ink.
WorkTone toneOfHealth(HealthLevel level) => switch (level) {
  HealthLevel.critical => WorkTone.problem,
  HealthLevel.warning => WorkTone.warning,
  HealthLevel.healthy || HealthLevel.unknown => WorkTone.neutral,
};

/// Where a chart of [samplerId] draws its rule. Null without a limit.
double? limitOf(String samplerId, AlertThresholds limits) =>
    HealthMetric.ofSampler(samplerId)?.warnLine(limits);
