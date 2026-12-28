/// One metric across the live servers, best first ([MetricPolarity]).
library;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/server_live.dart';
import 'metric_polarity.dart';
import 'reading.dart';
import 'sampler_sample.dart';

/// A metric the servers can be compared on, by its sampler id.
typedef ComparableMetric = ({String id, ReactorText label});

const List<ComparableMetric> comparableMetrics = <ComparableMetric>[
  (id: 'ticks-per-second', label: SharedText.overviewTps),
  (id: 'tick-time', label: SharedText.commonTickTime),
  (id: 'players', label: SharedText.commonPlayers),
  (id: 'entities', label: SharedText.commonEntities),
  (id: 'chunks', label: SharedText.commonChunks),
  (id: 'memory-used', label: SharedText.memoryHeapInUse),
  (id: 'incident-score', label: SharedText.commonIncidentScore),
  (id: 'gc-time-percent', label: SharedText.commonGcTime),
  (id: 'player-ping-p95', label: SharedText.commonPingP95),
];

/// One server's reading of the picked metric.
typedef MetricReading = ({String id, String name, SamplerSample sample});

/// The readings of [metricId] on [servers], one per server: an entry paired
/// twice (two tokens) is read once.
List<MetricReading> readMetric(List<FleetServerLive> servers, String metricId) {
  final Set<String> seen = <String>{};
  return <MetricReading>[
    for (final FleetServerLive server in servers)
      if (currentFleetSnapshot(server)?.sampler(metricId)
          case final SamplerSample sample when seen.add(server.serverKey))
        (id: server.id, name: server.name, sample: sample),
  ];
}

/// [readings] of [metricId] best first: lowest first where lower is better.
/// Servers that read the same on screen ("20" and "20") are a tie and stay
/// in name order, so the list does not reshuffle on noise.
List<MetricReading> rankReadings(
  List<MetricReading> readings,
  String metricId,
) => List<MetricReading>.of(readings)
  ..sort((MetricReading a, MetricReading b) {
    if (readingOf(a.sample).text == readingOf(b.sample).text) {
      return a.name.compareTo(b.name);
    }
    final int byValue = MetricPolarity.compareBestFirst(
      metricId,
      a.sample.value,
      b.sample.value,
    );
    return byValue != 0 ? byValue : a.name.compareTo(b.name);
  });

/// The rank of each of [ranked] (from [rankReadings]): a tie shares the
/// rank, and the next one skips past it (1, 1, 3).
List<int> competitionRanks(List<MetricReading> ranked) {
  final List<int> ranks = <int>[];
  for (int index = 0; index < ranked.length; index++) {
    final bool tie =
        index > 0 &&
        readingOf(ranked[index].sample).text ==
            readingOf(ranked[index - 1].sample).text;
    ranks.add(tie ? ranks.last : index + 1);
  }
  return ranks;
}
