/// Redeems a pairing link for a token: `POST /api/v1/pair` over the first way
/// on which the server has proved itself, the direct address or the relay.
/// A refusal says why in a [PairingFailure] the pairing card words.
library;

import 'dart:async' show TimeoutException;
import 'dart:convert';

import 'package:http/http.dart' as http;

import '../model/pairing_link.dart';
import '../model/relay_frame.dart';
import 'react_status.dart';
import 'relay_connection_interface.dart';
import 'server_proof.dart';

/// Why a link did not give a token.
enum PairingFailure {
  /// The text is not a pairing link.
  notALink,
  used,
  expired,

  /// `/react web revoke` cancelled the link before it was opened.
  revoked,

  /// The server does not know the link (wrong secret, or it restarted).
  unknown,

  /// The page's origin is not in `allowedOrigins`.
  originNotAllowed,
  unreachable,

  /// An HTTPS page got no answer from a local address. Its browser may
  /// require local network access or block the connection as mixed content.
  localNetworkBlocked,

  /// An HTTPS page could not reach an insecure public endpoint.
  mixedContent,

  /// A relay timeout after sending the one-time secret.
  outcomeUnknown,

  /// Another server answered, or the relay could not prove the server.
  wrongServer,
  busy,
  other,
}

class PairingRefused implements Exception {
  const PairingRefused(
    this.failure, {
    this.origin,
    this.configKey,
    this.configFile,
  });

  final PairingFailure failure;

  /// For [PairingFailure.originNotAllowed]: the refused origin and where
  /// to allow it, as the server names them.
  final String? origin;
  final String? configKey;
  final String? configFile;

  @override
  String toString() => 'PairingRefused: ${failure.name}';
}

enum PairPath { direct, relay }

/// What `POST /api/v1/pair` answered.
class PairedToken {
  const PairedToken({
    required this.bearer,
    required this.tokenId,
    required this.scopes,
    required this.expiresAt,
    required this.lifetime,
    required this.serverName,
    required this.path,
    this.role,
  });

  /// `Authorization: Bearer` for every later request. Shown once.
  final String bearer;
  final String tokenId;
  final String? role;
  final List<String> scopes;
  final DateTime expiresAt;
  final Duration lifetime;
  final String serverName;

  /// The path that answered.
  final PairPath path;
}

typedef RelayOpener = IRelayConnection Function(
  String relayUrl,
  String fingerprint,
);

class PairingRedeemer {
  PairingRedeemer({
    http.Client Function()? httpClient,
    this.openRelay,
    this.pageOrigin,
    this.directTimeout = const Duration(seconds: 3),
  }) : _httpClient = httpClient ?? http.Client.new;

  final http.Client Function() _httpClient;

  /// Opens a relay connection; null where there is no browser.
  final RelayOpener? openRelay;

  /// This page's origin, to give transport-specific connection guidance.
  final String? pageOrigin;
  final Duration directTimeout;

  /// Exchanges [link]'s secret for a token. [client] is how the server
  /// lists this browser. Both ways are greeted at the same time, and the
  /// secret goes over the first one that proves the server. When none gives
  /// a token, what the server itself refused says more than silence.
  Future<PairedToken> redeem(PairingLink link, {String? client}) async {
    final String body = jsonEncode(<String, Object?>{
      'tokenId': link.tokenId,
      'secret': link.secret,
      if (client != null && client.trim().isNotEmpty) 'client': client.trim(),
    });
    final PairingBrowserPolicy? directPolicy = _policyOf(link.directUrl);
    final PairingBrowserPolicy? relayPolicy = _policyOf(link.relayUrl);
    final List<_Way> ways = <_Way>[
      if (link.directUrl case final String direct
          when directPolicy != PairingBrowserPolicy.mixedContent)
        _DirectWay(link, direct, _httpClient(), directTimeout),
      if ((link.relayUrl, openRelay)
          case (final String relay, final RelayOpener open)
          when relayPolicy != PairingBrowserPolicy.mixedContent)
        _RelayWay(link, open(relay, link.fingerprint)),
    ];
    final Map<PairPath, Object> failed = <PairPath, Object>{};
    try {
      final Map<_Way, Future<(_Way, Object?)>> greetings =
          <_Way, Future<(_Way, Object?)>>{
            for (final _Way way in ways) way: _greet(way),
          };
      while (greetings.isNotEmpty) {
        final (_Way way, Object? silent) = await Future.any(greetings.values);
        greetings.remove(way);
        if (silent != null) {
          failed[way.path] = silent;
          continue;
        }
        try {
          return await way.pair(body);
        } on PairingRefused catch (refusal) {
          if (_final.contains(refusal.failure)) rethrow;
          failed[way.path] = refusal;
        } on _NoAnswer catch (silence) {
          failed[way.path] = silence;
        }
      }
    } finally {
      for (final _Way way in ways) {
        way.close().ignore();
      }
    }
    final Object? direct = failed[PairPath.direct];
    final Object? relay = failed[PairPath.relay];
    // The relay is not origin-checked, so its answer says more.
    if (relay is PairingRefused &&
        (direct is! PairingRefused ||
            direct.failure == PairingFailure.originNotAllowed)) {
      throw relay;
    }
    if (direct is PairingRefused) throw direct;
    throw PairingRefused(switch (directPolicy ?? relayPolicy) {
      PairingBrowserPolicy.localNetwork => PairingFailure.localNetworkBlocked,
      PairingBrowserPolicy.mixedContent => PairingFailure.mixedContent,
      null => PairingFailure.unreachable,
    });
  }

  /// What the proven server has said, on whichever way, is its last word. A
  /// secret without an answer may have been used.
  static const Set<PairingFailure> _final = <PairingFailure>{
    PairingFailure.used,
    PairingFailure.expired,
    PairingFailure.revoked,
    PairingFailure.unknown,
    PairingFailure.outcomeUnknown,
  };

  PairingBrowserPolicy? _policyOf(String? address) =>
      address == null ? null : pairingBrowserPolicy(pageOrigin, address);

  /// Never throws: [way] with what kept it from proving the server.
  static Future<(_Way, Object?)> _greet(_Way way) async {
    try {
      await way.greet();
      return (way, null);
    } on Object catch (error) {
      return (way, error);
    }
  }
}

/// One way to the server of a link.
sealed class _Way {
  const _Way(this.link);

  final PairingLink link;

  PairPath get path;

  /// Returns once the server has proved that it is the one of the link.
  Future<void> greet();
  Future<PairedToken> pair(String body);
  Future<void> close();

  PairedToken _answer(int status, Map<String, Object?>? body) {
    if (status != 200) _refuse(status, body);
    final Object? data = body?['data'];
    if (data is! Map<String, Object?>) {
      throw const PairingRefused(PairingFailure.other);
    }
    if (data['fingerprint'] != link.fingerprint) {
      throw const PairingRefused(PairingFailure.wrongServer);
    }
    final Object? bearer = data['token'];
    final Object? tokenId = data['tokenId'];
    final Object? scopes = data['scopes'];
    final DateTime? expiresAt = data['expiresAt'] is String
        ? DateTime.tryParse(data['expiresAt'] as String)
        : null;
    final Object? lifetime = data['lifetimeSeconds'];
    if (bearer is! String ||
        tokenId is! String ||
        scopes is! List<Object?> ||
        expiresAt == null ||
        lifetime is! int) {
      throw const PairingRefused(PairingFailure.other);
    }
    final Object? name = data['serverName'];
    final Object? role = data['role'];
    return PairedToken(
      bearer: bearer,
      tokenId: tokenId,
      role: role is String && role != 'custom' ? role : null,
      scopes: <String>[
        for (final Object? scope in scopes)
          if (scope is String) scope,
      ],
      expiresAt: expiresAt.toUtc(),
      lifetime: Duration(seconds: lifetime),
      serverName: name is String && name.trim().isNotEmpty
          ? name.trim()
          : link.serverName,
      path: path,
    );
  }

  /// Throws the failure an error answer stands for: a [PairingRefused]
  /// when the server refused, [_NoAnswer] when the relay could not reach it.
  Never _refuse(int status, Map<String, Object?>? body) {
    final String? code = reactErrorCode(body);
    final Object? error = body?['error'];
    String? extra(String key) =>
        error is Map<String, Object?> && error[key] is String
        ? error[key] as String
        : null;
    switch (code) {
      case 'pairing_used':
        throw const PairingRefused(PairingFailure.used);
      case 'pairing_expired':
        throw const PairingRefused(PairingFailure.expired);
      case 'pairing_revoked':
        throw const PairingRefused(PairingFailure.revoked);
      case 'pairing_unknown':
        throw const PairingRefused(PairingFailure.unknown);
      case 'origin_not_allowed':
        throw PairingRefused(
          PairingFailure.originNotAllowed,
          origin: extra('origin'),
          configKey: extra('configKey'),
          configFile: extra('configFile'),
        );
      case 'rate_limited' || 'relay_rate_limited' || 'relay_busy':
        throw const PairingRefused(PairingFailure.busy);
      case 'server_offline' || 'relay_timeout' || 'bad_gateway':
        throw const _NoAnswer();
    }
    if (code == null && status >= 500) throw const _NoAnswer();
    if (status == 429) throw const PairingRefused(PairingFailure.busy);
    throw const PairingRefused(PairingFailure.other);
  }
}

/// The address of the server itself. It has proved itself when it names the
/// fingerprint of the link.
final class _DirectWay extends _Way {
  _DirectWay(super.link, String address, this._client, this._timeout)
    : _base = Uri.parse(address);

  final Uri _base;
  final http.Client _client;
  final Duration _timeout;

  @override
  PairPath get path => PairPath.direct;

  Uri _at(String route) {
    final String path = _base.path.endsWith('/')
        ? _base.path.substring(0, _base.path.length - 1)
        : _base.path;
    return _base.replace(path: '$path/api/v1/$route');
  }

  @override
  Future<void> greet() async {
    final http.Response hello = await _ask(_client.get(_at('ping')));
    final Map<String, Object?>? body = _decode(hello.body);
    // No page of React's: something else runs at this address.
    if (hello.statusCode < 500 && body == null) {
      throw const PairingRefused(PairingFailure.wrongServer);
    }
    if (hello.statusCode != 200) _refuse(hello.statusCode, body);
    final Object? data = body?['data'];
    if (data is! Map<String, Object?> ||
        data['serverFingerprint'] != link.fingerprint) {
      throw const PairingRefused(PairingFailure.wrongServer);
    }
  }

  @override
  Future<PairedToken> pair(String body) async {
    final http.Response answer = await _ask(
      _client.post(
        _at('pair'),
        headers: const <String, String>{'Content-Type': 'application/json'},
        body: body,
      ),
    );
    return _answer(answer.statusCode, _decode(answer.body));
  }

  Future<http.Response> _ask(Future<http.Response> pending) async {
    try {
      return await pending.timeout(_timeout);
    } on http.ClientException {
      throw const _NoAnswer();
    } on TimeoutException {
      throw const _NoAnswer();
    }
  }

  @override
  Future<void> close() async => _client.close();

  static Map<String, Object?>? _decode(String text) {
    try {
      final Object? decoded = jsonDecode(text);
      return decoded is Map<String, Object?> ? decoded : null;
    } on FormatException {
      return null;
    }
  }
}

/// Over the relay, which could answer in the place of the server. So the
/// server signs a fresh challenge each time.
final class _RelayWay extends _Way {
  const _RelayWay(super.link, this._relay);

  final IRelayConnection _relay;

  @override
  PairPath get path => PairPath.relay;

  @override
  Future<void> greet() async {
    final String challenge = newChallenge();
    final RelayResponse hello = await _relay.request(
      method: 'GET',
      path: '/api/v1/ping',
      headers: <String, String>{challengeHeader: challenge},
    );
    if (hello.status != 200) _refuse(hello.status, hello.body);
    if (!await _proven(hello, challenge)) {
      throw const PairingRefused(PairingFailure.wrongServer);
    }
  }

  @override
  Future<PairedToken> pair(String body) async {
    final String challenge = newChallenge();
    final RelayResponse answer = await _relay.request(
      method: 'POST',
      path: '/api/v1/pair',
      headers: <String, String>{
        'Content-Type': 'application/json',
        challengeHeader: challenge,
      },
      body: body,
    );
    if (answer.status == 504) {
      throw const PairingRefused(PairingFailure.outcomeUnknown);
    }
    if (answer.status == 200 && !await _proven(answer, challenge)) {
      throw const PairingRefused(PairingFailure.wrongServer);
    }
    return _answer(answer.status, answer.body);
  }

  Future<bool> _proven(RelayResponse response, String challenge) =>
      verifyServerProof(
        response.headers,
        challenge: challenge,
        serverKey: link.serverKey,
        fingerprint: link.fingerprint,
      );

  @override
  Future<void> close() => _relay.close();
}

/// A way that gave no answer of the server's own.
class _NoAnswer implements Exception {
  const _NoAnswer();
}
