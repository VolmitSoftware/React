/// Servers and Alerts, the two places that are about every server.
library;

import '../../console.dart';
import '../../frame/go_to.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../routes/place.dart';

const String serversTab = 'servers';
const String alertsTab = 'alerts';

List<HeaderTab> get fleetTabs => <HeaderTab>[
  HeaderTab(serversTab, reactorText(SharedText.pageFleetServers)),
  HeaderTab(alertsTab, reactorText(SharedText.commonAlerts)),
];

void openFleetTab(ReactConsole console, String tab) => openPlace(
  console,
  tab == alertsTab ? const AlertsPlace() : const ServersPlace(),
);
