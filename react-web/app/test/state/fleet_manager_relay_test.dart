library;

import 'dart:async';

import 'package:react_web/model/identity_info.dart';
import 'package:react_web/model/log_line.dart';
import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/service/client_interfaces.dart';
import 'package:react_web/service/happy_eyeballs_client.dart';
import 'package:react_web/service/react_log_socket_interface.dart';
import 'package:react_web/service/react_socket_interface.dart';
import 'package:react_web/state/connection_manager.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/server_session.dart';
import 'package:test/test.dart';

class _FakeClient implements IReactClient {
  @override
  Future<void> close() async {
    closed = true;
  }

  bool closed = false;
  Completer<IdentityInfo>? pendingIdentity;

  final String serverId;
  int identityCallCount = 0;

  _FakeClient({this.serverId = 'any'});

  @override
  Future<IdentityInfo> identity() async {
    identityCallCount++;
    if (pendingIdentity != null) return pendingIdentity!.future;
    return IdentityInfo(serverName: 'Fake', folia: false, serverId: serverId);
  }

  @override
  Future<ServerSnapshot> metrics() async => ServerSnapshot(
    byId: const <String, SamplerSample>{},
    at: DateTime.utc(2026, 12, 27),
  );
}

/// A direct metrics socket that says nothing.
class _SilentSocket implements IMetricsSocket {
  final StreamController<ServerSnapshot> _frames =
      StreamController<ServerSnapshot>();

  @override
  Stream<ServerSnapshot> get frames => _frames.stream;

  @override
  Future<void> close() => _frames.close();
}

class _SilentLogSocket implements ILogSocket {
  final StreamController<LogBatch> _batches = StreamController<LogBatch>();

  @override
  Stream<LogBatch> get batches => _batches.stream;

  @override
  Future<void> close() => _batches.close();
}

ServerCredential _cred({
  required String id,
  String host = 'localhost',
  int port = 7979,
  String? relayUrl,
  String? fingerprint,
}) => ServerCredential(
  id: id,
  label: host.isNotEmpty ? host : (fingerprint ?? relayUrl ?? 'server'),
  host: host,
  port: port,
  bearer: 'tid.tsig',
  relayUrl: relayUrl,
  fingerprint: fingerprint,
);

void main() {
  group('FleetManager relay transport', () {
    test(
      '(1) credential with relayUrl + fingerprint + relayClientFactory '
      'builds a manager and resolved client is HappyEyeballsClient',
      () async {
        final _FakeClient directClient = _FakeClient(serverId: 'fp:01');
        final _FakeClient relayClient = _FakeClient(serverId: 'fp:01');
        final FleetManager fm = FleetManager(
          storage: InMemoryFleetStorage(),
          clientFactory: (_) => directClient,
          relayClientFactory: (_) => relayClient,
        );
        final ServerCredential cred = _cred(
          id: 'srv-1',
          host: '127.0.0.1',
          port: 7979,
          relayUrl: 'wss://relay.test',
          fingerprint: 'fp:01',
        );
        fm.add(cred);
        expect(fm.sessionFor('srv-1'), isNotNull);
        expect(fm.sessionFor('srv-1')!.client, isA<HappyEyeballsClient>());
      },
    );

    test('(2) relay-only credential (empty host) adds successfully when '
        'relayClientFactory identity returns pinned fingerprint', () async {
      final _FakeClient relayClient = _FakeClient(serverId: 'fp:02');
      final FleetManager fm = FleetManager(
        storage: InMemoryFleetStorage(),
        clientFactory: (_) => _FakeClient(serverId: 'fp:02'),
        relayClientFactory: (_) => relayClient,
      );
      final ServerCredential cred = _cred(
        id: 'srv-2',
        host: '',
        port: 0,
        relayUrl: 'wss://relay.test',
        fingerprint: 'fp:02',
      );
      fm.add(cred);
      expect(fm.sessionFor('srv-2'), isNotNull);
      expect(fm.servers.length, equals(1));
    });

    test('(3) direct-only credential (relayUrl null) behaves as before; '
        'relayClientFactory is never called', () async {
      int relayFactoryCalls = 0;
      final FleetManager fm = FleetManager(
        storage: InMemoryFleetStorage(),
        clientFactory: (_) => _FakeClient(serverId: 'direct:03'),
        relayClientFactory: (_) {
          relayFactoryCalls++;
          return _FakeClient(serverId: 'direct:03');
        },
      );
      final ServerCredential cred = _cred(
        id: 'srv-3',
        host: '127.0.0.1',
        port: 7979,
      );
      fm.add(cred);
      expect(fm.sessionFor('srv-3'), isNotNull);
      expect(
        relayFactoryCalls,
        equals(0),
        reason: 'relayClientFactory must not be called for a direct credential',
      );
    });

    test('(4) relayClientFactory null + relayUrl set + usable host uses direct '
        'leg alone and add() succeeds', () async {
      final FleetManager fm = FleetManager(
        storage: InMemoryFleetStorage(),
        clientFactory: (_) => _FakeClient(serverId: 'direct:04'),
      );
      final ServerCredential cred = _cred(
        id: 'srv-4',
        host: '127.0.0.1',
        port: 7979,
        relayUrl: 'wss://relay.test',
      );
      fm.add(cred);
      expect(fm.sessionFor('srv-4'), isNotNull);
      expect(fm.servers.length, equals(1));
    });

    test('a silent direct address does not keep the relay waiting, '
        'and one that proves the server gets the socket', () async {
      for (final (bool silent, int sockets) in const <(bool, int)>[
        (true, 0),
        (false, 1),
      ]) {
        final _FakeClient direct = _FakeClient(serverId: 'fp:05');
        final _FakeClient relay = _FakeClient(serverId: 'fp:05');
        (silent ? direct : relay).pendingIdentity = Completer<IdentityInfo>();
        int opened = 0;
        int logs = 0;
        final FleetManager fleet = FleetManager(
          storage: InMemoryFleetStorage(),
          clientFactory: (_) => direct,
          relayClientFactory: (_) => relay,
          metricsSocket: (_) {
            opened++;
            return _SilentSocket();
          },
          logSocket: (_) {
            logs++;
            return _SilentLogSocket();
          },
        );
        fleet.add(
          _cred(
            id: 'srv-5',
            relayUrl: 'wss://relay.test',
            fingerprint: 'fp:05',
          ),
        );
        final ServerSession session = fleet.sessionFor('srv-5')!;
        final ConnectionManager connection = session.connection;
        connection.start();
        await Future<void>.delayed(const Duration(milliseconds: 100));
        expect(connection.state, ConnState.live, reason: 'silent: $silent');
        expect(opened, sockets, reason: 'silent: $silent');
        session.logSocketFactory!();
        expect(logs, sockets, reason: 'silent: $silent');
        fleet.dispose();
      }
    });
  });
}
