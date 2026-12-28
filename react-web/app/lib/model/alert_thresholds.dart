import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';

class AlertThresholds {
  final double tpsWarn;
  final double tpsCrit;
  final double msptWarn;
  final double incidentScoreWarn;
  final double gcPercentWarn;
  final double pingP95Warn;
  final double memoryPressureWarn;

  const AlertThresholds({
    this.tpsWarn = 18.0,
    this.tpsCrit = 10.0,
    this.msptWarn = 50.0,
    this.incidentScoreWarn = 50.0,
    this.gcPercentWarn = 15.0,
    this.pingP95Warn = 200.0,
    this.memoryPressureWarn = 90.0,
  });

  static const AlertThresholds defaults = AlertThresholds();

  factory AlertThresholds.fromJson(Map<String, Object?> j) => AlertThresholds(
    tpsWarn: j.containsKey('tpsWarn') ? (j['tpsWarn'] as num).toDouble() : 18.0,
    tpsCrit: j.containsKey('tpsCrit') ? (j['tpsCrit'] as num).toDouble() : 10.0,
    msptWarn: j.containsKey('msptWarn')
        ? (j['msptWarn'] as num).toDouble()
        : 50.0,
    incidentScoreWarn: j.containsKey('incidentScoreWarn')
        ? (j['incidentScoreWarn'] as num).toDouble()
        : 50.0,
    gcPercentWarn: j.containsKey('gcPercentWarn')
        ? (j['gcPercentWarn'] as num).toDouble()
        : 15.0,
    pingP95Warn: j.containsKey('pingP95Warn')
        ? (j['pingP95Warn'] as num).toDouble()
        : 200.0,
    memoryPressureWarn: j.containsKey('memoryPressureWarn')
        ? (j['memoryPressureWarn'] as num).toDouble()
        : 90.0,
  );

  Map<String, Object?> toJson() => <String, Object?>{
    'tpsWarn': tpsWarn,
    'tpsCrit': tpsCrit,
    'msptWarn': msptWarn,
    'incidentScoreWarn': incidentScoreWarn,
    'gcPercentWarn': gcPercentWarn,
    'pingP95Warn': pingP95Warn,
    'memoryPressureWarn': memoryPressureWarn,
  };

  AlertThresholds copyWith({
    double? tpsWarn,
    double? tpsCrit,
    double? msptWarn,
    double? incidentScoreWarn,
    double? gcPercentWarn,
    double? pingP95Warn,
    double? memoryPressureWarn,
  }) => AlertThresholds(
    tpsWarn: tpsWarn ?? this.tpsWarn,
    tpsCrit: tpsCrit ?? this.tpsCrit,
    msptWarn: msptWarn ?? this.msptWarn,
    incidentScoreWarn: incidentScoreWarn ?? this.incidentScoreWarn,
    gcPercentWarn: gcPercentWarn ?? this.gcPercentWarn,
    pingP95Warn: pingP95Warn ?? this.pingP95Warn,
    memoryPressureWarn: memoryPressureWarn ?? this.memoryPressureWarn,
  );
}

/// One limit: its label, unit and place in [AlertThresholds].
enum Threshold {
  tpsWarn(SharedText.overviewTps, SharedText.limitWarnsBelow, ''),
  tpsCrit(SharedText.overviewTps, SharedText.limitCriticalBelow, ''),
  msptWarn(SharedText.commonTickTime, SharedText.limitWarnsAbove, 'ms'),
  incidentScoreWarn(
    SharedText.commonIncidentScore,
    SharedText.limitWarnsAbove,
    '',
  ),
  gcPercentWarn(SharedText.commonGcTime, SharedText.limitWarnsAbove, '%'),
  pingP95Warn(SharedText.commonPingP95, SharedText.limitWarnsAbove, 'ms'),
  memoryPressureWarn(
    SharedText.memoryHeapInUse,
    SharedText.limitWarnsAbove,
    '%',
  );

  const Threshold(this.metric, this._line, this.unit);

  /// What it limits: "Tick time".
  final ReactorText metric;
  final ReactorText _line;
  final String unit;

  /// "Tick time, warning above".
  String get label =>
      reactorText(_line, <String, Object?>{'name': reactorText(metric)});

  double of(AlertThresholds limits) => switch (this) {
    tpsWarn => limits.tpsWarn,
    tpsCrit => limits.tpsCrit,
    msptWarn => limits.msptWarn,
    incidentScoreWarn => limits.incidentScoreWarn,
    gcPercentWarn => limits.gcPercentWarn,
    pingP95Warn => limits.pingP95Warn,
    memoryPressureWarn => limits.memoryPressureWarn,
  };

  /// [limits] with this one set to [value].
  AlertThresholds set(AlertThresholds limits, double value) => switch (this) {
    tpsWarn => limits.copyWith(tpsWarn: value),
    tpsCrit => limits.copyWith(tpsCrit: value),
    msptWarn => limits.copyWith(msptWarn: value),
    incidentScoreWarn => limits.copyWith(incidentScoreWarn: value),
    gcPercentWarn => limits.copyWith(gcPercentWarn: value),
    pingP95Warn => limits.copyWith(pingP95Warn: value),
    memoryPressureWarn => limits.copyWith(memoryPressureWarn: value),
  };
}

/// [value] as typed in a box: whole numbers without ".0".
String formatThreshold(double value) => value == value.truncateToDouble()
    ? value.toInt().toString()
    : value.toString();
