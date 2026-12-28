library;

import 'dart:convert';

import 'package:react_web/model/server_credential.dart';
import 'package:react_web/service/pairing_redeemer.dart';
import 'package:react_web/state/fleet_actions.dart';
import 'package:test/test.dart';

import '../support/test_server_key.dart';

PairedToken _token({String? role = 'operator'}) => PairedToken(
  bearer: 'tok_AbCdEfGhIjKlMnOp.${'B' * 43}',
  tokenId: 'tok_AbCdEfGhIjKlMnOp',
  role: role,
  scopes: const <String>['read', 'op:execute'],
  expiresAt: DateTime.utc(2026, 11, 20),
  lifetime: const Duration(days: 7),
  serverName: 'Lobby',
  path: PairPath.direct,
);

void main() {
  late TestServerKey key;

  setUpAll(() async => key = await TestServerKey.create());

  group('credentialFor', () {
    test(
      'keeps both paths, the base path, the key and the remember choice',
      () {
        final ServerCredential cred = credentialFor(
          key.link(
            directUrl: 'http://127.0.0.1:8824/s1',
            relayUrl: 'ws://127.0.0.1:9821',
          ),
          _token(),
          remember: false,
          id: 'id-1',
        );
        expect(cred.label, 'Lobby');
        expect(cred.host, '127.0.0.1');
        expect(cred.port, 8824);
        expect(cred.basePath, '/s1');
        expect(cred.relayUrl, 'ws://127.0.0.1:9821');
        expect(cred.transport, ServerTransport.dual);
        expect(cred.serverKey, key.serverKey);
        expect(cred.fingerprint, key.fingerprint);
        expect(cred.tokenId, 'tok_AbCdEfGhIjKlMnOp');
        expect(cred.role, 'operator');
        expect(cred.remember, isFalse);
        expect(cred.linked, isTrue);
        expect(
          ServerCredential.fromJson(
            jsonDecode(jsonEncode(cred.toJson())) as Map<String, Object?>,
          ).linked,
          isTrue,
        );
      },
    );

    test('a relay-only link and an https address on its default port', () {
      final ServerCredential relayOnly = credentialFor(
        key.link(directUrl: null, relayUrl: 'wss://relay.example.com'),
        _token(),
        remember: true,
        id: 'r',
      );
      expect(relayOnly.transport, ServerTransport.relay);
      final ServerCredential https = credentialFor(
        key.link(directUrl: 'https://play.example.com/react'),
        _token(role: null),
        remember: true,
        id: 'h',
      );
      expect(https.port, 443);
      expect(https.secure, isTrue);
      expect(https.role, isNull);
    });
  });
}
