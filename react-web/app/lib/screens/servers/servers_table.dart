import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/go_to.dart';
import '../../frame/live_marks.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/ages.dart';
import '../../model/compare.dart';
import '../../model/limits.dart';
import '../../model/metric_polarity.dart';
import '../../model/onset.dart';
import '../../model/reading.dart';
import '../../model/role_info.dart';
import '../../model/sampler_sample.dart';
import '../../plot/small_lines.dart';
import '../../service/happy_eyeballs_client.dart' show RelayPath;
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/standing.dart';
import '../../ui/ui.dart';
import 'server_actions.dart';
import 'server_facts.dart';
import 'server_parts.dart';
import 'servers_model.dart';

/// The saved servers, the ones that need a person first.
class ServersTable extends StatelessWidget {
  const ServersTable(this.model, {super.key});

  final ServersModel model;

  @override
  Widget build(BuildContext context) => Follow<Object>(
    of: <Watchable>[model],
    pick: () => model.tableState,
    builder: (BuildContext context, Object _) => PlaceScroll(
      child: WorkTable<ServerSession>(
        id: 'servers',
        label: reactorText(SharedText.pageFleetServers),
        columns: ServerColumns(model).all,
        rows: model.rows,
        keyOf: (ServerSession row) => row.serverId,
        active: model.edited?.serverId,
        hrefOf: (ServerSession row) =>
            model.console.route.href(nowOf(model.console, row.serverId)),
        onOpen: (ServerSession row) =>
            openPlace(model.console, nowOf(model.console, row.serverId)),
        tools: (ServerSession row) =>
            _tools(row, hovers: PageWindow.of(context).hovers),
        foldsBelow: 640,
        sort: model.sort,
        onSort: model.setSort,
        arrangedBy: (model.tag, model.only, model.compare),
        follows: (ServerSession row) => <Watchable>[
          ...factsOf(model.console, row),
          model.ranks,
          if (model.advanced) model.console.roles,
        ],
        empty: NoneFound(
          '',
          title: reactorText(ServersText.serversNoTag, <String, Object?>{
            'tag': model.tag ?? '',
          }),
          searchId: 'tag',
          clear: () => model.setTag(null),
        ),
      ),
    ),
  );

  List<RowTool> _tools(ServerSession row, {required bool hovers}) {
    final ReactConsole console = model.console;
    final bool ended =
        standingOf(console, row.serverId) == Standing.ended && hovers;
    return <RowTool>[
      RowTool(
        reactorText(SharedText.fleetPairAgain),
        icon: ended ? null : ArcaneIcon.link,
        more: !ended,
        onPressed: () => console.route.go(pairAgain(row)),
      ),
      RowTool(
        reactorText(SharedText.settingsEdit),
        icon: ArcaneIcon.pencil,
        onPressed: () => model.edit(row.serverId),
      ),
      RowTool(
        reactorText(ServersText.serversForget),
        icon: ArcaneIcon.trash2,
        more: true,
        danger: true,
        onPressed: () => forgetServer(console, row.serverId),
      ),
    ];
  }
}

/// The columns by what they say, words before numbers. A metric that the servers are compared by
/// has the one at the end instead of its own.
final class ServerColumns {
  ServerColumns(this.model);

  final ServersModel model;

  ReactConsole get _console => model.console;

  List<TableColumn<ServerSession>> get all => <TableColumn<ServerSession>>[
    TableColumn<ServerSession>(
      'server',
      reactorText(SharedText.commonServer),
      text: (ServerSession row) => row.label,
      look: (ServerSession row) => standingOf(_console, row.serverId),
      cell: (ServerSession row) =>
          ServerName(standingOf(_console, row.serverId), row.label),
      order: (ServerSession row) => row.label.toLowerCase(),
      marked: true,
      width: 150,
      share: 2,
    ),
    TableColumn<ServerSession>(
      'problem',
      reactorText(ServersText.serversProblem),
      text: (ServerSession row) => problemText(_console, row),
      look: (ServerSession row) => standingOf(_console, row.serverId),
      cell: (ServerSession row) => ProblemText(
        problemText(_console, row),
        standingOf(_console, row.serverId),
      ),
      order: (ServerSession row) =>
          '${standingOf(_console, row.serverId).index}'
          '${row.label.toLowerCase()}',
      priority: 3,
      width: 130,
      share: 2,
    ),
    TableColumn<ServerSession>(
      'since',
      reactorText(ServersText.alertsSince),
      text: (ServerSession row) => switch (problemSince(_console, row)) {
        final Onset onset => stampText(onset.at),
        null => '',
      },
      look: (ServerSession row) => problemSince(_console, row)?.exact,
      cell: (ServerSession row) => switch (problemSince(_console, row)) {
        final Onset onset => AgeText.since(onset),
        null => nothing,
      },
      order: (ServerSession row) => problemSince(_console, row)?.at,
      priority: 4,
      width: 84,
    ),
    if (model.advanced) ...<TableColumn<ServerSession>>[_role(), _path()],
    if (model.compare != 'ticks-per-second')
      _metric(
        'tps',
        SharedText.overviewTps,
        'ticks-per-second',
        priority: 2,
        width: 52,
        lined: true,
      ),
    if (model.compare != 'tick-time')
      _metric(
        'tick',
        SharedText.commonTickTime,
        'tick-time',
        priority: 7,
        width: 80,
      ),
    TableColumn<ServerSession>(
      'line',
      reactorText(WatchText.metricsLastMinutes, const <String, Object?>{
        'count': kLiveMinutes,
      }),
      text: (ServerSession _) => '',
      look: (ServerSession row) =>
          identityHashCode(snapshotOf(_console, row.serverId)),
      cell: (ServerSession row) => StyledBox(
        tag: BoxTag.span,
        styles: const <BoxStyle>[_wide],
        children: <Widget>[_line(row, width: null)],
      ),
      priority: 6,
      width: 84,
      share: 2,
      spoken: false,
    ),
    if (model.compare != 'players') _players(),
    if (model.compare != 'memory-used')
      _metric(
        'heap',
        SharedText.memoryHeapInUse,
        'memory-used',
        priority: 8,
        width: 92,
      ),
    if (model.compare case final String metric) _compared(metric),
  ];

  SamplerSample? _sample(ServerSession row, String metric) =>
      snapshotOf(_console, row.serverId)?.sampler(metric);

  static const BoxStyle _wide = BoxStyle(
    display: BoxDisplay.block,
    grow: 1,
    minWidth: Length.zero,
  );

  Widget _line(ServerSession row, {double? width = 64}) {
    final List<double> ticks =
        _sample(row, 'tick-time')?.history ?? const <double>[];
    return ticks.length < 2
        ? nothing
        : TickLine(
            ticks,
            id: 'servers-line-${row.serverId}',
            width: width,
            limit: limitOf('tick-time', _console.alerts.limits) ?? 50,
          );
  }

  /// [lined] draws the line of the tick times before the value where a phone
  /// has no column for it.
  TableColumn<ServerSession> _metric(
    String id,
    ReactorText label,
    String metric, {
    required int priority,
    required double width,
    bool lined = false,
  }) {
    WorkTone tone(ServerSession row) => switch (_sample(row, metric)) {
      final SamplerSample sample => toneOf(
        metric,
        sample.value,
        _console.alerts.limits,
      ),
      null => WorkTone.neutral,
    };
    return TableColumn<ServerSession>(
      id,
      reactorText(label),
      text: (ServerSession row) => switch (_sample(row, metric)) {
        final SamplerSample sample => readingOf(sample).text,
        null => '',
      },
      look: (ServerSession row) => (
        tone(row),
        snapshotOf(_console, row.serverId) == null,
        lined ? identityHashCode(snapshotOf(_console, row.serverId)) : 0,
      ),
      cell: (ServerSession row) {
        final Widget value = _value(row, metric, tone(row));
        return lined ? _Lined(line: () => _line(row), value: value) : value;
      },
      order: (ServerSession row) => _sample(row, metric)?.value,
      priority: priority,
      width: width,
      end: true,
    );
  }

  /// A server that is silent has a mark for the missing value, one that does
  /// not measure it has none.
  Widget _value(ServerSession row, String metric, WorkTone tone) =>
      switch (_sample(row, metric)) {
        final SamplerSample sample => ValueText(readingOf(sample), tone: tone),
        null when snapshotOf(_console, row.serverId) == null => const ValueText(
          Reading.none,
        ),
        null => nothing,
      };

  TableColumn<ServerSession> _players() => TableColumn<ServerSession>(
    'players',
    reactorText(SharedText.commonPlayers),
    text: (ServerSession row) => '${playersOf(_console, row.serverId) ?? ''}',
    look: (ServerSession row) => snapshotOf(_console, row.serverId) == null,
    cell: (ServerSession row) => switch (playersOf(_console, row.serverId)) {
      final int players => PlayerCount(players),
      null => _value(row, 'players', WorkTone.neutral),
    },
    order: (ServerSession row) => playersOf(_console, row.serverId),
    priority: 5,
    width: 64,
    end: true,
  );

  TableColumn<ServerSession> _role() {
    String word(ServerSession row) {
      final RoleInfo? role = roleOf(row);
      return roleWord(role?.role) ?? '';
    }

    return TableColumn<ServerSession>(
      'role',
      reactorText(ServersText.serversRole),
      text: word,
      order: (ServerSession row) => word(row).isEmpty ? null : word(row),
      priority: 9,
      width: 110,
    );
  }

  TableColumn<ServerSession> _path() => TableColumn<ServerSession>(
    'path',
    reactorText(ServersText.serversPath),
    text: pathText,
    order: (ServerSession row) => pathText(row).isEmpty ? null : pathText(row),
    priority: 10,
    width: 150,
  );

  TableColumn<ServerSession> _compared(String metric) {
    final ReactorText label = comparableMetrics
        .firstWhere((ComparableMetric each) => each.id == metric)
        .label;
    return TableColumn<ServerSession>(
      ServersModel.compareColumn,
      reactorText(label),
      tip: switch (MetricPolarity.of(metric)) {
        MetricPolarity.higherIsBetter => reactorText(
          ServersText.serversHigherBetter,
        ),
        MetricPolarity.lowerIsBetter => reactorText(
          ServersText.serversLowerBetter,
        ),
        MetricPolarity.neutral => null,
      },
      text: (ServerSession row) => switch (model.rankedOf(row.serverId)) {
        final Ranked ranked => <String>[
          if (ranked.rank case final int rank) '$rank.',
          ranked.reading.text,
        ].join(' '),
        null => reactorText(SharedText.valueNone),
      },
      look: (ServerSession row) => model.rankedOf(row.serverId),
      cell: (ServerSession row) => _Compared(model.rankedOf(row.serverId)),
      order: (ServerSession row) => switch (model.rankedOf(row.serverId)) {
        // The arrow in the head speaks of the values, not of the ranks.
        final Ranked ranked when model.highestFirst => -ranked.place,
        final Ranked ranked => ranked.place,
        null => null,
      },
      priority: 1,
      width: 180,
      end: true,
    );
  }
}

/// How this browser reaches the server now: "Direct", "Relay", or the relay
/// although the direct way is set up.
String pathText(ServerSession session) => switch (session.activePath) {
  RelayPath.direct => reactorText(ServersText.serversDirect),
  RelayPath.relay => reactorText(
    session.credential.hasDirect
        ? ServersText.serversRelayInstead
        : ServersText.serversRelay,
  ),
  RelayPath.none => '',
};

/// The value of a row, on a phone behind the line that led to it.
class _Lined extends StatelessWidget {
  const _Lined({required this.line, required this.value});

  final Widget Function() line;
  final Widget value;

  @override
  Widget build(BuildContext context) => FoldedRows.of(context)
      ? StyledBox(
          tag: BoxTag.span,
          styles: const <BoxStyle>[markedLine],
          children: <Widget>[line(), value],
        )
      : value;
}

/// The place, a bar and the value of the metric that servers are compared by.
class _Compared extends StatelessWidget {
  const _Compared(this.ranked);

  final Ranked? ranked;

  static const BoxStyle _rank = BoxStyle(
    minWidth: Length.px(18),
    textAlign: TextAlign.end,
  );
  static const BoxStyle _value = BoxStyle(
    minWidth: Length.px(64),
    textAlign: TextAlign.end,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final Ranked? ranked = this.ranked;
    if (ranked == null) return const ValueText(Reading.none);
    final WorkTone tone = toneOfHealth(ranked.reading.level);
    return StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[markedLine],
      children: <Widget>[
        if (ranked.rank case final int rank)
          StyledBox.text(
            '$rank',
            styles: <BoxStyle>[
              _rank,
              BoxStyle(color: c.muted),
            ],
          ),
        WorkMeter(
          ranked.share,
          width: 64,
          tone: tone == WorkTone.neutral ? WorkTone.accent : tone,
        ),
        StyledBox(
          tag: BoxTag.span,
          styles: const <BoxStyle>[_value],
          children: <Widget>[ValueText(ranked.reading, tone: tone)],
        ),
      ],
    );
  }
}
