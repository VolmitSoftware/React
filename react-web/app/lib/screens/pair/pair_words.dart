/// What the pairing screens say: the command, what a pairing allows in plain
/// words, and for a link that cannot work one sentence on what happened and
/// one on what to do next.
library;

import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/ages.dart';
import '../../model/server_credential.dart';
import '../../routes/guide_pages.dart';
import '../../service/pairing_redeemer.dart';

/// Explains the ways to reach a server on another machine.
const String connectionSetup =
    '${guidePages}01-installation-configuration.md#connecting-the-server';

/// The command that prints a pairing link, in game or in the console.
const String pairCommand = '/react web pair';

/// The command for a new pairing with the rights of [before]. An operator is
/// what it makes by itself.
String pairCommandFor(ServerCredential? before) => switch (before) {
  null || ServerCredential(role: 'operator') => pairCommand,
  ServerCredential(role: null || 'custom', :final List<String> scopes) =>
    scopes.isEmpty ? pairCommand : '$pairCommand scopes=${scopes.join(',')}',
  ServerCredential(:final String? role) => '$pairCommand role=$role',
};

/// One sentence on what happened, one on what to do next, and whether only
/// a new link helps.
class PairProblem {
  const PairProblem(
    this.title,
    this.next, {
    this.newLink = false,
    this.setupGuide = false,
    this.line,
  });

  final String title;
  final String next;
  final bool newLink;
  final bool setupGuide;

  /// What has to be added on the server, as the file wants it.
  final String? line;
}

/// The words for a refused pairing. [pageOrigin] is this page's origin; the
/// server names it too when it refuses one.
PairProblem pairProblemFor(
  PairingRefused refused, {
  required String pageOrigin,
}) {
  PairProblem spent(ReactorText title) => PairProblem(
    reactorText(title),
    reactorText(ServersText.pairNextNewLink),
    newLink: true,
  );
  return switch (refused.failure) {
    PairingFailure.notALink => notALinkProblem(),
    PairingFailure.used => spent(ServersText.pairProblemUsed),
    PairingFailure.expired => spent(ServersText.pairProblemExpired),
    PairingFailure.revoked => spent(ServersText.pairProblemRevoked),
    PairingFailure.unknown => spent(ServersText.pairProblemUnknown),
    PairingFailure.wrongServer => spent(ServersText.pairProblemWrongServer),
    PairingFailure.outcomeUnknown => spent(
      SharedText.errorMutationOutcomeUnknown,
    ),
    PairingFailure.originNotAllowed => PairProblem(
      reactorText(ServersText.pairProblemOrigin),
      reactorText(ServersText.pairNextOrigin, <String, Object?>{
        'origin': refused.origin ?? pageOrigin,
        'key': refused.configKey ?? 'allowedOrigins',
        'file': refused.configFile ?? 'plugins/React/web.toml',
      }),
      line: '"${refused.origin ?? pageOrigin}"',
    ),
    PairingFailure.unreachable => PairProblem(
      reactorText(ServersText.pairProblemUnreachable),
      reactorText(ServersText.pairNextUnreachable),
      setupGuide: true,
    ),
    PairingFailure.localNetworkBlocked => PairProblem(
      reactorText(ServersText.pairProblemBlocked),
      reactorText(ServersText.pairNextBlocked),
      setupGuide: true,
    ),
    PairingFailure.mixedContent => PairProblem(
      reactorText(ServersText.pairProblemBlocked),
      reactorText(ServersText.pairNextMixedContent),
      newLink: true,
      setupGuide: true,
    ),
    PairingFailure.busy => PairProblem(
      reactorText(ServersText.pairProblemBusy),
      reactorText(ServersText.pairNextBusy),
    ),
    PairingFailure.other => PairProblem(
      reactorText(ServersText.pairProblemOther),
      reactorText(ServersText.pairNextOther),
    ),
  };
}

/// Pasted or opened text that holds no pairing link.
PairProblem notALinkProblem() => PairProblem(
  reactorText(ServersText.pairProblemNotALink),
  reactorText(ServersText.pairNextNotALink),
  newLink: true,
);

/// What a pairing with [scopes] lets React Web do, in the server's order.
List<String> scopeWords(List<String> scopes) => <String>[
  for (final (String scope, ReactorText words) in const <(String, ReactorText)>[
    ('read', ServersText.pairScopeRead),
    ('op:execute', ServersText.pairScopeOperate),
    ('admin', ServersText.pairScopeAdmin),
    ('console:read', ServersText.pairScopeConsoleRead),
    ('console:execute', ServersText.pairScopeConsoleRun),
  ])
    if (scopes.contains(scope)) reactorText(words),
];

/// "2026-12-27 unless used", on the last day with its time.
String pairingEndText(DateTime expiresAt, DateTime now) =>
    reactorText(ServersText.detailsUnlessUsed, <String, Object?>{
      'date': stampText(expiresAt).substring(
        0,
        expiresAt.difference(now) < const Duration(days: 1) ? 16 : 10,
      ),
    });
