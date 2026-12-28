/// The paired servers as every tool meets them.
library;

import 'package:mcp_link/mcp_link.dart';

import '../console.dart';
import '../localization/error_text.dart';
import '../service/react_exceptions.dart';
import '../state/grants.dart';
import '../state/live_controller.dart';
import '../state/server_session.dart';

/// The server that [wanted] names by id or name, else the one on screen, else
/// the only one.
ServerSession serverFor(ReactConsole console, String? wanted) {
  final List<ServerSession> all = console.fleet.sessions;
  if (all.isEmpty) {
    throw const Refusal(
      'No server is paired. Ask the person to pair one in React Web.',
    );
  }
  if (wanted == null) {
    if (console.server case final ServerSession shown) return shown;
    if (all.length == 1) return all.single;
    throw Refusal('Name a server: ${_names(all)}.');
  }
  for (final ServerSession each in all) {
    if (each.serverId == wanted) return each;
  }
  final List<ServerSession> named = <ServerSession>[
    for (final ServerSession each in all)
      if (each.label.toLowerCase() == wanted.toLowerCase()) each,
  ];
  if (named.length == 1) return named.single;
  throw Refusal(
    named.isEmpty
        ? 'There is no server $wanted. Name one of ${_names(all)}.'
        : 'Several servers are called $wanted. Use the id from react_project.',
  );
}

String _names(List<ServerSession> servers) =>
    servers.map((ServerSession each) => each.label).join(', ');

Json serverJson(ServerSession server) => <String, Object?>{
  'id': server.serverId,
  'name': server.label,
};

/// What [ask] brings, or a refusal in the words of the page.
Future<T> asked<T>(Future<T> Function() ask) async {
  try {
    return await ask();
  } on Refusal {
    rethrow;
  } on Object catch (error) {
    throw Refusal(fullReactorError(error));
  }
}

/// Waits until [controller] has something, and reads it only when it has not.
Future<void> loaded(LiveController controller) async {
  if (!controller.hasValue) await controller.load();
  if (controller.hasValue) return;
  throw Refusal(fullReactorError(controller.error ?? const ReactUnavailable()));
}

/// The client of [server] as a [T], or a refusal: [what] is missing on it.
T able<T>(ServerSession server, String what) {
  if (server.clientAs<T>() case final T client) return client;
  throw Refusal('${server.label} does not offer $what.');
}

/// A proxy has no worlds, no list of plugins and no settings: refuses [what]
/// there.
Future<void> noProxy(ServerSession server, String what) async {
  await server.identity.load();
  if (!server.identity.proxy) return;
  throw Refusal(
    '${server.label} is a proxy and has no $what. Name a server behind it.',
  );
}

void needs(ServerSession server, Need need) {
  if (grantFor(server, need) case Refused(:final String reason)) {
    throw Refusal('$reason (${server.label}).');
  }
}

String stampOf(DateTime at) => at.toUtc().toIso8601String();

/// [value] without the noise of a binary fraction.
num rounded(num value) {
  if (!value.isFinite) return 0;
  final double near = double.parse(value.toStringAsPrecision(6));
  return near == near.truncateToDouble() && near.abs() < 1 << 53
      ? near.toInt()
      : near;
}

/// [text] as a list holds it.
String shortened(String text) {
  const int most = 160;
  final String line = text.trim();
  return line.length <= most
      ? line
      : '${String.fromCharCodes(line.runes.take(most - 3)).trimRight()}...';
}
