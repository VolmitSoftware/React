import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/go_to.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/ages.dart';
import '../../model/alert.dart';
import '../../model/alert_thresholds.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'alerts_model.dart';
import 'alerts_view.dart' show openLimits;

/// Puts the alert aside whose row has the focus.
WorkShortcut get acknowledgeShortcut =>
    WorkShortcut('A', reactorText(ServersText.alertsAcknowledge));

class AlertsTable extends StatelessWidget {
  const AlertsTable(this.model, {super.key});

  final AlertsModel model;

  ReactConsole get _console => model.console;

  @override
  Widget build(BuildContext context) => Follow<Object>(
    of: <Watchable>[model, _console.alerts, _console.fleet, _console.live.all],
    pick: () => model.tableState,
    builder: (BuildContext context, Object _) {
      final List<FleetAlert> open = model.openAlerts;
      final List<FleetAlert> aside = model.acknowledged;
      return PlaceScroll(
        child: StyledBox(
          styles: const <BoxStyle>[_column],
          children: <Widget>[
            if (open.isEmpty) _empty(),
            if (open.isNotEmpty || aside.isNotEmpty)
              _table(context, open, aside),
          ],
        ),
      );
    },
  );

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    minWidth: Length.zero,
    shrink: 0,
  );

  Widget _table(
    BuildContext context,
    List<FleetAlert> open,
    List<FleetAlert> aside,
  ) {
    final bool hovers = PageWindow.of(context).hovers;
    final Set<String> put = <String>{
      for (final FleetAlert alert in aside) alert.key,
    };
    return WorkTable<FleetAlert>.grouped(
      id: 'alerts',
      label: reactorText(SharedText.commonAlerts),
      columns: _columns(),
      groups: <TableGroup<FleetAlert>>[
        if (open.isNotEmpty) TableGroup<FleetAlert>(id: 'open', rows: open),
        if (aside.isNotEmpty)
          TableGroup<FleetAlert>(
            id: 'acknowledged',
            label: reactorText(ServersText.alertsAcknowledged),
            rows: aside,
            count: aside.length,
            open: model.acknowledgedOpen,
            onToggle: (bool open) => model.acknowledgedOpen = open,
          ),
      ],
      keyOf: (FleetAlert alert) => alert.key,
      hrefOf: (FleetAlert alert) => _console.route.href(_placeOf(alert)),
      onOpen: (FleetAlert alert) => openPlace(_console, _placeOf(alert)),
      follows: (FleetAlert _) => <Watchable>[_console.alerts],
      arrangedBy: (model.severity, model.server),
      toolsOf: (FleetAlert alert) => '${alert.title}, ${alert.serverName}',
      tools: (FleetAlert alert) => <RowTool>[
        put.contains(alert.key)
            ? RowTool(
                reactorText(ServersText.alertsReopen),
                more: !hovers,
                onPressed: () => _console.alerts.reopen(alert),
              )
            : RowTool(
                reactorText(ServersText.alertsAcknowledge),
                more: !hovers,
                keys: acknowledgeShortcut.keys,
                onPressed: () => _console.acknowledge(<FleetAlert>[alert]),
              ),
      ],
      onKey: (KeyPress press, FleetAlert alert) {
        if (put.contains(alert.key) || !acknowledgeShortcut.matches(press)) {
          return false;
        }
        _console.acknowledge(<FleetAlert>[alert]);
        return true;
      },
    );
  }

  static NowPlace _placeOf(FleetAlert alert) =>
      NowPlace(alert.serverId, problem: alert.metricId);

  List<TableColumn<FleetAlert>> _columns() => <TableColumn<FleetAlert>>[
    TableColumn<FleetAlert>(
      'alert',
      reactorText(ServersText.alertsAlert),
      text: (FleetAlert alert) => alert.title,
      cell: _AlertName.new,
      marked: true,
      width: 108,
      share: 2,
    ),
    TableColumn<FleetAlert>(
      'server',
      reactorText(SharedText.commonServer),
      text: (FleetAlert alert) => alert.serverName,
      priority: 2,
      width: 72,
      share: 2,
    ),
    TableColumn<FleetAlert>(
      'value',
      reactorText(ServersText.alertsValue),
      text: _valueText,
      cell: (FleetAlert alert) => _AlertValue(_valueText(alert)),
      priority: 1,
      width: 112,
    ),
    TableColumn<FleetAlert>(
      'since',
      reactorText(ServersText.alertsSince),
      text: (FleetAlert alert) => stampText(_console.alerts.onsetOf(alert).at),
      look: (FleetAlert alert) => _console.alerts.onsetOf(alert).exact,
      cell: (FleetAlert alert) => AgeText.since(_console.alerts.onsetOf(alert)),
      priority: 3,
      width: 84,
    ),
  ];

  /// "8.4, limit 10".
  String _valueText(FleetAlert alert) => inOneLine(<String>[
    _console.alerts.valueText(alert),
    reactorText(SharedText.chartLimit, <String, Object?>{
      'value': formatThreshold(alert.threshold),
    }),
  ]);

  Widget _empty() {
    final NoAlerts reason = model.reason;
    final String? server = model.serverSession?.label;
    final int asked = _console.fleet.sessions.length;
    if (reason == NoAlerts.filtered) {
      return NoneFound(
        '',
        title: server == null
            ? reactorText(switch (model.severity) {
                AlertSeverity.critical => ServersText.alertsNoCritical,
                AlertSeverity.warning => ServersText.alertsNoWarnings,
                AlertSeverity.info || null => ServersText.alertsNone,
              })
            : reactorText(
                switch (model.severity) {
                  AlertSeverity.critical => ServersText.alertsNoCriticalOn,
                  AlertSeverity.warning => ServersText.alertsNoWarningsOn,
                  AlertSeverity.info || null => ServersText.alertsNoneOn,
                },
                <String, Object?>{'server': server},
              ),
        searchId: model.severity == null ? 'server' : 'severity',
        clear: model.show,
      );
    }
    return WorkEmpty(
      icon: switch (reason) {
        NoAlerts.waiting => ArcaneIcon.clock,
        NoAlerts.silent => ArcaneIcon.unplug,
        NoAlerts.none || NoAlerts.filtered => ArcaneIcon.circleCheck,
      },
      title: switch (reason) {
        NoAlerts.waiting =>
          asked == 1
              ? reactorText(ServersText.alertsWaitingOne)
              : reactorText(ServersText.alertsWaiting, <String, Object?>{
                  'count': asked,
                }),
        NoAlerts.silent => reactorText(ServersText.alertsNobody),
        NoAlerts.none ||
        NoAlerts.filtered => reactorText(ServersText.alertsNone),
      },
      actions: <Widget>[
        if (reason == NoAlerts.silent)
          Button.outline(
            label: reactorText(SharedText.pageFleetServers),
            onPressed: () => _console.route.go(const ServersPlace()),
          )
        else
          Button.outline(
            label: reactorText(ServersText.alertsLimits),
            onPressed: () => openLimits(_console),
          ),
      ],
    );
  }
}

class _AlertName extends StatelessWidget {
  const _AlertName(this.alert);

  final FleetAlert alert;

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[markedLine],
    children: <Widget>[
      SeverityMark.of(alert.severity),
      StyledBox.text(alert.title, styles: const <BoxStyle>[oneLine]),
    ],
  );
}

class _AlertValue extends StatelessWidget {
  const _AlertValue(this.text);

  final String text;

  static const BoxStyle _digits = BoxStyle(tabularFigures: true);

  @override
  Widget build(BuildContext context) =>
      StyledBox.text(text, styles: const <BoxStyle>[oneLine, _digits]);
}
