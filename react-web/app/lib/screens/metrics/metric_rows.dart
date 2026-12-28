/// Which metrics stand in the table, under which name and in which order.
/// Live values never move a row: what is there keeps its place, and what
/// comes later goes under it.
library;

import '../../frame/search_index.dart' show searchWords;
import '../../localization/reactor_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/environment_info.dart';
import '../../model/metric_catalog.dart';
import '../../model/metric_history.dart';
import '../../model/plugin_api_pack.dart';
import '../../model/sampler_sample.dart';
import '../../model/server_snapshot.dart';
import '../../model/units.dart';

/// One metric in the table.
final class MetricLine {
  const MetricLine(
    this.id,
    this.name, {
    this.unit = '',
    this.missing = false,
    this.reason = '',
    this.lastAt,
    this.onMap = false,
  });

  final String id;
  final String name;

  /// For the search and the unit column.
  final String unit;

  /// The server has no reading.
  final bool missing;

  /// Why, in the words of the server.
  final String reason;

  /// When a [missing] one was stored last.
  final DateTime? lastAt;

  /// The map may show where its values come from.
  final bool onMap;

  /// Everything that shows besides the values.
  String get shape => <Object?>[
    id,
    name,
    unit,
    missing,
    reason,
    lastAt?.millisecondsSinceEpoch,
  ].join('\t');

  /// Whether every one of [words] is in it or in the [heading] over it.
  bool matches(List<String> words, String heading) {
    final String all = '$name $id $unit $heading'.toLowerCase();
    return words.every(all.contains);
  }
}

final class MetricHeading {
  const MetricHeading(
    this.id,
    this.group,
    this.title,
    this.lines, {
    this.folds = false,
  });

  final String id;
  final MetricGroup group;

  /// Null for the first rows of a group.
  final String? title;
  final List<MetricLine> lines;

  /// It is closed until a person opens it.
  final bool folds;
}

/// The id of the row of a disk [mount]. The samplers of a server have none
/// with a colon.
String mountId(String mount) => '$_mounts$mount';

const String _mounts = 'mount:';

/// The order in which things were first seen in this visit.
final class FirstSeen {
  final Map<String, List<String>> _seen = <String, List<String>>{};

  void forget() => _seen.clear();

  /// [now] with what is known already in its old order, at most [atMost].
  List<String> order(String key, Iterable<String> now, {int? atMost}) {
    final Set<String> there = now.toSet();
    final List<String> known = _seen[key] ??= <String>[];
    known.addAll(there.where((String id) => !known.contains(id)));
    final Iterable<String> kept = known.where(there.contains);
    return (atMost == null ? kept : kept.take(atMost)).toList();
  }

  /// Whether [id] was ever worth a row, which it then keeps.
  bool once(String id, {required bool now}) {
    final List<String> known = _seen['once'] ??= <String>[];
    if (now && !known.contains(id)) known.add(id);
    return known.contains(id);
  }
}

/// "disk-write-rate" as "Disk write rate", for a metric that the server gives
/// no name.
String nameOfId(String id) {
  final String words = id.replaceAll('-', ' ');
  return words.isEmpty ? id : words[0].toUpperCase() + words.substring(1);
}

/// What a percentile is called beside the line that it belongs to: "P95" for
/// `tick-ms-p95`. Null for any other sampler.
String? percentileOf(String id) =>
    RegExp(r'-(p\d\d)$').firstMatch(id)?.group(1)!.toUpperCase();

/// Everything that the rows are made of.
final class MetricSource {
  MetricSource({
    required this.snapshot,
    required this.seen,
    this.modded = false,
    this.catalog = const <MetricHistoryDescriptor>[],
    this.packs = const <PluginApiPack>[],
    this.mounts = const <EnvironmentMount>[],
    this.measured = const <String>{},
    this.kept = const <String>{},
  });

  final ServerSnapshot snapshot;
  final FirstSeen seen;
  final bool modded;
  final List<MetricHistoryDescriptor> catalog;
  final List<PluginApiPack> packs;
  final List<EnvironmentMount> mounts;

  /// Samplers that the host facts stand in for.
  final Set<String> measured;

  /// What a person has picked. Those rows show without Advanced as well.
  final Set<String> kept;

  late final Map<String, MetricHistoryDescriptor> _stored =
      <String, MetricHistoryDescriptor>{
        for (final MetricHistoryDescriptor entry in catalog) entry.id: entry,
      };
  late final Set<String> _packed = <String>{
    for (final PluginApiPack pack in packs)
      for (final PluginApiMetric metric in pack.metrics) metric.samplerId,
  };

  bool _has(String id) => snapshot.sampler(id) != null || measured.contains(id);

  MetricLine _line(MetricRow row, {String? name, String? reason}) {
    final SamplerSample? sample = snapshot.sampler(row.id);
    final MetricHistoryDescriptor? entry = _stored[row.id];
    final bool there = _has(row.id);
    final String shown = name ?? row.name(sample, modded: modded);
    return MetricLine(
      row.id,
      shown != row.id
          ? shown
          : entry != null
          ? labelWithoutUnit(entry.name, entry.suffix)
          : nameOfId(row.id),
      unit: sample?.suffix ?? entry?.suffix ?? '',
      missing: !there,
      reason: there ? '' : reason ?? entry?.unavailableReason ?? '',
      lastAt: !there && entry != null && entry.hasSamples ? entry.lastAt : null,
      onMap: row.onMap,
    );
  }

  /// One metric under its full name, also one that no row has.
  MetricLine lineOf(String id) {
    for (final EnvironmentMount mount in mounts) {
      if (mountId(mount.mount) != id) continue;
      return MetricLine(
        id,
        '${reactorText(WatchText.environmentDisk)} ${_mountName(mount)}',
      );
    }
    final MetricRow row = metricRow(id);
    if (_shortNames.contains(id)) {
      final MetricGroup group = metricGroupOf(id);
      final ReactorText? over = kMetricGroups[group]!
          .where((MetricSection section) => section.rows.contains(row))
          .firstOrNull
          ?.title;
      return _line(
        row,
        name:
            '${over == null ? group.title(modded: modded) : reactorText(over)}: '
            '${row.name(null, modded: modded)}',
      );
    }
    return _line(row);
  }

  /// The group that shows [id] on this server.
  MetricGroup groupOf(String id) => id.startsWith(_mounts)
      ? MetricGroup.host
      : _packed.contains(id)
      ? MetricGroup.plugins
      : metricGroupOf(id);

  /// The headings of [group]. Without [advanced] what an operator looks at.
  List<MetricHeading> headings(MetricGroup group, {required bool advanced}) =>
      switch (group) {
        MetricGroup.all => <MetricHeading>[
          for (final MetricGroup each in MetricGroup.values)
            if (each != MetricGroup.all) ...headings(each, advanced: advanced),
        ],
        _ when group.advanced && !advanced => <MetricHeading>[
          for (final MetricHeading heading in headings(group, advanced: true))
            MetricHeading(heading.id, group, heading.title, <MetricLine>[
              for (final MetricLine line in heading.lines)
                if (kept.contains(line.id)) line,
            ]),
        ],
        MetricGroup.plugins => _plugins(advanced: advanced),
        MetricGroup.other => _other(),
        _ => _fixed(group, advanced: advanced),
      }.where((MetricHeading each) => each.lines.isNotEmpty).toList();

  List<MetricHeading> _fixed(MetricGroup group, {required bool advanced}) =>
      <MetricHeading>[
        for (final (int index, MetricSection section)
            in kMetricGroups[group]!.indexed) ...<MetricHeading>[
          MetricHeading(
            '${group.name}-$index',
            group,
            switch (section.title) {
              final ReactorText title => reactorText(title),
              null => null,
            },
            <MetricLine>[
              if (_holdsDisks(section))
                for (final EnvironmentMount mount in mounts)
                  if (!mount.isSystem) _mount(mount),
              for (final MetricRow row in section.rows)
                if (_shows(row, advanced: advanced)) _line(row),
              for (final String id in seen.order(
                '${group.name}-$index',
                samplersWithPrefix(
                  snapshot,
                  section.prefixes,
                ).map((SamplerSample sample) => sample.id),
                atMost: section.atMost,
              ))
                _line(metricRow(id)),
            ],
          ),
          if (advanced && _holdsDisks(section))
            MetricHeading(
              kSystemMounts,
              group,
              reactorText(WatchText.environmentSystemMounts),
              <MetricLine>[
                for (final EnvironmentMount mount in mounts)
                  if (mount.isSystem) _mount(mount),
              ],
              folds: true,
            ),
        ],
      ];

  static bool _holdsDisks(MetricSection section) =>
      section.rows.any((MetricRow row) => row.id == _usable);

  static const String _usable = 'disk-usable';

  bool _shows(MetricRow row, {required bool advanced}) {
    if (row.id == _usable && mounts.isNotEmpty) return false;
    if (advanced || kept.contains(row.id)) return true;
    if (row.advanced || !_has(row.id)) return false;
    return !row.onlyProblems ||
        seen.once(row.id, now: (snapshot.sampler(row.id)?.value ?? 0) > 0);
  }

  static MetricLine _mount(EnvironmentMount mount) =>
      MetricLine(mountId(mount.mount), _mountName(mount));

  static String _mountName(EnvironmentMount mount) =>
      mount.mount.isEmpty ? mount.name : mount.mount;

  List<MetricHeading> _plugins({required bool advanced}) => <MetricHeading>[
    for (final MapEntry<String, List<SamplerSample>> plugin
        in availableIntegrationSamples(snapshot).entries)
      MetricHeading(
        'plugin-${plugin.key}',
        MetricGroup.plugins,
        plugin.key,
        <MetricLine>[
          for (final SamplerSample sample in plugin.value)
            if (!_packed.contains(sample.id))
              _line(
                MetricRow(sample.id),
                name: withoutPluginName(
                  labelWithoutUnit(sample.name, sample.suffix),
                  plugin.key,
                ),
              ),
        ],
      ),
    for (final PluginApiPack pack in packs)
      MetricHeading(
        'pack-${pack.id}',
        MetricGroup.plugins,
        pack.name.isEmpty ? pack.id : pack.name,
        <MetricLine>[
          for (final PluginApiMetric metric in pack.metrics)
            if (advanced ||
                _has(metric.samplerId) ||
                kept.contains(metric.samplerId))
              _line(
                MetricRow(metric.samplerId),
                name: metric.displayName.isEmpty
                    ? null
                    : withoutPluginName(metric.displayName, pack.targetPlugin),
                reason: metric.availabilityReason,
              ),
        ],
      ),
  ];

  /// What no group shows, and what only the history still knows.
  List<MetricHeading> _other() => <MetricHeading>[
    MetricHeading('other', MetricGroup.other, null, <MetricLine>[
      for (final String id in seen.order('other', <String>[
        for (final SamplerSample sample in otherSamples(
          snapshot,
          packs: _packed,
        ))
          sample.id,
        for (final MetricHistoryDescriptor entry in catalog)
          if (entry.hasSamples &&
              !_has(entry.id) &&
              !_packed.contains(entry.id) &&
              !_fixedIds.contains(entry.id))
            entry.id,
      ]))
        _line(MetricRow(id)),
    ]),
  ];

  /// The rows with every word of [query] in every group. Whoever types a name
  /// means it, so Simple finds those of Advanced as well.
  List<MetricHeading> found(String query, {required bool advanced}) {
    final List<String> words = searchWords(query);
    return <MetricHeading>[
      for (final MetricHeading heading in headings(
        MetricGroup.all,
        advanced: true,
      ))
        MetricHeading(heading.id, heading.group, heading.title, <MetricLine>[
          for (final MetricLine line in heading.lines)
            if (line.matches(words, heading.title ?? '') &&
                (advanced || !line.missing || line.lastAt != null))
              line,
        ]),
    ].where((MetricHeading each) => each.lines.isNotEmpty).toList();
  }

  /// How many rows of [group] only Advanced shows.
  int hidden(MetricGroup group) =>
      _count(headings(group, advanced: true)) -
      _count(headings(group, advanced: false));

  static int _count(List<MetricHeading> headings) =>
      <int>[for (final MetricHeading heading in headings) heading.lines.length]
          .fold(0, (int all, int some) => all + some);
}

/// Rows whose name only says enough under its heading, such as "Read".
const Set<String> _shortNames = <String>{
  'memory-used',
  'memory-free',
  'memory-used-after-gc',
  'disk-read-rate',
  'disk-write-rate',
  'network-receive-rate',
  'network-send-rate',
  'chunks-loaded',
  'chunks-generated',
  'react-async-tick-time',
  'react-sync-tick-time',
  'react-jobs-queue',
  'react-job-queue-time',
  'react-job-budget',
};

final Set<String> _fixedIds = <String>{
  for (final List<MetricSection> sections in kMetricGroups.values)
    for (final MetricSection section in sections)
      for (final MetricRow row in section.rows) row.id,
};

/// The heading of the mounts that belong to the system.
const String kSystemMounts = 'system-mounts';
