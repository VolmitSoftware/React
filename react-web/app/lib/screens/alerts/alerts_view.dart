import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/alert.dart';
import '../../routes/place.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import '../servers/fleet_tabs.dart';
import 'alerts_model.dart';
import 'alerts_table.dart';

/// Every open alert of every server.
class AlertsView extends PlaceView<AlertsModel> {
  const AlertsView();

  @override
  AlertsModel create(ReactConsole console, ServerSession? server) =>
      AlertsModel(console);

  @override
  HeaderView header(BuildContext context, AlertsModel model) {
    final ReactConsole console = model.console;
    final List<FleetAlert> shown = model.openAlerts;
    return HeaderView(
      title: reactorText(SharedText.commonAlerts),
      lead: _lead(shown),
      tabs: fleetTabs,
      tab: alertsTab,
      onTab: (String tab) => openFleetTab(console, tab),
      controls: <Widget>[_severity(model), _server(model)],
      more: <ArcaneMenuItem>[
        if (shown.length > 1)
          MenuItemAction(
            label: reactorText(
              ServersText.alertsAcknowledgeAll,
              <String, Object?>{'count': shown.length},
            ),
            icon: ArcaneIcon.check(size: IconSize.sm),
            onSelect: () => console.acknowledge(model.openAlerts),
          ),
        MenuItemAction(
          label: reactorText(ServersText.alertsLimits),
          icon: ArcaneIcon.slidersHorizontal(size: IconSize.sm),
          onSelect: () => openLimits(console),
        ),
      ],
    );
  }

  /// Of the alerts that the filters leave. The place says it when it has none.
  static List<Widget> _lead(List<FleetAlert> shown) {
    int count(AlertSeverity severity) =>
        shown.where((FleetAlert alert) => alert.severity == severity).length;
    final int critical = count(AlertSeverity.critical);
    final int warnings = count(AlertSeverity.warning);
    return <Widget>[
      if (critical > 0)
        LeadText(
          reactorText(ServersText.serversCritical, <String, Object?>{
            'count': critical,
          }),
          tone: WorkTone.problem,
        ),
      if (warnings > 0)
        LeadText(
          warnings == 1
              ? reactorText(ServersText.serversOneWarning)
              : reactorText(ServersText.serversWarnings, <String, Object?>{
                  'count': warnings,
                }),
          tone: WorkTone.warning,
        ),
    ];
  }

  static Widget _severity(AlertsModel model) => ArcaneSelect(
    id: 'severity',
    ariaLabel: reactorText(ServersText.alertsSeverity),
    value: model.severity?.name ?? '',
    options: <ArcaneSelectOption>[
      ArcaneSelectOption(
        label: reactorText(ServersText.alertsAllSeverities),
        value: '',
      ),
      ArcaneSelectOption(
        label: reactorText(SharedText.statusCritical),
        value: AlertSeverity.critical.name,
      ),
      ArcaneSelectOption(
        label: reactorText(SharedText.commonWarning),
        value: AlertSeverity.warning.name,
      ),
    ],
    onChanged: (String next) => model.show(
      severity: AlertSeverity.values
          .where((AlertSeverity each) => each.name == next)
          .firstOrNull,
      server: model.server,
    ),
  );

  static Widget _server(AlertsModel model) => ArcaneSelect(
    id: 'server',
    ariaLabel: reactorText(SharedText.commonServer),
    value: model.serverSession?.serverId ?? '',
    options: <ArcaneSelectOption>[
      ArcaneSelectOption(
        label: reactorText(SharedText.shellAllServers),
        value: '',
      ),
      for (final ServerSession session in model.console.fleet.sessions)
        ArcaneSelectOption(label: session.label, value: session.serverId),
    ],
    onChanged: (String next) => model.show(
      severity: model.severity,
      server: next.isEmpty ? null : next,
    ),
  );

  @override
  Widget body(BuildContext context, AlertsModel model) => AlertsTable(model);

  /// Only listed: the row that has the focus takes the key.
  @override
  List<WorkShortcut> shortcuts(AlertsModel model) => <WorkShortcut>[
    acknowledgeShortcut,
  ];
}

/// The limits that the alerts come from.
void openLimits(ReactConsole console) =>
    console.route.go(const SettingsPlace(section: SettingsSection.alerts));
