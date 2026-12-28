import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/go_to.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/ages.dart';
import '../../model/limits.dart';
import '../../model/network_info.dart';
import '../../model/reading.dart';
import '../../model/size_text.dart';
import '../../model/units.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart';
import '../../state/server_session.dart';
import '../../state/standing.dart';
import '../../ui/ui.dart';
import '../servers/server_facts.dart';
import '../servers/server_parts.dart';
import 'proxy_now_model.dart';

/// Every server in the list of a proxy, by its name in there.
class ProxyTable extends StatelessWidget {
  const ProxyTable(this.model, {super.key});

  final ProxyNowModel model;

  ReactConsole get _console => model.console;

  @override
  Widget build(BuildContext context) => Follow<Polled<NetworkInfo>?>(
    of: <Watchable>[model],
    pick: () => model.answers,
    builder: (BuildContext context, Polled<NetworkInfo>? answers) =>
        answers == null
        ? WorkLoading(reactorText(ServersText.proxyLoading))
        : LoadArea(
            source: answers,
            loading: reactorText(ServersText.proxyLoading),
            failed: reactorText(ServersText.proxyFailed),
            isEmpty: () => answers.value!.servers.isEmpty,
            empty: (BuildContext context) => WorkEmpty(
              icon: ArcaneIcon.network,
              title: reactorText(ServersText.proxyEmpty),
            ),
            builder: _table,
          ),
  );

  Widget _table(BuildContext context) => Follow<Object>(
    of: <Watchable>[model, _console.preferences, _console.fleet],
    pick: () => model.tableState,
    builder: (BuildContext context, Object _) =>
        _scrolled(FoldedRows.of(context)),
  );

  Widget _scrolled(bool phone) => PlaceScroll(
    child: WorkTable<String>(
      id: 'proxy',
      label: reactorText(SharedText.pageFleetServers),
      columns: <TableColumn<String>>[
        for (final TableColumn<String> column in _columns())
          // A phone has a head only for what its rows show.
          if (!phone || column.priority <= 4) column,
      ],
      rows: model.names,
      keyOf: (String name) => name,
      disabled: (String name) => model.sessionOf(name) == null,
      hrefOf: (String name) => switch (model.sessionOf(name)) {
        final ServerSession session => _console.route.href(
          nowOf(_console, session.serverId),
        ),
        null => null,
      },
      onOpen: (String name) {
        if (model.sessionOf(name) case final ServerSession session) {
          openPlace(_console, nowOf(_console, session.serverId));
        }
      },
      sort: model.sort,
      onSort: (TableSort next) => model.sort = next,
      follows: (String name) => <Watchable>[
        model,
        if (model.sessionOf(name) case final ServerSession session)
          ...factsOf(_console, session)
        else
          _console.alerts,
      ],
    ),
  );

  /// Words before numbers, which end at the end of their columns.
  List<TableColumn<String>> _columns() => <TableColumn<String>>[
    TableColumn<String>(
      'server',
      reactorText(SharedText.commonServer),
      text: (String name) => name,
      look: model.standingAt,
      cell: (String name) => ServerName(model.standingAt(name), name),
      order: (String name) => name.toLowerCase(),
      width: 140,
      share: 2,
    ),
    TableColumn<String>(
      'state',
      reactorText(SharedText.commonState),
      text: _state,
      look: (String name) => (model.standingAt(name), _silentSince(name)),
      cell: (String name) => _State(
        _state(name),
        model.standingAt(name),
        since: _silentSince(name),
      ),
      order: (String name) =>
          '${model.standingAt(name).index}${name.toLowerCase()}',
      priority: 1,
      width: 150,
      share: 2,
    ),
    _named(
      'version',
      ServersText.proxyVersion,
      (NetworkServer server) => server.version,
      priority: 7,
      width: 120,
    ),
    if (_console.preferences.advanced) ...<TableColumn<String>>[
      TableColumn<String>(
        'address',
        reactorText(ServersText.detailsAddress),
        text: (String name) => model.at(name)?.address ?? '',
        cell: (String name) => _Machine(model.at(name)?.address ?? ''),
        order: (String name) => model.at(name)?.address,
        priority: 8,
        width: 150,
      ),
      _named(
        'loader',
        ServersText.proxyLoader,
        (NetworkServer server) => server.loader,
        priority: 9,
        width: 80,
      ),
      _named(
        'platform',
        ServersText.proxyPlatform,
        (NetworkServer server) => server.platform,
        priority: 10,
        width: 80,
      ),
      TableColumn<String>(
        'contact',
        reactorText(ServersText.proxyLastContact),
        text: (String name) => switch (_contact(name)) {
          final DateTime at => stampText(at),
          null => '',
        },
        cell: (String name) => switch (_contact(name)) {
          final DateTime at => AgeText(at),
          null => _missing(name),
        },
        order: _contact,
        priority: 11,
        width: 100,
      ),
    ],
    TableColumn<String>(
      'players',
      reactorText(SharedText.commonPlayers),
      text: (String name) => '${_players(name) ?? ''}',
      cell: (String name) => switch (_players(name)) {
        final int players => PlayerCount(players),
        null => const ValueText(Reading.none),
      },
      order: _players,
      priority: 2,
      width: 64,
      end: true,
    ),
    TableColumn<String>(
      'latency',
      reactorText(ServersText.proxyLatency),
      text: (String name) => _latency(name)?.text ?? '',
      cell: (String name) => ValueText(_latency(name) ?? Reading.none),
      order: (String name) => model.at(name)?.pingMs,
      priority: 3,
      width: 72,
      end: true,
    ),
    _measured(
      'tps',
      SharedText.overviewTps,
      priority: 4,
      width: 52,
      value: (NetworkServer server) => server.tps,
      write: (NetworkServer server) =>
          Reading(value: server.tps!.toStringAsFixed(1), unit: ''),
      metric: 'ticks-per-second',
    ),
    _measured(
      'tick',
      SharedText.commonTickTime,
      priority: 5,
      width: 80,
      value: (NetworkServer server) => server.mspt,
      write: (NetworkServer server) =>
          Reading(value: server.mspt!.toStringAsFixed(1), unit: 'ms'),
      metric: 'tick-time',
    ),
    _measured(
      'memory',
      SharedText.memoryHeapInUse,
      priority: 6,
      width: 124,
      value: (NetworkServer server) => server.memoryUsedBytes?.toDouble(),
      write: (NetworkServer server) => Reading(
        value: switch (server.memoryMaxBytes) {
          final int most => sizeOfTotal(
            server.memoryUsedBytes!.toDouble(),
            most.toDouble(),
          ),
          null => humanBytes(server.memoryUsedBytes!.toDouble()),
        },
        unit: '',
      ),
    ),
  ];

  String _state(String name) {
    if (model.sessionOf(name) case final ServerSession session) {
      return problemText(_console, session);
    }
    return switch (model.at(name)?.status) {
      NetworkServerStatus.online => reactorText(SharedText.linkOnline),
      NetworkServerStatus.offline => reactorText(SharedText.linkNotReachable),
      NetworkServerStatus.unknown ||
      null => reactorText(ServersText.proxyUnknown),
    };
  }

  DateTime? _contact(String name) => lastContact(model.at(name));

  DateTime? _silentSince(String name) =>
      model.standingAt(name) == Standing.noAnswer ? _contact(name) : null;

  int? _players(String name) => switch (model.at(name)) {
    final NetworkServer server when server.online => server.players,
    _ => null,
  };

  Reading? _latency(String name) => switch (model.at(name)?.pingMs) {
    final int ms => Reading(value: '$ms', unit: 'ms'),
    null => null,
  };

  /// Only a server with React says more than its players.
  Widget _missing(String name) => ValueText(
    Reading.none,
    note: model.at(name)?.react ?? true
        ? null
        : reactorText(ServersText.proxyNeedsReact),
  );

  TableColumn<String> _measured(
    String id,
    ReactorText label, {
    required int priority,
    required double width,
    required double? Function(NetworkServer server) value,
    required Reading Function(NetworkServer server) write,
    String? metric,
  }) {
    double? of(String name) => switch (model.at(name)) {
      final NetworkServer server => value(server),
      null => null,
    };
    WorkTone tone(String name) => switch (of(name)) {
      final double value when metric != null => toneOf(
        metric,
        value,
        _console.alerts.limits,
      ),
      _ => WorkTone.neutral,
    };
    return TableColumn<String>(
      id,
      reactorText(label),
      text: (String name) =>
          of(name) == null ? '' : write(model.at(name)!).text,
      look: tone,
      cell: (String name) => of(name) == null
          ? _missing(name)
          : ValueText(write(model.at(name)!), tone: tone(name)),
      order: of,
      priority: priority,
      width: width,
      end: true,
    );
  }

  TableColumn<String> _named(
    String id,
    ReactorText label,
    String? Function(NetworkServer server) value, {
    required int priority,
    required double width,
  }) {
    String? of(String name) => switch (model.at(name)) {
      final NetworkServer server => value(server),
      null => null,
    };
    return TableColumn<String>(
      id,
      reactorText(label),
      text: (String name) => of(name) ?? '',
      cell: (String name) => switch (of(name)) {
        final String text => _Machine(text),
        null => _missing(name),
      },
      order: of,
      priority: priority,
      width: width,
    );
  }
}

/// How a server stands, and how long it has been silent.
class _State extends StatelessWidget {
  const _State(this.text, this.standing, {this.since});

  final String text;
  final Standing standing;
  final DateTime? since;

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[markedLine],
    children: <Widget>[
      ProblemText(text, standing),
      if (since case final DateTime at) AgeText(at),
    ],
  );
}

/// An address or a version, which always read from the left.
class _Machine extends StatelessWidget {
  const _Machine(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => StyledBox.text(
    text,
    reading: BoxReading.ofText,
    styles: const <BoxStyle>[oneLine],
  );
}
