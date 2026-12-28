/// The one path from a plugin's sampler to what a page shows: the figure,
/// its unit and, for a metric with a line, its state. Tiles, the verdict
/// line, alerts, Compare and the metric lists all read samplers here.
///
/// The plugin sends `value` in base units (bytes for sizes, bytes per
/// second for size rates), `display` already formatted for the in-game
/// monitor, and a suffix whose in-game tag [metricUnit] has stripped.
/// Sizes are written from the bytes, so every size reads the same way
/// ("3.0 GB") whatever unit the plugin picked; everything else is the
/// plugin's own `display` with its unit.
library;

import 'alert_thresholds.dart';
import 'health.dart';
import 'sampler_sample.dart';
import 'units.dart';

/// A sampler as the page shows it.
class Reading {
  const Reading({
    required this.value,
    required this.unit,
    this.level = HealthLevel.unknown,
  });

  /// No reading: "--", no unit, no state.
  static const Reading none = Reading(value: '--', unit: '');

  /// The figure ("3.0", "19.9", "--").
  final String value;

  /// Its unit ("GB", "ms", "%", or empty).
  final String unit;

  /// The state from the shared verdict; unknown without a line or
  /// thresholds.
  final HealthLevel level;

  /// The figure with its unit ("3.0 GB", "18.9%").
  String get text => withUnit(value, unit);
}

/// [sample] as the page shows it, with its state when [thresholds] are
/// given and the sampler has a line ([HealthMetric.ofSampler]).
Reading readingOf(SamplerSample? sample, [AlertThresholds? thresholds]) {
  if (sample == null) return Reading.none;
  final HealthMetric? metric = HealthMetric.ofSampler(sample.id);
  final HealthLevel level = metric == null || thresholds == null
      ? HealthLevel.unknown
      : metricHealth(metric, sample.value, thresholds);
  final _Size? size = _sizeOf(sample);
  if (size != null) {
    final (String value, String unit) = byteSize(sample.value * size.factor);
    return Reading(value: value, unit: '$unit${size.rate}', level: level);
  }
  return Reading(value: _figureOf(sample), unit: sample.suffix, level: level);
}

/// The plugin writes a whole TPS without a decimal, which would stand crooked
/// under the others. In a stall it sends the time of the tick instead.
String _figureOf(SamplerSample sample) =>
    sample.id == HealthMetric.tps.samplerId && sample.suffix.isEmpty
    ? sample.value.toStringAsFixed(1)
    : sample.display;

/// Another [value] of [sample] (its minimum, its maximum) written like its
/// current reading: a size in the same unit, anything else with as many
/// decimals as the plugin's own figure, so the current reading never falls
/// outside the range beside it.
Reading readingAt(SamplerSample sample, double value) {
  final _Size? size = _sizeOf(sample);
  if (size != null) {
    final int power = bytePower(sample.value * size.factor);
    final double v = value * size.factor / bytesIn(power);
    return Reading(
      value: power == 0 || v.abs() >= 100
          ? groupThousands(v)
          : v.toStringAsFixed(1),
      unit: '${kByteUnits[power]}${size.rate}',
    );
  }
  final String shown = _figureOf(sample);
  final int dot = shown.indexOf('.');
  final int digits = dot < 0
      ? 0
      : RegExp(r'[0-9]').allMatches(shown.substring(dot + 1)).length;
  return Reading(
    value: value.toStringAsFixed(digits.clamp(0, 3)),
    unit: _unitOf(sample),
  );
}

/// The plugin writes the "%" of a load into the figure and not beside it.
String _unitOf(SamplerSample sample) =>
    sample.suffix.isEmpty && sample.display.trim().endsWith('%')
    ? '%'
    : sample.suffix;

/// How a chart writes the values of one sampler, which are stored in bytes
/// for every size.
final class ChartUnit {
  const ChartUnit(this.text, {this.per = 1});

  static const ChartUnit none = ChartUnit('');

  /// "ms", "GB".
  final String text;

  /// How many stored units one shown unit has.
  final double per;

  String write(double shown, int decimals) =>
      withUnit(withoutNegativeZero(_grouped(shown, decimals)), text);

  static String _grouped(double value, int decimals) =>
      decimals == 0 ? groupThousands(value) : value.toStringAsFixed(decimals);

  @override
  bool operator ==(Object other) =>
      other is ChartUnit && other.text == text && other.per == per;

  @override
  int get hashCode => Object.hash(text, per);
}

/// The unit in which the largest of [values] reads best. [unit] stands in for
/// a sampler that has no reading now.
ChartUnit chartUnitOf(
  SamplerSample? sample,
  Iterable<double> values, {
  String unit = '',
}) {
  final _Size? size = sample != null
      ? _sizeOf(sample)
      : switch (_sizeUnit.firstMatch(unit.trim())) {
          final RegExpMatch match => (factor: 1, rate: match.group(2) ?? ''),
          null => null,
        };
  if (size == null) {
    return ChartUnit(sample == null ? unit : _unitOf(sample));
  }
  double largest = 0;
  for (final double value in values) {
    if (value.isFinite && value.abs() > largest) largest = value.abs();
  }
  final int power = bytePower(largest * size.factor);
  return ChartUnit(
    '${kByteUnits[power]}${size.rate}',
    per: bytesIn(power) / size.factor,
  );
}

/// How a size reading's values turn into bytes, and its "/s" when it is a
/// rate.
typedef _Size = ({double factor, String rate});

final RegExp _sizeUnit = RegExp(r'^(B|KB|MB|GB|TB|PB)(/[a-z]+)?$');

/// Null unless [sample] is a size. The plugin sends the bytes with the
/// figure in a larger unit ("3" GB for 3172391016); a source that sends
/// the value in the unit it shows (13357 MB) is scaled up by its unit.
_Size? _sizeOf(SamplerSample sample) {
  final RegExpMatch? match = _sizeUnit.firstMatch(sample.suffix.trim());
  if (match == null) return null;
  final int power = kByteUnits.indexOf(match.group(1)!);
  final String rate = match.group(2) ?? '';
  final double? shown = double.tryParse(sample.display.replaceAll(',', ''));
  final bool inBytes =
      power == 0 ||
      (shown != null && shown > 0 && sample.value / shown >= 512) ||
      (shown == 0 && sample.value >= 512);
  return (factor: inBytes ? 1 : bytesIn(power), rate: rate);
}
