import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/alert.dart';
import '../model/limits.dart';
import '../model/sampler_sample.dart';
import '../model/server_snapshot.dart';
import '../plot/small_lines.dart';
import '../routes/place.dart';
import '../screens/servers/servers_model.dart' show ServersModel;
import '../state/server_live.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../state/standing.dart';
import '../ui/follow.dart';
import '../ui/marks.dart';
import '../ui/reading.dart';
import 'go_to.dart';
import 'live_marks.dart';
import 'server_spots.dart';
import 'side_figure.dart';

/// "All servers" and a row for each of them.
class ServerRows extends StatefulWidget {
  const ServerRows({this.query = '', super.key});

  final String query;

  @override
  State<ServerRows> createState() => _ServerRowsState();
}

class _ServerRowsState extends State<ServerRows> {
  final Map<String, bool> _folds = <String, bool>{};

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<String>(
      of: <Watchable>[console.fleet, console.route],
      pick: () => <String>[
        // The links lead to the same place of another server.
        '${placeOn(console, '')}',
        console.stage.server?.key ?? '${console.route.place.runtimeType}',
        for (final ServerSession session in console.fleet.sessions)
          '${session.key} ${session.label}',
      ].join('\n'),
      builder: (BuildContext context, String _) => WorkList(
        label: reactorText(SharedText.pageFleetServers),
        children: <Widget>[
          if (widget.query.isEmpty && console.fleet.sessions.isNotEmpty)
            _AllRow(
              active: switch (console.route.place) {
                ServersPlace() || AlertsPlace() => true,
                _ => false,
              },
            ),
          for (final ServerSpot spot in serverSpots(
            console.fleet.sessions,
            folds: _folds,
            shown: console.stage.server?.serverId,
            query: widget.query,
          ))
            _ServerRow(
              spot,
              key: ValueKey<String>(spot.session.key),
              name: spot.session.label,
              active: identical(spot.session, console.stage.server),
              place: placeOn(console, spot.session.serverId),
              onFold: (bool open) =>
                  setState(() => _folds[spot.session.serverId] = open),
            ),
        ],
      ),
    );
  }
}

class _AllRow extends StatelessWidget {
  const _AllRow({required this.active});

  final bool active;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(int, AlertSeverity?)>(
      of: <Watchable>[console.alerts],
      pick: () => (console.alerts.open.length, console.alerts.worstOf()),
      builder: (BuildContext context, (int, AlertSeverity?) open) => WorkRow(
        id: 'server-all',
        name: reactorText(SharedText.shellAllServers),
        leading: ArcaneIcon.network(size: IconSize.sm),
        active: active,
        href: console.route.href(const ServersPlace()),
        onTap: () => openPlace(console, const ServersPlace()),
        marks: <Widget>[
          if (open.$1 > 0)
            SideFigure.count(
              open.$1,
              tone: toneOfSeverity(open.$2!),
              spoken: alertsText(open.$1),
            ),
        ],
      ),
    );
  }
}

String alertsText(int count) => count == 1
    ? reactorText(SharedText.countOneAlert)
    : reactorText(SharedText.countAlerts, <String, Object?>{'count': count});

/// What a row shows of its server.
typedef _Now = ({
  Standing standing,
  String value,
  String spoken,
  WorkTone tone,
  List<double> ticks,
  double limit,
});

class _ServerRow extends StatelessWidget {
  const _ServerRow(
    this.spot, {
    required this.name,
    required this.active,
    required this.place,
    required this.onFold,
    super.key,
  });

  final ServerSpot spot;
  final String name;
  final bool active;
  final Place place;
  final ValueChanged<bool> onFold;

  static const List<double> _none = <double>[];

  _Now _look(ReactConsole console) {
    final String id = spot.session.serverId;
    final FleetServerLive? server = console.live.server(id);
    if (server == null) {
      return (
        standing: Standing.checking,
        value: '',
        spoken: '',
        tone: WorkTone.neutral,
        ticks: _none,
        limit: 0,
      );
    }
    final ServerSnapshot? snapshot = currentFleetSnapshot(server);
    final SamplerSample? tps = snapshot?.sampler('ticks-per-second');
    final SamplerSample? players = snapshot?.sampler('players');
    final String value;
    final String spoken;
    if (tps != null) {
      value = tps.value.toStringAsFixed(1);
      spoken = '$value ${reactorText(SharedText.overviewTps)}';
    } else if (players != null) {
      final Map<String, Object?> count = <String, Object?>{
        'count': players.value.round(),
      };
      value = reactorText(SharedText.countPlayersShort, count);
      spoken = reactorText(SharedText.countPlayers, count);
    } else {
      value = '';
      spoken = '';
    }
    return (
      standing: standingOf(console, id),
      value: value,
      spoken: spoken,
      tone: tps == null
          ? WorkTone.neutral
          : toneOf(tps.id, tps.value, console.alerts.limits),
      ticks: snapshot?.sampler('tick-time')?.history ?? _none,
      limit: limitOf('tick-time', console.alerts.limits) ?? 50,
    );
  }

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final String id = spot.session.serverId;
    return Follow<_Now>(
      of: <Watchable>[console.live.watch(id), console.alerts],
      pick: () => _look(console),
      builder: (BuildContext context, _Now now) {
        return WorkRow(
          id: 'server-$id',
          name: _spoken(now),
          content: _content(now),
          depth: spot.depth,
          leading: StandingMark(now.standing),
          active: active,
          href: console.route.href(place),
          onTap: () => openPlace(console, place),
          expanded: spot.open,
          onExpand: spot.open == null ? null : onFold,
          foldLabel: (String _) =>
              '${reactorText(SharedText.tableContents)}, $name',
          tools: <Widget>[
            // For a finger it would stand beside every name all the time. The
            // list of the servers has it too.
            if (PageWindow.of(context).hovers)
              IconButton(
                icon: ArcaneIcon.pencil(size: IconSize.sm),
                size: ButtonSize.iconSm,
                tooltip: reactorText(SharedText.settingsEdit),
                semanticLabel: '${reactorText(SharedText.settingsEdit)}, $name',
                onPressed: () {
                  openPlace(console, ServersPlace(edit: id));
                  console.frame.showDock(ServersModel.dock);
                },
              ),
          ],
        );
      },
    );
  }

  String _spoken(_Now now) => <String>[
    name,
    now.standing.text,
    if (now.spoken.isNotEmpty) now.spoken,
    if (spot.open == false) serversText(spot.members),
  ].join(', ');

  /// The tool of the row lies over the figure while a pointer is on it.
  Widget _content(_Now now) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[_row],
    children: <Widget>[
      StyledBox(
        tag: BoxTag.span,
        styles: const <BoxStyle>[_first],
        children: <Widget>[
          StyledBox.text(
            name,
            title: name,
            styles: const <BoxStyle>[oneLine, _name],
          ),
          if (now.ticks.length > 1)
            TickLine(
              now.ticks,
              id: 'ticks-${spot.session.serverId}',
              limit: now.limit,
            ),
        ],
      ),
      if (spot.open == false)
        SideFigure.count(spot.members)
      else if (now.value.isNotEmpty)
        SideFigure(now.value, tone: now.tone),
    ],
  );

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minWidth: Length.zero,
  );

  /// One line high. Where the name leaves no room for the ticks they go to a
  /// second line, which is out of sight.
  static const BoxStyle _first = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    rowGap: Length.px(8),
    grow: 1,
    minWidth: Length.zero,
    height: Length.em(1.5),
    overflowY: BoxOverflow.clip,
  );
  static const BoxStyle _name = BoxStyle(
    grow: 1,
    maxWidth: Length.full,
    leading: 1.5,
  );
}

String serversText(int count) => count == 1
    ? reactorText(SharedText.countOneServer)
    : reactorText(SharedText.countServers, <String, Object?>{'count': count});
