library;

import 'dart:async';

import 'package:react_web/localization/reactor_text.dart';
import 'package:react_web/localization/text/shared_text.dart';
import 'package:react_web/model/action_descriptor.dart';
import 'package:react_web/model/role_info.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/grants.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/server_session.dart';
import 'package:test/test.dart';

import 'support/fake_react_client.dart';

const List<String> _viewer = <String>['read'];
const List<String> _operator = <String>['read', 'op:execute'];
const List<String> _admin = <String>[
  'read',
  'op:execute',
  'console:read',
  'console:execute',
  'admin',
];

final class _Client extends FakeReactClient {
  _Client({this.scopes = _admin, this.ends, this.whoamiError, super.role});

  final List<String> scopes;
  final DateTime? ends;
  final Object? whoamiError;

  @override
  Future<RoleInfo> whoami() async {
    calls.add('GET /whoami');
    if (whoamiError case final Object error) throw error;
    return RoleInfo(role: role, scopes: scopes, expiresAt: ends);
  }
}

FleetManager _fleet(
  FakeReactClient client, {
  String? role,
  List<String> scopes = const <String>[],
  String bearer = 'tok_a.secret',
}) =>
    FleetManager(
      storage: InMemoryFleetStorage(),
      clientFactory: (ServerCredential _) => client,
    )..add(
      ServerCredential(
        id: 'a',
        label: 'A',
        host: 'localhost',
        port: 9696,
        bearer: bearer,
        role: role,
        scopes: scopes,
      ),
    );

Future<void> _settle() =>
    Future<void>.delayed(const Duration(milliseconds: 10));

String? _reason(Grant grant) => switch (grant) {
  Allowed() => null,
  Refused(:final String reason) => reason,
};

ActionDescriptor _action({required bool destructive}) => ActionDescriptor(
  id: 'purge',
  name: 'Purge',
  description: '',
  destructive: destructive,
  params: const <ActionParam>[],
);

void main() {
  final String operator = reactorText(SharedText.grantNeedsOperator);
  final String admin = reactorText(SharedText.grantNeedsAdmin);
  final String console = reactorText(SharedText.grantNeedsConsole);

  final Map<String, (RoleInfo, Map<Need, bool>)> roles =
      <String, (RoleInfo, Map<Need, bool>)>{
        'viewer': (
          const RoleInfo(role: 'viewer', scopes: _viewer),
          <Need, bool>{
            Need.operate: false,
            Need.administer: false,
            Need.readLog: false,
            Need.sendCommand: false,
            Need.teleport: false,
          },
        ),
        'operator': (
          const RoleInfo(role: 'operator', scopes: _operator),
          <Need, bool>{
            Need.operate: true,
            Need.administer: false,
            Need.readLog: false,
            Need.sendCommand: false,
            Need.teleport: false,
          },
        ),
        'admin': (
          const RoleInfo(role: 'admin', scopes: _admin),
          <Need, bool>{for (final Need need in Need.values) need: true},
        ),
        'custom with the log only': (
          const RoleInfo(
            role: 'custom',
            scopes: <String>['read', 'console:read'],
          ),
          <Need, bool>{
            Need.operate: false,
            Need.administer: false,
            Need.readLog: true,
            Need.sendCommand: false,
            Need.teleport: false,
          },
        ),
        'a role this page does not know': (
          const RoleInfo(role: 'moderator', scopes: _viewer),
          <Need, bool>{for (final Need need in Need.values) need: true},
        ),
      };

  test('every role that is known has a word', () {
    expect(roleWord('operator'), 'Operator');
    expect(roleWord('custom'), 'Custom');
    expect(roleWord('moderator'), 'moderator');
    expect(roleWord(''), isNull);
    expect(roleWord(null), isNull);
  });

  for (final MapEntry<String, (RoleInfo, Map<Need, bool>)> entry
      in roles.entries) {
    test('rights of ${entry.key}', () {
      expect(<Need, bool>{
        for (final Need need in Need.values)
          need: roleAllows(entry.value.$1, need),
      }, entry.value.$2);
    });
  }

  test('without a known role the server decides', () {
    for (final Need need in Need.values) {
      expect(roleAllows(null, need), isTrue, reason: need.name);
    }
  });

  test('a destructive action needs an admin', () {
    expect(needOf(_action(destructive: true)), Need.administer);
    expect(needOf(_action(destructive: false)), Need.operate);
  });

  group('grantFor', () {
    test('says which right is missing', () async {
      final FleetManager fleet = _fleet(
        _Client(),
        role: 'viewer',
        scopes: _viewer,
      );
      final ServerSession session = fleet.sessionFor('a')!;
      session.connection.start();
      await _settle();
      expect(
        <Need, String?>{
          for (final Need need in Need.values)
            need: _reason(grantFor(session, need)),
        },
        <Need, String?>{
          Need.operate: operator,
          Need.administer: admin,
          Need.readLog: console,
          Need.sendCommand: console,
          Need.teleport: admin,
        },
      );
      fleet.dispose();
    });

    test('the role of the server wins over the saved one', () async {
      final FleetManager fleet = _fleet(
        _Client(),
        role: 'viewer',
        scopes: _viewer,
      );
      final ServerSession session = fleet.sessionFor('a')!;
      session.connection.start();
      await _settle();
      expect(grantFor(session, Need.administer), isA<Refused>());
      await session.roles!.whoami();
      expect(grantFor(session, Need.administer), isA<Allowed>());
      fleet.dispose();
    });

    test('without a live connection only the log can be read', () {
      final FleetManager fleet = _fleet(
        _Client(),
        role: 'admin',
        scopes: _admin,
      );
      final ServerSession session = fleet.sessionFor('a')!;
      final String offline = reactorText(SharedText.grantNoConnection);
      for (final Need need in Need.values) {
        expect(
          _reason(grantFor(session, need)),
          need == Need.readLog ? isNull : offline,
          reason: need.name,
        );
      }
      fleet.dispose();
    });

    test('an ended pairing comes before every other reason', () async {
      final FleetManager fleet = _fleet(
        _Client()..metricsError = const ReactRevoked(),
        role: 'viewer',
        scopes: _viewer,
      );
      final ServerSession session = fleet.sessionFor('a')!;
      session.connection.start();
      await _settle();
      final String ended = reactorText(SharedText.pairEndedState);
      for (final Need need in Need.values) {
        expect(_reason(grantFor(session, need)), ended, reason: need.name);
      }
      fleet.dispose();
    });
  });

  group('ServerRoles', () {
    test('asks once and tells its listeners', () async {
      final _Client client = _Client(role: 'operator', scopes: _operator);
      final FleetManager fleet = _fleet(client);
      final ServerRoles roles = ServerRoles(fleet);
      int told = 0;
      roles.addListener(() => told++);
      roles
        ..ask(<String>['a'])
        ..ask(<String>['a']);
      await _settle();
      expect(client.count('GET /whoami'), 1);
      expect(roleOf(fleet.sessionFor('a')!)?.role, 'operator');
      expect(told, 1);
      roles.dispose();
      fleet.dispose();
    });

    test('keeps the end of the pairing that the server names', () async {
      final DateTime end = DateTime.utc(2027, 1, 20, 10);
      final FleetManager fleet = _fleet(_Client(ends: end));
      final ServerRoles roles = ServerRoles(fleet)..ask(<String>['a']);
      await _settle();
      expect(fleet.servers.single.expiresAt, end);
      expect(fleet.sessionFor('a')!.credential.expiresAt, end);
      roles.dispose();
      fleet.dispose();
    });

    test('a refused question tells nobody and keeps the saved role', () async {
      final FleetManager fleet = _fleet(
        _Client(whoamiError: const ReactForbidden()),
        role: 'operator',
        scopes: _operator,
      );
      int told = 0;
      final ServerRoles roles = ServerRoles(fleet)
        ..addListener(() => told++)
        ..ask(<String>['a']);
      await _settle();
      expect(told, 0);
      expect(fleet.sessionFor('a')!.roles!.known, isNull);
      expect(roleOf(fleet.sessionFor('a')!)?.role, 'operator');
      roles.dispose();
      fleet.dispose();
    });

    test('asks again after the server was paired again', () async {
      final _Client client = _Client();
      final FleetManager fleet = _fleet(client);
      final ServerRoles roles = ServerRoles(fleet)..ask(<String>['a']);
      await _settle();
      fleet.add(
        const ServerCredential(
          id: 'a',
          label: 'A',
          host: 'localhost',
          port: 9696,
          bearer: 'tok_b.secret',
        ),
      );
      roles.ask(<String>['a']);
      await _settle();
      expect(client.count('GET /whoami'), 2);
      roles.dispose();
      fleet.dispose();
    });
  });
}
