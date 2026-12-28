import 'dart:convert';

import 'package:crypto/crypto.dart';

/// How a fake server is doing; it sets its sampler values, incidents and
/// log lines.
enum ServerHealth { healthy, degraded, critical }

/// One fake React server of the fleet: its name, base path, key and health.
final class FakeServerProfile {
  static const List<(String, ServerHealth, String)> _presets =
      <(String, ServerHealth, String)>[
        ('Survival', ServerHealth.healthy, 'Paper'),
        ('Skyblock', ServerHealth.critical, 'Purpur'),
        ('Lobby', ServerHealth.degraded, 'Folia'),
        ('Creative', ServerHealth.healthy, 'Paper'),
        ('Minigames', ServerHealth.degraded, 'Purpur'),
        ('Factions', ServerHealth.critical, 'Paper'),
        ('Events', ServerHealth.healthy, 'Folia'),
        ('Hub', ServerHealth.healthy, 'Paper'),
      ];

  static int get maxServers => _presets.length;

  final int index;
  final int playerCount;

  const FakeServerProfile(
    this.index, {
    this.playerCount = 40,
    this._label,
    this._health,
    this._brand,
  });

  final String? _label;
  final ServerHealth? _health;
  final String? _brand;

  static List<FakeServerProfile> fleet(int count, {int players = 40}) {
    if (count < 1 || count > maxServers) {
      throw RangeError.range(count, 1, maxServers, 'servers');
    }
    return List<FakeServerProfile>.generate(
      count,
      (int index) => FakeServerProfile(index, playerCount: players),
    );
  }

  /// The first path segment this server answers under (`/s1/api/v1/...`).
  String get slug => 's${index + 1}';
  String get label => _label ?? _presets[index].$1;
  ServerHealth get health => _health ?? _presets[index].$2;
  String get brand => _brand ?? _presets[index].$3;
  bool get folia => brand == 'Folia';
  bool get isCritical => health == ServerHealth.critical;
  bool get isStressed => health != ServerHealth.healthy;
  int get keySeed => 17 + index * 31;

  /// [healthy] on a healthy server, [critical] on a critical one, and a
  /// value between them on a degraded one.
  double level(double healthy, double critical) => switch (health) {
    ServerHealth.healthy => healthy,
    ServerHealth.critical => critical,
    ServerHealth.degraded => healthy + (critical - healthy) * 0.55,
  };

  /// The server key as links carry it: an Ed25519 SubjectPublicKeyInfo
  /// (the 12-byte X.509 header and 32 key bytes) in base64url.
  String get publicKey => base64Url
      .encode(<int>[
        0x30,
        0x2a,
        0x30,
        0x05,
        0x06,
        0x03,
        0x2b,
        0x65,
        0x70,
        0x03,
        0x21,
        0x00, //
        for (int index = 0; index < 32; index++) (keySeed + index * 7) % 256,
      ])
      .replaceAll('=', '');

  String get fingerprint => sha256
      .convert(base64Url.decode(base64Url.normalize(publicKey)))
      .toString();

  /// The plugin's `PairingLink`: `<appUrl>/pair#RCT3.<base64url JSON>`.
  String pairingLink({
    required String appUrl,
    required Uri directUrl,
    required String tokenId,
    required String secret,
    required DateTime expiresAt,
    required String role,
    required Duration lifetime,
    String? label,
  }) {
    final Map<String, Object?> payload = <String, Object?>{
      'v': 1,
      'directUrl': directUrl.toString(),
      'fingerprint': fingerprint,
      'serverKey': publicKey,
      'tokenId': tokenId,
      'secret': secret,
      'expiresAt': '${expiresAt.toUtc().toIso8601String().split('.').first}Z',
      'serverName': this.label,
      'scopes': roleScopes[role],
      'role': role,
      'lifetimeSeconds': lifetime.inSeconds,
      'label': ?label,
    };
    final String encoded = base64Url
        .encode(utf8.encode(jsonEncode(payload)))
        .replaceAll('=', '');
    return '$appUrl/pair#RCT3.$encoded';
  }
}

/// The plugin's `WebRole` scopes.
const Map<String, List<String>> roleScopes = <String, List<String>>{
  'viewer': <String>['read'],
  'operator': <String>['read', 'op:execute'],
  'admin': <String>[
    'read',
    'op:execute',
    'admin',
    'console:read',
    'console:execute',
  ],
};
