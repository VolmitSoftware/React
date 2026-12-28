/// Forgetting servers, and moving their connections in and out of a file.
/// Each says what it did, and what can be lost comes back with Undo.
library;

import 'dart:convert';

import '../../console.dart';
import '../../host/react_host.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../routes/place.dart';
import '../../state/fleet_actions.dart';
import '../../state/messages.dart' show shortName;
import '../../state/server_session.dart';
import '../../state/undo.dart';

/// Forgets the server [id], and on a proxy the servers behind it.
void forgetServer(ReactConsole console, String id) {
  final ServerSession? session = console.fleet.sessionFor(id);
  if (session == null) return;
  final int behind = console.fleet.membersOf(id).length;
  final Place place = console.route.place;
  final bool shows =
      place is ServerPlace &&
      (place.serverId == id ||
          console.fleet.sessionFor(place.serverId)?.credential.networkOf == id);
  final Undo undo = console.pairings.forget(id);
  // Its own places have nothing to show any more.
  if (shows) {
    console.route.change(const ServersPlace());
  } else if (place
      case ServersPlace(
        :final String? edit,
        :final String? tag,
        :final String? compare,
      )
      when edit != null && console.fleet.sessionFor(edit) == null) {
    console.route.change(ServersPlace(compare: compare, tag: tag));
  }
  console.messages.done(
    'forget',
    reactorText(
      switch (behind) {
        0 => ServersText.serversForgot,
        1 => ServersText.serversForgotOneBehind,
        _ => ServersText.serversForgotBehind,
      },
      <String, Object?>{
        'server': shortName(session.label),
        if (behind > 1) 'count': behind,
      },
    ),
    undo: undo,
  );
}

void forgetAllServers(ReactConsole console) {
  final int count = console.fleet.servers.length;
  if (count == 0) return;
  if (count == 1) {
    forgetServer(console, console.fleet.servers.single.id);
    return;
  }
  final Undo undo = console.pairings.forgetAll();
  console.route.change(const ServersPlace());
  console.messages.done(
    'forget',
    reactorText(ServersText.serversForgotAll, <String, Object?>{
      'count': count,
    }),
    undo: undo,
  );
}

/// Puts the servers of a file in place of the saved ones.
Future<void> importConnections(ReactConsole console) async {
  final PickedText? file;
  try {
    file = await console.host.pickText(const <String>['.json']);
  } on Object {
    _importFailed(console, reactorText(ServersText.fleetImportInvalidFile));
    return;
  }
  if (file == null) return;
  final FleetImport result = console.pairings.importJson(file.text);
  if (result.error case final String reason) {
    _importFailed(console, reason);
    return;
  }
  if (console.route.place is! ServersPlace) {
    console.route.change(const ServersPlace());
  }
  final bool one = result.added == 1;
  final bool first = result.before == 0;
  console.messages.done(
    'import',
    reactorText(
      switch ((one, first)) {
        (true, true) => ServersText.serversImportedOneFirst,
        (false, true) => ServersText.serversImportedFirst,
        (true, false) => ServersText.serversImportedOne,
        (false, false) => ServersText.serversImported,
      },
      <String, Object?>{
        if (!one) 'count': result.added,
        if (!first) 'before': result.before,
      },
    ),
    note: switch (result.skipped) {
      0 => null,
      1 => reactorText(ServersText.serversSkippedOne),
      final int count => reactorText(
        ServersText.serversSkipped,
        <String, Object?>{'count': count},
      ),
    },
    undo: result.undo,
  );
}

void _importFailed(ReactConsole console, String reason) =>
    console.messages.failed(
      'import',
      reactorText(ServersText.serversImportFailed),
      reason: reason,
    );

/// Saves every connection with its access token.
Future<void> exportConnections(ReactConsole console) async {
  final int count = console.fleet.servers.length;
  final String name = console.pairings.exportName;
  final bool saved = await console.host.saveFile(
    name,
    'application/json',
    utf8.encode(console.pairings.exportJson()),
  );
  if (saved) {
    console.messages.done(
      'export',
      count == 1
          ? reactorText(ServersText.serversExportedOne)
          : reactorText(ServersText.serversExported, <String, Object?>{
              'count': count,
            }),
    );
  } else {
    console.messages.failed(
      'export',
      reactorText(SharedText.toastFileFailed, <String, Object?>{'name': name}),
    );
  }
}
