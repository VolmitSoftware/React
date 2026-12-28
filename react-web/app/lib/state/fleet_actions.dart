/// What a person does with the list of saved servers, from pairing one to
/// taking the last step back.
library;

import 'package:clock/clock.dart';

import '../model/pairing_link.dart';
import '../model/server_credential.dart';
import '../service/pairing_redeemer.dart';
import 'alert_store.dart';
import 'fleet_export.dart';
import 'fleet_manager.dart';
import 'server_session.dart';
import 'server_tags_store.dart';
import 'undo.dart';

/// The entry for a redeemed [link]. Both paths of the link are kept; the
/// app uses whichever answers.
ServerCredential credentialFor(
  PairingLink link,
  PairedToken token, {
  required bool remember,
  required String id,
}) {
  final String? directUrl = link.directUrl;
  final Uri? direct = directUrl == null ? null : Uri.parse(directUrl);
  return ServerCredential(
    id: id,
    label: token.serverName,
    host: direct?.host ?? '',
    port: switch (direct) {
      null => 0,
      final Uri uri when uri.hasPort => uri.port,
      final Uri uri => uri.scheme == 'https' ? 443 : 80,
    },
    bearer: token.bearer,
    secure: direct?.scheme == 'https',
    basePath: direct == null || direct.path == '/' ? '' : direct.path,
    relayUrl: link.relayUrl,
    serverKey: link.serverKey,
    fingerprint: link.fingerprint,
    role: token.role,
    pairedTokenId: token.tokenId,
    scopes: token.scopes,
    expiresAt: token.expiresAt,
    remember: remember,
  );
}

/// What a file of connections did to the list.
final class FleetImport {
  const FleetImport({
    required this.before,
    required this.added,
    required this.skipped,
    this.error,
    this.undo,
  });

  /// How many servers the list had.
  final int before;
  final int added;

  /// Entries of the file that could not be read.
  final int skipped;

  /// Why nothing was changed.
  final String? error;
  final Undo? undo;
}

/// Connects every server in the list, whoever put it there.
class FleetActions {
  FleetActions({
    required this.fleet,
    required this.tags,
    required this.alerts,
  }) {
    fleet.addListener(_connect);
    _connect();
  }

  final FleetManager fleet;
  final ServerTagsStore tags;
  final AlertStore alerts;

  /// Redeems [link] and saves the server. One that is already listed takes
  /// the new pairing in place. Returns the entry's id. Throws
  /// [PairingRefused] when the link gives no token.
  Future<String> pair(
    PairingLink link, {
    required PairingRedeemer redeemer,
    required bool remember,
    String? client,
  }) async {
    final PairedToken token = await redeemer.redeem(link, client: client);
    return fleet.add(
      credentialFor(
        link,
        token,
        remember: remember,
        id: clock.now().microsecondsSinceEpoch.toRadixString(36),
      ),
    );
  }

  /// Forgets a server with its tags and alert marks, and on a proxy the
  /// servers behind it. The undo brings all of it back. Once it cannot, the
  /// pairing ends on the server too.
  Undo forget(String id) {
    final Set<String> gone = <String>{
      for (final ServerCredential member in fleet.membersOf(id)) member.id,
      id,
    };
    return _forget(gone, () => fleet.remove(id));
  }

  Undo forgetAll() => _forget(<String>{
    for (final ServerCredential cred in fleet.servers) cred.id,
  }, fleet.clearAll);

  Undo _forget(Set<String> ids, void Function() remove) {
    final List<ServerCredential> before = fleet.servers;
    final List<(int, ServerCredential)> entries = <(int, ServerCredential)>[
      for (int place = 0; place < before.length; place++)
        if (ids.contains(before[place].id)) (place, before[place]),
    ];
    final Set<String> rest = <String>{
      for (final ServerCredential cred in before)
        if (!ids.contains(cred.id)) cred.id,
    };
    final Map<String, List<String>> tagged = <String, List<String>>{
      for (final String id in ids) id: tags.tagsFor(id),
    };
    final Map<String, AlertMarks> marks = <String, AlertMarks>{
      for (final String id in ids) id: alerts.marksOf(id),
    };
    final List<ServerSession> sessions = _sessionsOf(ids);
    remove();
    for (final String id in ids) {
      tags.setTags(id, const <String>[]);
      alerts.clearServer(id);
    }
    void end(ServerCredential cred) => fleet.endPairing(cred).ignore();
    return Undo(
      whenGone: () {
        for (final (_, ServerCredential cred) in entries) {
          end(cred);
        }
      },
      () {
        final List<(int, ServerCredential)> back = <(int, ServerCredential)>[];
        for (final (int, ServerCredential) entry in entries) {
          if (_pairedSince(entry.$2, rest)) {
            end(entry.$2);
          } else {
            back.add(entry);
          }
        }
        for (final (int, ServerCredential) entry in back) {
          final String id = entry.$2.id;
          tags.setTags(id, tagged[id] ?? const <String>[]);
          if (marks[id] case final AlertMarks own) alerts.restoreMarks(own);
        }
        fleet.restore(back);
        _returnEdits(sessions);
      },
    );
  }

  List<ServerSession> _sessionsOf(Iterable<String> ids) => <ServerSession>[
    for (final String id in ids) ?fleet.sessionFor(id),
  ];

  /// Gives what was unsaved in [gone] to the sessions that came back.
  void _returnEdits(List<ServerSession> gone) {
    for (final ServerSession old in gone) {
      if (fleet.sessionFor(old.serverId) case final ServerSession now) {
        old.moveEditsTo(now);
      }
    }
  }

  /// Whether [cred]'s server came back by another way: it is listed under
  /// an entry that is not in [before].
  bool _pairedSince(ServerCredential cred, Set<String> before) =>
      fleet.servers.any(
        (ServerCredential listed) =>
            listed.sameServerAs(cred) && !before.contains(listed.id),
      );

  /// Puts the servers of an export in place of the list. A file that cannot
  /// be read changes nothing.
  FleetImport importJson(String text) {
    final List<ServerCredential> before = fleet.servers;
    final FleetParseResult file = parseFleetImportJson(text);
    if (!file.ok) {
      return FleetImport(
        before: before.length,
        added: 0,
        skipped: file.skipped,
        error: file.error,
      );
    }
    final List<ServerSession> sessions = fleet.sessions;
    fleet.importReplace(file.servers);
    final Map<String, String> brought = <String, String>{
      for (final ServerCredential cred in fleet.servers) cred.id: cred.bearer,
    };
    return FleetImport(
      before: before.length,
      added: file.servers.length,
      skipped: file.skipped,
      undo: Undo(() {
        final List<ServerCredential> since = _pairedAfter(brought);
        fleet.importReplace(<ServerCredential>[
          for (final ServerCredential cred in before)
            if (!since.any(
              (ServerCredential now) =>
                  now.id == cred.id || now.sameServerAs(cred),
            ))
              cred,
          ...since,
        ]);
        _returnEdits(sessions);
      }),
    );
  }

  /// The servers that were paired after an import that [brought] its own, with
  /// what stands behind them.
  List<ServerCredential> _pairedAfter(Map<String, String> brought) {
    final Set<String> paired = <String>{
      for (final ServerCredential cred in fleet.servers)
        if (!cred.networkMember && brought[cred.id] != cred.bearer) cred.id,
    };
    return <ServerCredential>[
      for (final ServerCredential cred in fleet.servers)
        if (paired.contains(cred.networkOf ?? cred.id)) cred,
    ];
  }

  /// Every connection with its access token.
  String exportJson() => buildFleetExportJson(fleet.servers);

  /// The name of the exported file.
  String get exportName => 'reactor-fleet-${fleet.servers.length}-servers.json';

  void _connect() {
    for (final ServerSession session in fleet.sessions) {
      session.connection.start();
    }
  }

  void dispose() => fleet.removeListener(_connect);
}
