import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/server_session.dart';

/// Stands in for everything that a server would show if it answered. It says
/// how to go on only where the strip over the page does not.
class SilentServer extends StatelessWidget {
  const SilentServer(this.server, {this.retries = false, super.key});

  final ServerSession server;
  final bool retries;

  @override
  Widget build(BuildContext context) => WorkEmpty.failed(
    icon: ArcaneIcon.unplug,
    title: reactorText(SharedText.stateNoAnswer, <String, Object?>{
      'server': server.label,
    }),
    actions: <Widget>[
      if (retries)
        Button.primary(
          label: reactorText(SharedText.frameTryNow),
          onPressed: server.connection.retryNow,
        ),
    ],
  );
}
