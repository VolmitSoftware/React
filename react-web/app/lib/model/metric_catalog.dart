/// Where every value of a server stands in Metrics: its group, heading and
/// name, and the lines that belong to it in the chart.
library;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../localization/text/watch_text.dart';
import 'sampler_sample.dart';
import 'server_snapshot.dart';
import 'units.dart';

enum MetricGroup {
  ticks(SharedText.pagePerformanceTicks),
  memory(SharedText.memoryTitle),
  host(SharedText.pagePerformanceHost),
  world(SharedText.metricsGroupWorld),
  players(SharedText.commonPlayers),
  plugins(SharedText.pagePluginsTitle),
  react(null),
  other(SharedText.chartOther),

  /// Every group under its heading.
  all(SharedText.commonAll);

  const MetricGroup(this._title);

  final ReactorText? _title;

  /// [modded] servers call their add-ons mods.
  String title({required bool modded}) => switch (_title) {
    null => 'React',
    final ReactorText _ when this == plugins && modded => reactorText(
      SharedText.pageModsTitle,
    ),
    final ReactorText text => reactorText(text),
  };

  /// Groups that only Advanced shows.
  bool get advanced => this == react || this == other;
}

/// How a row draws its value as a share of a whole.
enum MetricMeter { percent, ofHeap, ofMemory }

final class MetricRow {
  const MetricRow(
    this.id, {
    this.label,
    this.moddedLabel,
    this.companions = const <String>[],
    this.details = const <String>[],
    this.advanced = false,
    this.onlyProblems = false,
    this.onMap = false,
    this.meter,
  });

  /// The id of the sampler.
  final String id;

  /// Null: the name the server gives it.
  final ReactorText? label;

  /// Takes the place of [label] where add-ons are mods.
  final ReactorText? moddedLabel;

  /// Samplers drawn in the same chart, and the ones Advanced adds dashed.
  final List<String> companions;
  final List<String> details;
  final bool advanced;

  /// Simple shows the row only while its value is above zero.
  final bool onlyProblems;

  /// The map may have a heatmap of this name.
  final bool onMap;
  final MetricMeter? meter;

  String name(SamplerSample? sample, {required bool modded}) {
    final ReactorText? text = modded ? moddedLabel ?? label : label;
    if (text != null) return reactorText(text);
    return sample == null ? id : labelWithoutUnit(sample.name, sample.suffix);
  }
}

final class MetricSection {
  const MetricSection({
    this.title,
    this.rows = const <MetricRow>[],
    this.prefixes = const <String>[],
    this.atMost,
  });

  final ReactorText? title;
  final List<MetricRow> rows;

  /// Adds every published sampler whose id starts with one of these, the
  /// largest value first, at most [atMost] of them.
  final List<String> prefixes;
  final int? atMost;
}

const List<String> _heap = <String>[
  'memory-used',
  'memory-free',
  'memory-used-after-gc',
];

/// Plugins and Other have no fixed rows: [availableIntegrationSamples] and
/// [otherSamples] find theirs.
const Map<MetricGroup, List<MetricSection>>
kMetricGroups = <MetricGroup, List<MetricSection>>{
  MetricGroup.ticks: <MetricSection>[
    MetricSection(
      rows: <MetricRow>[
        MetricRow('ticks-per-second', label: SharedText.overviewTps),
        MetricRow(
          'tick-time',
          label: SharedText.commonTickTime,
          details: <String>['tick-ms-p50', 'tick-ms-p95', 'tick-ms-p99'],
        ),
        MetricRow('top-world-mspt', label: SharedText.commonTopWorldMspt),
        MetricRow('per-world-tick-time', advanced: true),
        MetricRow('tick-ms-p50', advanced: true),
        MetricRow('tick-ms-p95', advanced: true),
        MetricRow('tick-ms-p99', advanced: true),
        MetricRow(
          'tick-spike-rate',
          label: SharedText.performanceSpikeRate,
          advanced: true,
        ),
        MetricRow(
          'top-chunk-cost',
          label: SharedText.commonTopChunkCost,
          advanced: true,
        ),
        MetricRow(
          'incident-score',
          label: SharedText.commonIncidentScore,
          advanced: true,
        ),
        MetricRow(
          'scheduler-backlog',
          label: WatchText.incidentsBacklog,
          advanced: true,
        ),
        MetricRow(
          'backlog-growth-rate',
          label: WatchText.incidentsBacklogGrowth,
          advanced: true,
        ),
        MetricRow(
          'event-time',
          label: SharedText.commonEventTime,
          advanced: true,
        ),
        MetricRow(
          'event-handles-per-tick',
          label: SharedText.eventsHandlesPerTick,
          advanced: true,
        ),
        MetricRow(
          'events-listeners',
          label: SharedText.eventsListeners,
          advanced: true,
        ),
      ],
    ),
  ],
  MetricGroup.memory: <MetricSection>[
    MetricSection(
      rows: <MetricRow>[
        MetricRow(
          'memory-used',
          label: SharedText.memoryUsed,
          companions: _heap,
          meter: MetricMeter.ofHeap,
        ),
        MetricRow(
          'jvm-heap-utilization',
          label: SharedText.memoryHeapInUse,
          meter: MetricMeter.percent,
        ),
        MetricRow('gc-time-percent', label: SharedText.commonGcTime),
        MetricRow(
          'memory-used-after-gc',
          label: SharedText.memoryAfterGc,
          companions: _heap,
          advanced: true,
        ),
        MetricRow(
          'memory-free',
          label: SharedText.memoryFree,
          companions: _heap,
          advanced: true,
        ),
        MetricRow(
          'gc-pause-p95',
          label: SharedText.memoryGcPauseP95,
          advanced: true,
        ),
        // The plugin's "memory-pressure" is what the server allocates per
        // second, not how full the heap is.
        MetricRow(
          'memory-pressure',
          label: SharedText.memoryAllocation,
          advanced: true,
        ),
        MetricRow('jvm-heap-max', advanced: true),
        MetricRow('jvm-heap-committed', advanced: true),
        MetricRow('jvm-nonheap-used', advanced: true),
        MetricRow('jvm-direct-buffer-bytes', advanced: true),
        MetricRow('jvm-direct-buffer-count', advanced: true),
      ],
    ),
  ],
  MetricGroup.host: <MetricSection>[
    MetricSection(
      rows: <MetricRow>[
        MetricRow(
          'processor-process-load',
          label: SharedText.commonProcessLoad,
          meter: MetricMeter.percent,
        ),
        MetricRow(
          'processor-system-load',
          label: SharedText.internalsSystemLoad,
          meter: MetricMeter.percent,
        ),
        MetricRow(
          'processor-outside',
          label: SharedText.internalsOutsideLoad,
          meter: MetricMeter.percent,
          advanced: true,
        ),
        MetricRow('physical-memory-used', meter: MetricMeter.ofMemory),
        MetricRow('physical-memory-free'),
      ],
    ),
    MetricSection(
      title: WatchText.environmentDisk,
      rows: <MetricRow>[
        // Stands in where the server lists no mounts of its own.
        MetricRow('disk-usable'),
        MetricRow(
          'disk-read-rate',
          label: SharedText.environmentRead,
          companions: <String>['disk-read-rate', 'disk-write-rate'],
        ),
        MetricRow(
          'disk-write-rate',
          label: SharedText.environmentWrite,
          companions: <String>['disk-read-rate', 'disk-write-rate'],
        ),
      ],
    ),
    MetricSection(
      title: WatchText.environmentNetwork,
      rows: <MetricRow>[
        MetricRow(
          'network-receive-rate',
          label: SharedText.environmentReceived,
          companions: <String>['network-receive-rate', 'network-send-rate'],
        ),
        MetricRow(
          'network-send-rate',
          label: SharedText.environmentSent,
          companions: <String>['network-receive-rate', 'network-send-rate'],
        ),
        MetricRow('network-receive-drops', onlyProblems: true),
        MetricRow('network-receive-errors', onlyProblems: true),
        MetricRow('network-send-errors', onlyProblems: true),
      ],
    ),
    MetricSection(
      title: WatchText.environmentModTraffic,
      prefixes: <String>['network-out-', 'network-in-'],
    ),
  ],
  MetricGroup.world: <MetricSection>[
    MetricSection(
      title: SharedText.chunksTitle,
      rows: <MetricRow>[
        MetricRow('chunks', label: SharedText.commonChunks),
        MetricRow('chunks-loaded', label: SharedText.chunksLoadedPerSecond),
        MetricRow(
          'chunks-generated',
          label: SharedText.chunksGeneratedPerSecond,
        ),
        MetricRow(
          'chunk-load-listener-ms',
          label: SharedText.chunksLoadListenerTime,
          companions: <String>[
            'chunk-load-listener-ms',
            'chunk-gen-listener-ms',
          ],
        ),
        MetricRow(
          'chunk-gen-listener-ms',
          label: SharedText.chunksGenListenerTime,
          companions: <String>[
            'chunk-load-listener-ms',
            'chunk-gen-listener-ms',
          ],
        ),
        MetricRow('worlds'),
        MetricRow('chunks-force-loaded'),
        MetricRow('chunk-tickets'),
        MetricRow('chunk-unloads'),
        MetricRow(
          'world-save-event-interval',
          label: SharedText.chunksWorldSaveEventInterval,
        ),
        MetricRow('pdc-write-batcher', label: SharedText.chunksPdcBatcher),
      ],
    ),
    MetricSection(
      title: SharedText.chunksLoaders,
      prefixes: <String>['chunk-loader-'],
    ),
    MetricSection(
      title: SharedText.chunksWorldgenByMod,
      prefixes: <String>['worldgen-mod-'],
      atMost: 8,
    ),
    MetricSection(
      title: SharedText.chunksWorldgenSteps,
      rows: <MetricRow>[
        MetricRow('worldgen-step-structure-starts'),
        MetricRow('worldgen-step-biomes'),
        MetricRow('worldgen-step-noise'),
        MetricRow('worldgen-step-surface'),
        MetricRow('worldgen-step-carvers'),
        MetricRow('worldgen-step-features'),
      ],
    ),
    MetricSection(
      title: SharedText.entitiesTitle,
      rows: <MetricRow>[
        MetricRow('entities', label: SharedText.commonEntities),
        MetricRow('entity-ai-active-count', label: SharedText.entitiesAiActive),
        MetricRow('entities-spawns', label: SharedText.entitiesSpawnsPerSecond),
        MetricRow('entities-animals'),
        MetricRow('entities-hostile'),
        MetricRow('villagers'),
        MetricRow('ground-items'),
        MetricRow('projectiles'),
        MetricRow('block-entities'),
        MetricRow('block-entities-ticking'),
        MetricRow('physics-entities'),
        MetricRow('spawner-spawns'),
      ],
    ),
    MetricSection(
      title: SharedText.mechanicsTitle,
      rows: <MetricRow>[
        MetricRow('redstone', label: SharedText.commonRedstone),
        MetricRow('redstone-burst-rate', label: SharedText.mechanicsBurstRate),
        MetricRow(
          'redstone-event-span',
          label: SharedText.mechanicsRedstoneEventSpan,
        ),
        MetricRow('hopper', label: SharedText.commonHoppers),
        MetricRow(
          'hopper-event-span',
          label: SharedText.mechanicsHopperEventSpan,
        ),
        MetricRow(
          'hopper-chain-coalescing',
          label: SharedText.mechanicsChainCoalescing,
        ),
        MetricRow('physics', label: SharedText.commonPhysics),
        MetricRow(
          'physics-event-span',
          label: SharedText.mechanicsPhysicsEventSpan,
        ),
        MetricRow('fluid', label: SharedText.commonFluid),
        MetricRow(
          'fluid-event-span',
          label: SharedText.mechanicsFluidEventSpan,
        ),
      ],
    ),
    MetricSection(
      title: SharedText.metricsSavedWork,
      rows: <MetricRow>[
        MetricRow(
          'crop-fast-forward',
          label: SharedText.mechanicsCropFastForward,
        ),
        MetricRow(
          'lazy-gravity-skipped',
          label: SharedText.mechanicsLazyGravitySkipped,
        ),
        MetricRow(
          'spawner-light-cache-skipped',
          label: SharedText.mechanicsSpawnerLightCacheSkipped,
        ),
        MetricRow(
          'explosion-packet-reduction',
          label: SharedText.mechanicsExplosionPacketReduction,
        ),
      ],
    ),
    MetricSection(
      title: SharedText.metricsHotSpots,
      rows: <MetricRow>[
        MetricRow(
          'entity-pressure-heatmap',
          label: SharedText.heatmapsEntityPressure,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'chunk-load-gen-cost-map',
          label: SharedText.heatmapsChunkLoadGenCost,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'chunk-sampler-map',
          label: SharedText.heatmapsChunkSampler,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'redstone-activity-heatmap',
          label: SharedText.heatmapsRedstoneActivity,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'hopper-container-throughput-map',
          label: SharedText.heatmapsHopperThroughput,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'tick-spike-origin-replay-map',
          label: SharedText.heatmapsTickSpikeOrigin,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'plugin-event-impact-pie-map',
          label: SharedText.heatmapsEventImpactPie,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'plugin-event-impact-list-map',
          label: SharedText.heatmapsEventImpactList,
          moddedLabel: SharedText.heatmapsEventImpactListMods,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'iris-biome-chunk-share-pie-map',
          label: SharedText.heatmapsIrisBiomeShare,
          advanced: true,
          onMap: true,
        ),
        MetricRow(
          'iris-world-chunk-share-pie-map',
          label: SharedText.heatmapsIrisWorldShare,
          advanced: true,
          onMap: true,
        ),
      ],
    ),
  ],
  MetricGroup.players: <MetricSection>[
    MetricSection(
      rows: <MetricRow>[
        MetricRow('players', label: SharedText.commonPlayers),
        MetricRow('player-ping-p95', label: SharedText.commonPingP95),
        MetricRow('ping-jitter', label: SharedText.entitiesPingJitter),
        MetricRow('player-joins-rate'),
        MetricRow('player-quits-rate'),
        MetricRow('players-unique-24h'),
      ],
    ),
  ],
  MetricGroup.react: <MetricSection>[
    MetricSection(
      title: SharedText.internalsReactTickTime,
      rows: <MetricRow>[
        MetricRow(
          'react-async-tick-time',
          label: SharedText.internalsAsync,
          companions: <String>['react-async-tick-time', 'react-sync-tick-time'],
          advanced: true,
        ),
        MetricRow(
          'react-sync-tick-time',
          label: SharedText.internalsSync,
          companions: <String>['react-async-tick-time', 'react-sync-tick-time'],
          advanced: true,
        ),
      ],
    ),
    MetricSection(
      title: SharedText.internalsJobs,
      rows: <MetricRow>[
        MetricRow(
          'react-jobs-queue',
          label: SharedText.commonQueue,
          advanced: true,
        ),
        MetricRow(
          'react-job-queue-time',
          label: SharedText.commonQueueTime,
          advanced: true,
        ),
        MetricRow(
          'react-job-budget',
          label: SharedText.commonBudget,
          advanced: true,
        ),
      ],
    ),
    MetricSection(
      title: SharedText.internalsTelemetryPipeline,
      rows: <MetricRow>[
        MetricRow('react-history-writer-queue', advanced: true),
        MetricRow('react-history-writer-capacity', advanced: true),
        MetricRow('react-history-dropped-snapshots', advanced: true),
        MetricRow('react-history-drop-rate', advanced: true),
        MetricRow('react-history-persist-lag', advanced: true),
        MetricRow('react-history-storage-operational', advanced: true),
        MetricRow('react-history-storage-error', advanced: true),
        MetricRow('react-history-capture-ms', advanced: true),
        MetricRow('react-history-write-ms', advanced: true),
        MetricRow('react-history-disk-bytes', advanced: true),
        MetricRow('react-history-wal-bytes', advanced: true),
        MetricRow('react-samplers-registered', advanced: true),
        MetricRow('react-samplers-available', advanced: true),
        MetricRow('react-samplers-unavailable', advanced: true),
        MetricRow('react-samplers-failed', advanced: true),
        MetricRow('react-published-metrics-accepted', advanced: true),
        MetricRow('react-published-metrics-dropped', advanced: true),
      ],
    ),
    MetricSection(
      title: SharedText.internalsWebTelemetry,
      rows: <MetricRow>[
        MetricRow('react-websocket-sessions', advanced: true),
        MetricRow('react-websocket-coalesced-frames', advanced: true),
      ],
    ),
    MetricSection(
      title: SharedText.internalsJvmRuntime,
      rows: <MetricRow>[
        MetricRow('jvm-threads', advanced: true),
        MetricRow('jvm-loaded-classes', advanced: true),
        MetricRow('jvm-gc-collections-rate', advanced: true),
        MetricRow('jvm-process-uptime', advanced: true),
      ],
    ),
  ],
};

final Map<String, (MetricGroup, MetricRow)> _rows =
    <String, (MetricGroup, MetricRow)>{
      for (final MapEntry<MetricGroup, List<MetricSection>> group
          in kMetricGroups.entries)
        for (final MetricSection section in group.value)
          for (final MetricRow row in section.rows) row.id: (group.key, row),
    };

/// The fixed row of [id], or one that shows the server's name for it.
MetricRow metricRow(String id) => _rows[id]?.$2 ?? MetricRow(id);

/// The group whose tab shows [id].
MetricGroup metricGroupOf(String id) {
  if (_rows[id] case (final MetricGroup group, MetricRow _)) return group;
  for (final MapEntry<MetricGroup, List<MetricSection>> group
      in kMetricGroups.entries) {
    for (final MetricSection section in group.value) {
      if (section.prefixes.any(id.startsWith)) return group.key;
    }
  }
  return _integrations.keys.any(id.startsWith)
      ? MetricGroup.plugins
      : MetricGroup.other;
}

/// How far the meter of [row] is filled, 0 to 1. Null without a meter or
/// without the values for it.
double? meterShare(MetricRow row, ServerSnapshot snapshot) {
  final SamplerSample? sample = snapshot.sampler(row.id);
  final MetricMeter? meter = row.meter;
  if (sample == null || meter == null) return null;
  final double? share = switch (meter) {
    MetricMeter.percent => sample.value / 100,
    MetricMeter.ofHeap => switch (snapshot.sampler('jvm-heap-utilization')) {
      final SamplerSample heap => heap.value / 100,
      null => _part(sample.value, snapshot.sampler('jvm-heap-max')?.value),
    },
    MetricMeter.ofMemory => _part(sample.value, switch (snapshot.sampler(
      'physical-memory-free',
    )) {
      final SamplerSample free => sample.value + free.value,
      null => null,
    }),
  };
  return share?.clamp(0.0, 1.0);
}

double? _part(double value, double? whole) =>
    whole == null || whole <= 0 ? null : value / whole;

/// The published samplers whose id starts with one of [prefixes], largest
/// reading first.
List<SamplerSample> samplersWithPrefix(
  ServerSnapshot snapshot,
  List<String> prefixes,
) => <SamplerSample>[
  for (final SamplerSample sample in snapshot.byId.values)
    if (sample.available && prefixes.any(sample.id.startsWith)) sample,
]..sort((SamplerSample a, SamplerSample b) => b.value.compareTo(a.value));

/// What the prefixes of [section] find on this server.
List<SamplerSample> foundSamples(
  MetricSection section,
  ServerSnapshot snapshot,
) {
  if (section.prefixes.isEmpty) return const <SamplerSample>[];
  final List<SamplerSample> found = samplersWithPrefix(
    snapshot,
    section.prefixes,
  );
  final int? atMost = section.atMost;
  return atMost == null ? found : found.take(atMost).toList();
}

const Map<String, String> _integrations = <String, String>{
  'adapt-': 'Adapt',
  'animus-': 'Animus',
  'biletools-': 'BileTools',
  'gloss-': 'Gloss',
  'hiddenore-': 'HiddenOre',
  'iris-': 'Iris',
  'wormholes-': 'Wormholes',
};

/// The available samplers of each detected plugin, by plugin name, sorted
/// by sampler name; plugins without a reading are left out.
Map<String, List<SamplerSample>> availableIntegrationSamples(
  ServerSnapshot snapshot,
) {
  final Map<String, List<SamplerSample>> samples =
      <String, List<SamplerSample>>{
        for (final String name in _integrations.values) name: <SamplerSample>[],
      };
  for (final SamplerSample sample in snapshot.byId.values) {
    // A fixed row wins: the Iris maps stand with the other hot spots.
    if (!sample.available || _rows.containsKey(sample.id)) continue;
    for (final MapEntry<String, String> integration in _integrations.entries) {
      if (sample.id.startsWith(integration.key)) {
        samples[integration.value]!.add(sample);
        break;
      }
    }
  }
  samples.removeWhere((String name, List<SamplerSample> values) {
    values.sort(
      (SamplerSample left, SamplerSample right) =>
          left.name.compareTo(right.name),
    );
    return values.isEmpty;
  });
  return samples;
}

/// [name] without a leading [plugin] ("Iris Pregen Queue" under Iris reads
/// "Pregen Queue").
String withoutPluginName(String name, String plugin) {
  final String prefix = '${plugin.toLowerCase()} ';
  return name.toLowerCase().startsWith(prefix) && name.length > prefix.length
      ? name.substring(prefix.length)
      : name;
}

/// Published samplers that no group shows, by name. [packs] holds the ones
/// that stand under their API pack.
List<SamplerSample> otherSamples(
  ServerSnapshot snapshot, {
  Set<String> packs = const <String>{},
}) {
  final Set<String> shown = <String>{
    ..._rows.keys,
    ...packs,
    for (final List<MetricSection> sections in kMetricGroups.values)
      for (final MetricSection section in sections)
        for (final SamplerSample sample in foundSamples(section, snapshot))
          sample.id,
    for (final List<SamplerSample> samples in availableIntegrationSamples(
      snapshot,
    ).values)
      for (final SamplerSample sample in samples) sample.id,
  };
  return <SamplerSample>[
    for (final SamplerSample sample in snapshot.byId.values)
      if (sample.available && !shown.contains(sample.id)) sample,
  ]..sort((SamplerSample a, SamplerSample b) => a.name.compareTo(b.name));
}
