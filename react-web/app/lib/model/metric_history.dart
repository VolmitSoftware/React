import 'metric_unit.dart';

class MetricHistoryDescriptor {
  final String id;
  final String name;
  final String suffix;
  final DateTime firstAt;
  final DateTime lastAt;

  /// False when the plugin reports the sampler unavailable (its integration
  /// is missing); older plugins omit the field and every entry counts.
  final bool available;

  /// Why it is unavailable ("source-unavailable", "warming-up"); empty
  /// while it is available.
  final String unavailableReason;

  const MetricHistoryDescriptor({
    required this.id,
    required this.name,
    required this.suffix,
    required this.firstAt,
    required this.lastAt,
    this.available = true,
    this.unavailableReason = '',
  });

  /// True when the server says it cannot report this sampler (Folia has no
  /// tick time), as opposed to one that has not sampled yet.
  bool get notReported => !available && unavailableReason != 'warming-up';

  /// False when nothing was ever stored: the timestamps are the epoch then,
  /// and must not be shown as dates.
  bool get hasSamples => lastAt.millisecondsSinceEpoch > 0;

  factory MetricHistoryDescriptor.fromJson(Map<String, Object?> json) =>
      MetricHistoryDescriptor(
        id: json['id'] as String,
        name: json['name'] as String,
        suffix: metricUnit(json['suffix'] as String),
        firstAt: DateTime.fromMillisecondsSinceEpoch(
          (json['firstTimestampMs'] as num).toInt(),
        ),
        lastAt: DateTime.fromMillisecondsSinceEpoch(
          (json['lastTimestampMs'] as num).toInt(),
        ),
        available: (json['available'] as bool?) ?? true,
        unavailableReason: (json['unavailableReason'] as String?) ?? '',
      );
}

class MetricHistoryPoint {
  final DateTime at;
  final double average;
  final double minimum;
  final double maximum;
  final double last;
  final int count;

  const MetricHistoryPoint({
    required this.at,
    required this.average,
    required this.minimum,
    required this.maximum,
    required this.last,
    required this.count,
  });

  factory MetricHistoryPoint.fromTuple(List<Object?> tuple) =>
      MetricHistoryPoint(
        at: DateTime.fromMillisecondsSinceEpoch((tuple[0] as num).toInt()),
        average: (tuple[1] as num).toDouble(),
        minimum: (tuple[2] as num).toDouble(),
        maximum: (tuple[3] as num).toDouble(),
        last: (tuple[4] as num).toDouble(),
        count: (tuple[5] as num).toInt(),
      );
}

class MetricHistorySeries {
  final String suffix;
  final List<MetricHistoryPoint> points;

  const MetricHistorySeries({required this.suffix, required this.points});

  factory MetricHistorySeries.fromJson(Map<String, Object?> json) {
    final List<Object?> rawPoints = json['points'] as List<Object?>;
    return MetricHistorySeries(
      suffix: metricUnit(json['suffix'] as String),
      points: rawPoints
          .map(
            (Object? point) =>
                MetricHistoryPoint.fromTuple(point as List<Object?>),
          )
          .toList(),
    );
  }
}

class MetricHistoryPage {
  final Duration resolution;
  final DateTime throughAt;
  final String? nextCursor;
  final List<MetricHistorySeries> series;

  const MetricHistoryPage({
    required this.resolution,
    required this.throughAt,
    required this.nextCursor,
    required this.series,
  });

  factory MetricHistoryPage.fromJson(Map<String, Object?> json) {
    final List<Object?> rawSeries = json['series'] as List<Object?>;
    return MetricHistoryPage(
      resolution: Duration(
        milliseconds: (json['actualResolutionMs'] as num).toInt(),
      ),
      throughAt: _at(json, 'throughMs'),
      nextCursor: json['nextCursor'] as String?,
      series: rawSeries
          .map(
            (Object? value) =>
                MetricHistorySeries.fromJson(value as Map<String, Object?>),
          )
          .toList(),
    );
  }

  static DateTime _at(Map<String, Object?> json, String key) =>
      DateTime.fromMillisecondsSinceEpoch((json[key] as num).toInt());
}
