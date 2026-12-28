library;

import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:react_web/model/network_info.dart';
import 'package:react_web/model/pairing_link.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/service/client_interfaces.dart';
import 'package:react_web/service/pairing_redeemer.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/alert_store.dart';
import 'package:react_web/state/fleet_actions.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/server_tags_store.dart';
import 'package:react_web/state/undo.dart';
import 'package:test/test.dart';

import 'support/fake_react_client.dart';

ServerCredential _saved(
  String id, {
  String? label,
  String? fingerprint,
  bool remember = true,
}) => ServerCredential(
  id: id,
  label: label ?? id,
  host: '$id.example',
  port: 9696,
  bearer: 'tok_$id.secret',
  fingerprint: fingerprint ?? 'fp-$id',
  remember: remember,
);

PairingLink _link({String? directUrl = 'http://10.0.0.5:9822/react'}) =>
    PairingLink(
      directUrl: directUrl,
      relayUrl: 'wss://relay.example',
      fingerprint: 'fp-new',
      serverKey: 'key',
      tokenId: 'tok_new',
      secret: 'secret',
      expiresAt: DateTime.now().add(const Duration(minutes: 10)),
      serverName: 'New',
      scopes: const <String>['read'],
      lifetime: const Duration(days: 30),
    );

PairedToken _token() => PairedToken(
  bearer: 'tok_new.secret',
  tokenId: 'tok_new',
  scopes: const <String>['read'],
  expiresAt: DateTime.utc(2027),
  lifetime: const Duration(days: 30),
  serverName: 'New',
  path: PairPath.direct,
  role: 'viewer',
);

/// Tells the setup which pairing it ended.
final class _Client extends FakeReactClient implements IPairingClient {
  _Client(this._setup, this._server) : super(name: _server.label);

  final _Setup _setup;
  final ServerCredential _server;

  @override
  Future<void> endPairing() async {
    if (_setup.silent) throw const ReactUnavailable();
    _setup.ended.add(_server.bearer);
  }
}

final class _Setup {
  _Setup(List<ServerCredential> servers) {
    storage.write(
      FleetManager.storageKey,
      jsonEncode(<Map<String, Object?>>[
        for (final ServerCredential cred in servers)
          (cred.remember ? cred : cred.withoutBearer()).toJson(),
      ]),
    );
    for (final ServerCredential cred in servers) {
      if (!cred.remember) {
        tab.write(FleetManager.tokenKey(cred.id), cred.bearer);
      }
    }
    fleet = FleetManager(
      storage: storage,
      session: tab,
      clientFactory: (ServerCredential cred) {
        final _Client client = _Client(this, cred);
        clients.add(client);
        return client;
      },
    );
    tags = ServerTagsStore(storage);
    alerts = AlertStore(storage);
    actions = FleetActions(fleet: fleet, tags: tags, alerts: alerts);
  }

  final InMemoryFleetStorage storage = InMemoryFleetStorage();
  final InMemoryFleetStorage tab = InMemoryFleetStorage();
  final List<FakeReactClient> clients = <FakeReactClient>[];

  /// The tokens that their servers were asked to forget.
  final List<String> ended = <String>[];

  /// Whether the servers answer nothing.
  bool silent = false;
  late final FleetManager fleet;
  late final ServerTagsStore tags;
  late final AlertStore alerts;
  late final FleetActions actions;

  List<String> get ids => <String>[
    for (final ServerCredential cred in fleet.servers) cred.id,
  ];

  void dispose() {
    actions.dispose();
    fleet.dispose();
  }
}

Future<void> _settle() =>
    Future<void>.delayed(const Duration(milliseconds: 20));

void main() {
  group('connecting', () {
    test('every saved server is asked, also one that comes later', () async {
      final _Setup setup = _Setup(<ServerCredential>[_saved('a')]);
      await _settle();
      expect(setup.clients.single.calls, contains('GET /metrics'));

      setup.fleet.add(_saved('b'));
      await _settle();
      expect(setup.clients.last.calls, contains('GET /metrics'));
      setup.dispose();
    });

    test('a listed server that is paired again connects anew', () async {
      final _Setup setup = _Setup(const <ServerCredential>[]);
      final String first = setup.fleet.add(_saved('a', fingerprint: 'fp'));
      final String second = setup.fleet.add(_saved('b', fingerprint: 'fp'));
      await _settle();
      expect(second, first);
      expect(setup.clients.last.calls, contains('GET /metrics'));
      setup.dispose();
    });
  });

  group('pairing', () {
    test('keeps both paths of the link and the rights of the token', () {
      final ServerCredential cred = credentialFor(
        _link(),
        _token(),
        remember: false,
        id: 'new',
      );
      expect(cred.host, '10.0.0.5');
      expect(cred.port, 9822);
      expect(cred.basePath, '/react');
      expect(cred.secure, isFalse);
      expect(cred.relayUrl, 'wss://relay.example');
      expect(cred.role, 'viewer');
      expect(cred.remember, isFalse);
      expect(cred.expiresAt, DateTime.utc(2027));
    });

    test('takes the usual port, and none without a direct address', () {
      ServerCredential of(String? url) => credentialFor(
        _link(directUrl: url),
        _token(),
        remember: true,
        id: 'new',
      );
      expect(of('https://mc.example').port, 443);
      expect(of('http://mc.example/').port, 80);
      expect(of('http://mc.example/').basePath, isEmpty);
      expect(of(null).hasDirect, isFalse);
    });

    test('saves the server that gave the token', () async {
      final _Setup setup = _Setup(const <ServerCredential>[]);
      final String id = await setup.actions.pair(
        _link(),
        redeemer: PairingRedeemer(
          httpClient: () => MockClient(
            (http.Request request) async => http.Response(
              jsonEncode(<String, Object?>{
                'data': <String, Object?>{
                  if (request.method == 'GET') 'serverFingerprint': 'fp-new',
                  'token': 'tok_new.secret',
                  'tokenId': 'tok_new',
                  'role': 'viewer',
                  'scopes': <String>['read'],
                  'expiresAt': '2027-01-01T00:00:00Z',
                  'lifetimeSeconds': 2592000,
                  'serverName': 'New',
                  'fingerprint': 'fp-new',
                },
              }),
              200,
              headers: <String, String>{'content-type': 'application/json'},
            ),
          ),
        ),
        remember: true,
      );
      expect(setup.ids, <String>[id]);
      expect(setup.fleet.servers.single.label, 'New');
      expect(setup.storage.read(FleetManager.storageKey), contains('tok_new'));
      setup.dispose();
    });

    test('a refused link changes nothing', () async {
      final _Setup setup = _Setup(const <ServerCredential>[]);
      await expectLater(
        setup.actions.pair(
          PairingLink(
            directUrl: 'http://10.0.0.5:9822',
            fingerprint: 'fp-new',
            serverKey: 'key',
            tokenId: 'tok_new',
            secret: 'secret',
            expiresAt: DateTime.utc(2020),
            serverName: 'New',
            scopes: const <String>['read'],
            lifetime: const Duration(days: 30),
          ),
          redeemer: PairingRedeemer(
            httpClient: () => MockClient(
              (http.Request request) async => http.Response('{}', 500),
            ),
          ),
          remember: true,
        ),
        throwsA(isA<PairingRefused>()),
      );
      expect(setup.ids, isEmpty);
      setup.dispose();
    });
  });

  group('forgetting', () {
    test('takes entry, token, tags and marks, also of the store', () {
      final _Setup setup = _Setup(<ServerCredential>[
        _saved('a', remember: false),
        _saved('b'),
      ]);
      setup.tags.setTags('a', <String>['survival']);
      setup.alerts.acknowledge(<String>['a/tps', 'a/mspt', 'b/tps']);
      setup.actions.forget('a');

      expect(setup.ids, <String>['b']);
      expect(setup.tab.read(FleetManager.tokenKey('a')), isNull);
      expect(ServerTagsStore(setup.storage).tagsFor('a'), isEmpty);
      final AlertStore stored = AlertStore(setup.storage);
      expect(stored.isAcknowledged('a/tps'), isFalse);
      expect(stored.isAcknowledged('a/mspt'), isFalse);
      expect(stored.isAcknowledged('b/tps'), isTrue);
      setup.dispose();
    });

    test('Undo returns place, token, tags and marks and connects', () async {
      final _Setup setup = _Setup(<ServerCredential>[
        _saved('a'),
        _saved('b', remember: false),
        _saved('c'),
      ]);
      setup.tags.setTags('b', <String>['survival', 'eu']);
      setup.alerts.acknowledge(<String>['b/tps', 'b/mspt']);
      final Undo undo = setup.actions.forget('b');
      final int before = setup.clients.length;
      undo.run();
      await _settle();

      expect(setup.ids, <String>['a', 'b', 'c']);
      expect(setup.tab.read(FleetManager.tokenKey('b')), 'tok_b.secret');
      expect(setup.fleet.pairingEnded('b'), isFalse);
      expect(ServerTagsStore(setup.storage).tagsFor('b'), <String>[
        'eu',
        'survival',
      ]);
      final AlertStore stored = AlertStore(setup.storage);
      expect(stored.isAcknowledged('b/tps'), isTrue);
      expect(stored.isAcknowledged('b/mspt'), isTrue);
      expect(setup.clients.length, before + 1);
      expect(setup.clients.last.calls, contains('GET /metrics'));
      setup.dispose();
    });

    test('a proxy goes and returns with the servers behind it', () {
      final ServerCredential proxy = _saved('proxy');
      final _Setup setup = _Setup(<ServerCredential>[
        proxy,
        ServerCredential.networkMemberOf(proxy, 'Skyblock', '/s/skyblock'),
        _saved('c'),
      ]);
      setup.tags.setTags('proxy~skyblock', <String>['game']);
      final Undo undo = setup.actions.forget('proxy');
      expect(setup.ids, <String>['c']);
      undo.run();
      expect(setup.ids, <String>['proxy', 'proxy~skyblock', 'c']);
      expect(setup.tags.tagsFor('proxy~skyblock'), <String>['game']);
      setup.dispose();
    });

    test('Undo leaves a server alone that was paired again since, and ends the '
        'pairing that nobody has any more', () async {
      final _Setup setup = _Setup(<ServerCredential>[
        _saved('a', fingerprint: 'fp'),
      ]);
      final Undo undo = setup.actions.forget('a');
      setup.fleet.add(_saved('b', fingerprint: 'fp'));
      undo.run();
      await _settle();
      expect(setup.ids, <String>['b']);
      expect(setup.ended, <String>['tok_a.secret']);
      setup.dispose();
    });

    test(
      'ends the pairing on the server only once it cannot come back',
      () async {
        final ServerCredential proxy = _saved('proxy');
        final _Setup setup = _Setup(<ServerCredential>[
          proxy,
          ServerCredential.networkMemberOf(proxy, 'Skyblock', '/s/skyblock'),
          _saved('b'),
        ]);
        final Undo undo = setup.actions.forget('proxy');
        await _settle();
        expect(setup.ended, isEmpty);
        undo.whenGone!();
        await _settle();
        expect(setup.ended, <String>['tok_proxy.secret']);
        expect(setup.clients.last.closed, isTrue);
        setup.dispose();
      },
    );

    test('leaves a pairing alone that a file has brought back', () async {
      final _Setup setup = _Setup(<ServerCredential>[_saved('a')]);
      final String file = setup.actions.exportJson();
      final Undo undo = setup.actions.forget('a');
      setup.actions.importJson(file);
      undo.whenGone!();
      await _settle();
      expect(setup.ended, isEmpty);
      setup.dispose();
    });

    test('says nothing about a server that does not answer', () async {
      final _Setup setup = _Setup(<ServerCredential>[_saved('a')])
        ..silent = true;
      setup.actions.forget('a').whenGone!();
      await _settle();
      expect(setup.ended, isEmpty);
      expect(setup.clients.last.closed, isTrue);
      setup.dispose();
    });

    test('all of them at once, and back in their order', () {
      final _Setup setup = _Setup(<ServerCredential>[_saved('a'), _saved('b')]);
      setup.tags.setTags('a', <String>['x']);
      final Undo undo = setup.actions.forgetAll();
      expect(setup.ids, isEmpty);
      expect(setup.tags.tagsFor('a'), isEmpty);
      undo.run();
      expect(setup.ids, <String>['a', 'b']);
      expect(setup.tags.tagsFor('a'), <String>['x']);
      setup.dispose();
    });
  });

  group('files', () {
    test('an exported list can be imported, and Undo returns the old one', () {
      final _Setup source = _Setup(<ServerCredential>[
        _saved('a'),
        _saved('b'),
      ]);
      expect(source.actions.exportName, 'reactor-fleet-2-servers.json');
      final String file = source.actions.exportJson();
      source.dispose();

      final _Setup setup = _Setup(<ServerCredential>[
        _saved('old', remember: false),
      ]);
      final FleetImport done = setup.actions.importJson(file);
      expect(done.before, 1);
      expect(done.added, 2);
      expect(done.skipped, 0);
      expect(done.error, isNull);
      expect(setup.ids, <String>['a', 'b']);
      expect(setup.tab.read(FleetManager.tokenKey('old')), isNull);

      done.undo!.run();
      expect(setup.ids, <String>['old']);
      expect(setup.tab.read(FleetManager.tokenKey('old')), 'tok_old.secret');
      setup.dispose();
    });

    test('Undo of an import keeps what was paired after it', () {
      final ServerCredential proxy = _saved('proxy');
      final _Setup setup = _Setup(<ServerCredential>[
        _saved('old'),
        _saved('both'),
      ]);
      final _Setup source = _Setup(<ServerCredential>[_saved('a'), proxy]);
      final FleetImport done = setup.actions.importJson(
        source.actions.exportJson(),
      );
      source.dispose();
      setup.fleet
        ..syncNetwork('proxy', <NetworkServer>[
          const NetworkServer(
            name: 'Skyblock',
            address: 'skyblock:25565',
            status: NetworkServerStatus.online,
            players: 0,
            react: true,
            basePath: '/s/skyblock',
          ),
        ])
        ..add(_saved('new'))
        ..add(_saved('again', fingerprint: 'fp-both'));
      expect(setup.ids, hasLength(5));

      done.undo!.run();
      expect(setup.ids, <String>['old', 'new', 'again']);
      setup.dispose();
    });

    test('a file that cannot be read says why and changes nothing', () {
      final _Setup setup = _Setup(<ServerCredential>[_saved('a')]);
      final FleetImport done = setup.actions.importJson('no json');
      expect(done.error, isNotEmpty);
      expect(done.undo, isNull);
      expect(done.added, 0);
      expect(setup.ids, <String>['a']);
      setup.dispose();
    });
  });
}
