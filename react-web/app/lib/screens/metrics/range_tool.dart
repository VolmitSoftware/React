import 'package:arcane_ui/arcane_ui.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/range_history.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';

/// The ranges of a chart. On a server that stores nothing it says so.
class RangeTool extends StatelessWidget {
  const RangeTool(this.server, {required this.offers, super.key});

  final ServerSession server;
  final List<ChartRange> offers;

  @override
  Widget build(BuildContext context) => RangeChoice(
    server.ranges,
    offers: offers,
    missing: server.catalog.absent
        ? reactorText(WatchText.metricsNoHistory)
        : null,
  );
}
