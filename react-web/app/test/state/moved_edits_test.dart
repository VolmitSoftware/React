library;

import 'dart:convert';

import 'package:react_web/model/control_item.dart';
import 'package:react_web/model/network_info.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/state/alert_store.dart';
import 'package:react_web/state/edits.dart';
import 'package:react_web/state/fleet_actions.dart';
import 'package:react_web/state/fleet_export.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/server_session.dart';
import 'package:react_web/state/server_tags_store.dart';
import 'package:react_web/state/undo.dart';
import 'package:test/test.dart';

import 'support/fake_react_client.dart';

ServerCredential _paired(String token, {String fingerprint = 'fp'}) =>
    ServerCredential(
      id: 'a',
      label: 'Survival',
      host: 'a.example.org',
      port: 9000,
      bearer: '$token.secret',
      fingerprint: fingerprint,
    );

void main() {
  late InMemoryFleetStorage storage;
  late FleetManager fleet;
  late FleetActions actions;
  late int speed;

  setUp(() {
    speed = 1;
    storage = InMemoryFleetStorage();
    fleet = FleetManager(
      storage: storage,
      clientFactory: (ServerCredential _) => FakeReactClient(
        features: <ControlItem>[
          controlItem('ai', knobs: <String, Object?>{'speed': speed}),
        ],
      ),
    )..add(_paired('tok_1'));
    actions = FleetActions(
      fleet: fleet,
      tags: ServerTagsStore(storage),
      alerts: AlertStore(storage),
    );
  });

  tearDown(() {
    actions.dispose();
    fleet.dispose();
  });

  Future<void> edit(String id) async {
    final ServerSession session = fleet.sessionFor(id)!;
    await session.features.load();
    session.features.stageKnob('ai', 'speed', 5);
    session.config.edit('main.tick', 3);
    session.drafts.write('towns', 'id = "towns"', saved: '');
  }

  Future<void> mustHaveEdits(String id) async {
    final ServerSession session = fleet.sessionFor(id)!;
    expect((session.edits.count, session.drafts.count), (2, 1));
    expect(session.drafts.textOf('towns'), 'id = "towns"');
    await session.features.load();
    expect(session.features.items.single.knobs.single.value, 5);
    expect(session.config.valueOf('main.tick'), 3);
  }

  test('a new pairing of the same server keeps its edits', () async {
    await edit('a');
    final ServerSession before = fleet.sessionFor('a')!;
    fleet.add(_paired('tok_2'));
    expect(fleet.sessionFor('a'), isNot(same(before)));
    await mustHaveEdits('a');
  });

  test('a new pairing in another tab keeps them too', () async {
    await edit('a');
    storage.write(
      FleetManager.storageKey,
      jsonEncode(<Object?>[_paired('tok_2').toJson()]),
    );
    fleet.reload();
    expect(fleet.sessionFor('a')!.credential.bearer, 'tok_2.secret');
    await mustHaveEdits('a');
  });

  test('another server under the same entry gets none', () async {
    await edit('a');
    storage.write(
      FleetManager.storageKey,
      jsonEncode(<Object?>[_paired('tok_2', fingerprint: 'other').toJson()]),
    );
    fleet.reload();
    final ServerSession session = fleet.sessionFor('a')!;
    expect((session.edits.count, session.drafts.count), (0, 0));
  });

  test('a value that changed meanwhile marks the edit', () async {
    await edit('a');
    speed = 2;
    fleet.add(_paired('tok_2'));
    final ServerSession session = fleet.sessionFor('a')!;
    expect(session.features.editOf('ai', 'speed')!.moved, isFalse);
    await session.features.load();
    final StagedEdit edited = session.features.editOf('ai', 'speed')!;
    expect((edited.value, edited.base, edited.moved), (5, 1, true));
  });

  test('a server behind a proxy that is paired again keeps them', () async {
    fleet.syncNetwork('a', const <NetworkServer>[
      NetworkServer(
        name: 'Skyblock',
        address: 'skyblock:25565',
        status: NetworkServerStatus.online,
        players: 0,
        react: true,
        basePath: '/s/skyblock',
      ),
    ]);
    final String member = fleet.servers.last.id;
    await edit(member);
    fleet.add(_paired('tok_2'));
    expect(fleet.sessionFor(member)!.credential.bearer, 'tok_2.secret');
    await mustHaveEdits(member);
  });

  test('Undo of forgetting brings them back', () async {
    await edit('a');
    final Undo undo = actions.forget('a');
    undo.run();
    await mustHaveEdits('a');
  });

  test('an import and its Undo keep them', () async {
    await edit('a');
    final FleetImport same = actions.importJson(actions.exportJson());
    await mustHaveEdits('a');
    same.undo!.run();
    await mustHaveEdits('a');

    final FleetImport other = actions.importJson(
      buildFleetExportJson(<ServerCredential>[
        _paired('tok_3', fingerprint: 'other').withId('z'),
      ]),
    );
    expect(other.error, isNull);
    expect(fleet.sessionFor('a'), isNull);
    other.undo!.run();
    await mustHaveEdits('a');
  });

  test('a second save waits for the first', () async {
    await edit('a');
    final ServerSession session = fleet.sessionFor('a')!;
    final List<bool> seen = <bool>[];
    session.edits.addListener(() => seen.add(session.edits.saving));
    final Future<SaveResult> first = session.edits.save();
    expect(session.edits.saving, isTrue);
    expect(session.edits.save(), same(first));
    await first;
    expect(session.edits.saving, isFalse);
    expect(seen.first, isTrue);
    expect(seen.last, isFalse);
    final FakeReactClient client = session.client as FakeReactClient;
    expect(client.count('PUT /features/ai/config speed'), 1);
  });
}
