library;

import 'package:react_web/localization/reactor_text.dart';
import 'package:react_web/localization/text/servers_text.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/screens/pair/pair_words.dart';
import 'package:react_web/service/pairing_redeemer.dart';
import 'package:test/test.dart';

const String _origin = 'http://127.0.0.1:8823';

void main() {
  group('pair words', () {
    test('a spent link says so and asks for a new one', () {
      for (final (PairingFailure failure, ReactorText title)
          in <(PairingFailure, ReactorText)>[
            (PairingFailure.used, ServersText.pairProblemUsed),
            (PairingFailure.expired, ServersText.pairProblemExpired),
            (PairingFailure.revoked, ServersText.pairProblemRevoked),
            (PairingFailure.unknown, ServersText.pairProblemUnknown),
            (PairingFailure.wrongServer, ServersText.pairProblemWrongServer),
          ]) {
        final PairProblem problem = pairProblemFor(
          PairingRefused(failure),
          pageOrigin: _origin,
        );
        expect(problem.title, title.english, reason: failure.name);
        expect(problem.next, ServersText.pairNextNewLink.english);
        expect(problem.newLink, isTrue);
      }
    });

    test('a refused origin names the origin and the config key', () {
      final PairProblem told = pairProblemFor(
        const PairingRefused(
          PairingFailure.originNotAllowed,
          origin: 'https://react.example.com',
          configKey: 'allowedOrigins',
          configFile: 'plugins/React/web.toml',
        ),
        pageOrigin: _origin,
      );
      expect(
        told.next,
        'Add https://react.example.com to allowedOrigins in plugins/React/web.toml, then press Pair again.',
      );
      expect(told.newLink, isFalse);
      expect(
        pairProblemFor(
          const PairingRefused(PairingFailure.originNotAllowed),
          pageOrigin: _origin,
        ).next,
        contains(_origin),
      );
      expect(told.line, '"https://react.example.com"');
    });

    test(
      'silence, a blocked local address and a busy server keep the link',
      () {
        for (final (PairingFailure failure, ReactorText title, ReactorText next)
            in <(PairingFailure, ReactorText, ReactorText)>[
              (
                PairingFailure.unreachable,
                ServersText.pairProblemUnreachable,
                ServersText.pairNextUnreachable,
              ),
              (
                PairingFailure.localNetworkBlocked,
                ServersText.pairProblemBlocked,
                ServersText.pairNextBlocked,
              ),
              (
                PairingFailure.busy,
                ServersText.pairProblemBusy,
                ServersText.pairNextBusy,
              ),
              (
                PairingFailure.other,
                ServersText.pairProblemOther,
                ServersText.pairNextOther,
              ),
            ]) {
          final PairProblem problem = pairProblemFor(
            PairingRefused(failure),
            pageOrigin: _origin,
          );
          expect(problem.title, title.english);
          expect(problem.next, next.english);
          expect(problem.newLink, isFalse);
        }
      },
    );

    test('what a pairing allows follows its scopes, in the server order', () {
      expect(scopeWords(const <String>['read']), <String>[
        ServersText.pairScopeRead.english,
      ]);
      expect(
        scopeWords(const <String>[
          'console:execute',
          'admin',
          'read',
          'op:execute',
          'console:read',
        ]),
        <String>[
          ServersText.pairScopeRead.english,
          ServersText.pairScopeOperate.english,
          ServersText.pairScopeAdmin.english,
          ServersText.pairScopeConsoleRead.english,
          ServersText.pairScopeConsoleRun.english,
        ],
      );
    });

    test('the end of a pairing is a day, and a time when it is near', () {
      final DateTime now = DateTime(2026, 11, 13, 12);
      for (final (DateTime end, String text) in <(DateTime, String)>[
        (DateTime(2026, 11, 25, 12), '2026-11-25 unless used'),
        (DateTime(2026, 11, 14, 12), '2026-11-14 unless used'),
        (DateTime(2026, 11, 14, 11, 59), '2026-11-14 11:59 unless used'),
        (DateTime(2026, 11, 13, 17, 5), '2026-11-13 17:05 unless used'),
      ]) {
        expect(pairingEndText(end, now), text);
      }
    });

    test('the command for a new pairing gives the rights of the old one', () {
      ServerCredential saved(String? role, List<String> scopes) =>
          ServerCredential(
            id: 's1',
            label: 'Survival',
            host: 'mc.example',
            port: 9696,
            bearer: 'tok.secret',
            role: role,
            scopes: scopes,
          );
      const List<String> read = <String>['read'];
      for (final (ServerCredential? before, String command)
          in <(ServerCredential?, String)>[
            (null, '/react web pair'),
            // What the command gives by itself.
            (saved('operator', read), '/react web pair'),
            (saved('viewer', read), '/react web pair role=viewer'),
            (saved('admin', read), '/react web pair role=admin'),
            (
              saved(null, <String>['read', 'console:read']),
              '/react web pair scopes=read,console:read',
            ),
            (saved(null, const <String>[]), '/react web pair'),
          ]) {
        expect(pairCommandFor(before), command);
      }
    });
  });
}
