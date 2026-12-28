import 'dart:convert';
import 'dart:io';

import 'package:clock/clock.dart';
import 'package:http/http.dart' as http;
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:react_web/sample/sample_server.dart';

import '../../tool/fake_server/plugin_source.dart';
import '../../tool/fake_server/server_profile.dart';
import '../../tool/sample/record.dart';
import 'test_server_key.dart';

export '../../tool/fake_server/server_profile.dart'
    show FakeServerProfile, ServerHealth;

/// One React server for tests: the sample server with a switch for each thing
/// that can go wrong. Only [recorded] and [answers] know the shapes.
final class TestServer {
  TestServer(
    this.profile, {
    this.role = 'admin',
    this.ended,
    this.change,
    this.members,
    this.relayKey,
  });

  /// `survival`, a healthy Paper server.
  TestServer.named(
    String label, {
    int index = 0,
    ServerHealth health = ServerHealth.healthy,
    String role = 'admin',
    String? ended,
    void Function(SampleJson answers)? change,
    TestServerKey? relayKey,
  }) : this(
         FakeServerProfile(index, label: label, health: health, brand: 'Paper'),
         role: role,
         ended: ended,
         change: change,
         relayKey: relayKey,
       );

  /// A proxy with [members] behind it, which are reached through it.
  TestServer.proxy(
    String label, {
    int index = 7,
    String role = 'admin',
    List<TestServer> members = const <TestServer>[],
  }) : this(
         FakeServerProfile(index, label: label, brand: 'Velocity'),
         role: role,
         members: members,
       );

  final FakeServerProfile profile;
  final String role;

  /// The servers behind a proxy, null for a server that is none.
  final List<TestServer>? members;

  /// What the server signs with when only the relay leads to it.
  final TestServerKey? relayKey;

  /// `token_revoked` or `token_expired` when the pairing has ended.
  String? ended;

  /// Changes the recorded answers before the first request, by their path.
  final void Function(SampleJson answers)? change;

  /// Answers nothing, as a server that was stopped.
  bool down = false;

  /// How long each answer takes.
  Duration delay = Duration.zero;

  /// How long the answers of a path take beyond that.
  final Map<String, Duration> delays = <String, Duration>{};

  /// Answers by status and code instead, for a `METHOD path`, a path or `*`.
  final Map<String, (int, String)> faults = <String, (int, String)>{};

  /// Every request as `METHOD path?query`, in the order they came.
  final List<String> calls = <String>[];

  static final PluginControlSource _controls = PluginControlSource.read(
    PluginControlSource.defaultContent(),
  );

  String get id => profile.slug;
  String get host => '$id.test';

  ServerCredential get credential {
    final ServerCredential direct = sampleCredential(profile, host, role: role);
    return switch (relayKey) {
      final TestServerKey key => direct.copyWith(
        host: '',
        port: 0,
        relayUrl: 'wss://relay.test',
        serverKey: key.serverKey,
        fingerprint: key.fingerprint,
      ),
      null => direct,
    };
  }

  String? _token;

  /// The entry as a browser keeps it.
  String get savedText => jsonEncode(credential.toJson());

  /// A link that pairs this server.
  String link({
    String role = 'operator',
    Duration works = const Duration(minutes: 10),
    String? label,
  }) {
    _linkEnds = clock.now().add(works);
    return profile.pairingLink(
      appUrl: 'https://react.test',
      directUrl: Uri.parse('https://$host'),
      tokenId: 'tok_${id.padLeft(16, '0')}',
      secret: 'S' * 43,
      expiresAt: _linkEnds!,
      role: role,
      lifetime: const Duration(days: 12),
      label: label,
    );
  }

  DateTime? _linkEnds;

  /// How the browser called itself when it paired.
  String? pairedAs;

  /// What the server gives for a link of its own.
  http.Response _pair(String body) {
    pairedAs = (jsonDecode(body) as SampleJson)['client'] as String?;
    ended = null;
    _server = _open();
    return http.Response(
      jsonEncode(<String, Object?>{
        'data': <String, Object?>{
          'token': sampleToken(profile),
          'tokenId': sampleToken(profile).split('.').first,
          'role': role,
          'scopes': roleScopes[role],
          'expiresAt': clock
              .now()
              .add(const Duration(days: 12))
              .toUtc()
              .toIso8601String(),
          'lifetimeSeconds': const Duration(days: 12).inSeconds,
          'fingerprint': profile.fingerprint,
          'serverName': profile.label,
        },
      }),
      200,
    );
  }

  late SampleServer _server = _open();

  /// The answers of the server as they stand, which writes have changed.
  SampleJson get answers => _server.answers;

  SampleServer _open() {
    final DateTime now = clock.now();
    final DateTime at = DateTime.fromMillisecondsSinceEpoch(
      now.millisecondsSinceEpoch,
    );
    final SampleJson recorded = switch (members) {
      final List<TestServer> members => recordProxy(
        profile,
        <(FakeServerProfile, {bool answers})>[
          for (final TestServer member in members)
            (member.profile, answers: !member.down),
        ],
        at: at,
        controls: _controls,
        role: role,
      ),
      null => recordServer(
        profile,
        at: at,
        controls: _controls,
        role: role,
        ended: ended,
      ),
    };
    // Through text once, as over a network: plain maps and lists.
    final SampleJson plain =
        jsonDecode(jsonEncode(recorded)) as Map<String, Object?>;
    if (_token case final String token) plain['token'] = token;
    final SampleJson answers = plain['answers']! as SampleJson;
    if (relayKey case final TestServerKey key) {
      (answers['ping']! as SampleJson)['serverFingerprint'] = key.fingerprint;
    }
    change?.call(answers);
    return SampleServer(
      plain,
      pack: (List<int> bytes) async => gzip.encode(bytes),
    );
  }

  /// Moves the readings of [sampler] to around [value] from now on.
  void set(String sampler, double value) {
    final List<Object?> samplers = answers['metrics']! as List<Object?>;
    final SampleJson found = samplers.cast<SampleJson>().firstWhere(
      (SampleJson each) => each['id'] == sampler,
    );
    found['value'] = value;
  }

  /// Every write so far.
  Iterable<String> get writes =>
      calls.where((String call) => !call.startsWith('GET '));

  /// Answers [request], for a server behind it by what follows [base].
  Future<http.Response> answer(http.Request request, {String base = ''}) async {
    for (final TestServer member in members ?? const <TestServer>[]) {
      final String behind = memberPath(member.profile);
      if (request.url.path.startsWith('$behind/api/v1/')) {
        // Servers behind a proxy are reached with the pairing of the proxy.
        member._token = sampleToken(profile);
        return member.answer(request, base: behind);
      }
    }
    final String path = request.url.path.substring('$base/api/v1/'.length);
    final String query = request.url.hasQuery ? '?${request.url.query}' : '';
    calls.add('${request.method} $path$query');
    final Duration wait = delay + (delays[path] ?? Duration.zero);
    if (wait > Duration.zero) await Future<void>.delayed(wait);
    if (down) throw http.ClientException('Connection refused', request.url);
    final bool late =
        path == 'pair' && (_linkEnds?.isBefore(clock.now()) ?? false);
    final (int, String)? fault = late
        ? (410, 'pairing_expired')
        : faults['${request.method} $path'] ?? faults[path] ?? faults['*'];
    if (fault != null) {
      return http.Response(
        jsonEncode(<String, Object?>{
          'error': <String, Object?>{'message': fault.$2, 'code': fault.$2},
        }),
        fault.$1,
      );
    }
    if (path == 'pair') return _pair(request.body);
    return _server.answer(request, path);
  }
}
