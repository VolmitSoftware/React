/// What this browser may do on a server, and why not. The server checks
/// every request itself.
library;

import 'dart:async';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/action_descriptor.dart';
import '../model/role_info.dart';
import '../model/server_credential.dart';
import '../service/cached_role_client.dart';
import 'connection_manager.dart';
import 'fleet_manager.dart';
import 'notifier.dart';
import 'server_session.dart';

/// What a control needs.
enum Need {
  /// Runs actions, switches features, starts the profiler.
  operate,

  /// Changes the configuration and API packs, runs destructive actions.
  administer,
  readLog,
  sendCommand,
  teleport,
}

sealed class Grant {
  const Grant();
}

final class Allowed extends Grant {
  const Allowed();
}

final class Refused extends Grant {
  const Refused(this.reason);

  /// In the language of the page.
  final String reason;
}

Need needOf(ActionDescriptor action) =>
    action.destructive ? Need.administer : Need.operate;

/// The role that the server has named, until then the one the pairing was
/// saved with; null when neither says.
RoleInfo? roleOf(ServerSession session) {
  if (session.roles?.known case final RoleInfo known) return known;
  final ServerCredential saved = session.credential;
  final String? role = saved.role;
  return role == null || saved.scopes.isEmpty
      ? null
      : RoleInfo(role: role, scopes: saved.scopes);
}

/// "Operator" for the role that a server or a link names, and the name itself
/// for a role that this page does not know. Null while nobody has named one.
String? roleWord(String? role) => switch (role) {
  null || '' => null,
  'admin' => reactorText(SharedText.roleAdmin),
  'operator' => reactorText(SharedText.roleOperator),
  'viewer' => reactorText(SharedText.roleViewer),
  // What a server calls a pairing made from single scopes.
  'custom' => reactorText(SharedText.roleCustom),
  _ => role,
};

/// Names of roles whose scopes this page can judge. A pairing made from
/// single scopes is "custom".
const Set<String> _judged = <String>{'viewer', 'operator', 'admin', 'custom'};

/// Whether [role] has the right for [need]. A role that this page does not
/// know is allowed: the server decides.
bool roleAllows(RoleInfo? role, Need need) {
  if (role == null || !_judged.contains(role.role)) return true;
  return switch (need) {
    Need.operate => role.canExecute,
    Need.administer || Need.teleport => role.isAdmin,
    Need.readLog => role.scopes.contains('console:read'),
    Need.sendCommand => role.canExecuteConsole,
  };
}

/// Whether [session] may do [need] now. Reading the log needs no live
/// connection, everything else does.
Grant grantFor(ServerSession session, Need need) {
  if (session.access == ConnAccess.revoked) {
    return Refused(reactorText(SharedText.pairEndedState));
  }
  if (need != Need.readLog && session.connection.state != ConnState.live) {
    return Refused(reactorText(SharedText.grantNoConnection));
  }
  if (roleAllows(roleOf(session), need)) return const Allowed();
  return Refused(
    reactorText(switch (need) {
      Need.operate => SharedText.grantNeedsOperator,
      Need.administer || Need.teleport => SharedText.grantNeedsAdmin,
      Need.readLog || Need.sendCommand => SharedText.grantNeedsConsole,
    }),
  );
}

/// Asks the role on each saved server once, for lists that show it.
class ServerRoles extends Notifier {
  ServerRoles(this._fleet);

  final FleetManager _fleet;
  final Set<String> _asked = <String>{};

  /// Asks every server in [ids] whose session was not asked yet.
  void ask(Iterable<String> ids) {
    for (final String id in ids) {
      final ServerSession? session = _fleet.sessionFor(id);
      if (session == null || !_asked.add(session.key)) continue;
      if (session.roles case final CachedRoleClient client) {
        unawaited(_ask(id, client));
      }
    }
  }

  Future<void> _ask(String id, CachedRoleClient client) async {
    try {
      final RoleInfo known = await client.whoami();
      if (known.expiresAt case final DateTime end) {
        _fleet.pairingEndsAt(id, end);
      }
    } on Object {
      return;
    }
    if (!disposed) notifyListeners();
  }
}
