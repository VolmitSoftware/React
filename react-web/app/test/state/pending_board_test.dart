library;

import 'package:react_web/model/control_item.dart';
import 'package:react_web/model/plugin_api_pack.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/model/server_revisions.dart';
import 'package:react_web/model/world_settings.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/edits.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/memory_fleet_storage.dart';

import 'package:react_web/state/pack_drafts.dart';
import 'package:react_web/state/pending_board.dart';
import 'package:react_web/state/server_session.dart';
import 'package:react_web/state/undo.dart';
import 'package:test/test.dart';

import 'support/fake_react_client.dart';

class _PackClient extends FakeReactClient {
  final Map<String, String> installed = <String, String>{
    'towns': 'id = "towns"',
  };

  @override
  Future<PluginApiCatalog> pluginApiPacks() async =>
      PluginApiCatalog.fromJson(<String, Object?>{
        'packs': <Object?>[
          for (final String id in installed.keys) <String, Object?>{'id': id},
        ],
      });

  @override
  Future<PluginApiValidationResult> validatePluginApiPack(
    String content,
  ) async => PluginApiValidationResult(
    valid: packIdIn(content) != null,
    id: packIdIn(content) ?? '',
    metricCount: 1,
    message: packIdIn(content) == null ? 'No id' : 'Valid',
  );

  @override
  Future<PluginApiPack> installPluginApiPack(String id, String content) async {
    installed[id] = content;
    return PluginApiPack.fromJson(<String, Object?>{'id': id});
  }
}

void main() {
  late FakeReactClient client;
  late FleetManager fleet;
  late List<bool> warnings;
  late PendingBoard board;

  void open(FakeReactClient with_) {
    client = with_;
    warnings = <bool>[];
    fleet =
        FleetManager(
          storage: InMemoryFleetStorage(),
          clientFactory: (ServerCredential _) => client,
        )..add(
          const ServerCredential(
            id: 'a',
            label: 'Survival',
            host: 'a.example.org',
            port: 9000,
            bearer: 'tok_a.secret',
          ),
        );
    board = PendingBoard(fleet, warnings.add);
  }

  tearDown(() {
    board.dispose();
    fleet.dispose();
  });

  test(
    'counts edits of every kind, warns once and says where they are',
    () async {
      open(
        FakeReactClient(
          features: <ControlItem>[
            controlItem('ai', knobs: <String, Object?>{'a': 1}),
          ],
          worlds: <WorldSettings>[
            const WorldSettings(
              key: 'w',
              name: 'world',
              pressureMode: PressureMode.normal,
              budgetMs: 35,
              panicMs: 50,
              releaseMs: 28,
            ),
          ],
        ),
      );
      final ServerSession session = fleet.sessionFor('a')!;
      expect(board.countOf('a'), 0);
      expect(client.calls, isNot(contains('GET /features')));

      await session.worlds.load();
      session.worlds.stage('world', WorldLimit.budget, 30);
      expect(
        session.edits.place,
        const TuningPlace('a', tab: TuningTab.worlds),
      );
      await session.features.load();
      session.features.stageKnob('ai', 'a', 2);
      expect(board.countOf('a'), 2);
      expect(session.edits.countOf(RevisionKind.worlds), 1);
      expect(warnings, <bool>[true]);
      expect(session.edits.place, const TuningPlace('a'));

      final Undo undo = session.edits.discard();
      expect(board.countOf('a'), 0);
      expect(warnings, <bool>[true, false]);
      undo.run();
      expect(board.countOf('a'), 2);

      final SaveResult result = await session.edits.save();
      expect((result.saved, result.failed), (2, 0));
      expect(board.countOf('a'), 0);
      expect(client.worldList.single.budgetMs, 30);
    },
  );

  test('a forgotten server leaves no edits behind', () async {
    open(
      FakeReactClient(
        features: <ControlItem>[
          controlItem('ai', knobs: <String, Object?>{'a': 1}),
        ],
      ),
    );
    final ServerSession session = fleet.sessionFor('a')!;
    await session.features.load();
    session.features.stageKnob('ai', 'a', 2);
    fleet.remove('a');
    expect(board.servers, isEmpty);
    expect(warnings, <bool>[true, false]);
  });

  test('the text of a pack counts until it is saved', () async {
    final _PackClient packs = _PackClient();
    open(packs);
    final ServerSession session = fleet.sessionFor('a')!;
    await session.packs.load();
    const String saved = 'id = "towns"';
    session.drafts.write('towns', '$saved\n# more', saved: saved);
    expect(board.countOf('a'), 1);
    expect(session.edits.count, 0);
    expect(session.drafts.place, const PacksPlace('a', pack: 'towns'));
    session.drafts.write('towns', saved, saved: saved);
    expect(board.countOf('a'), 0);

    session.drafts.write('towns', '$saved\n# more', saved: saved);
    expect((await session.drafts.save('towns')).saved, 1);
    expect(packs.installed['towns'], '$saved\n# more');
    expect(board.countOf('a'), 0);
  });

  test('a text that takes the id of another pack waits for a word', () async {
    final _PackClient packs = _PackClient();
    open(packs);
    final ServerSession session = fleet.sessionFor('a')!;
    await session.packs.load();
    session.drafts.write(PacksPlace.newPack, 'id = "towns"', saved: '');
    final SaveResult refused = await session.drafts.save(PacksPlace.newPack);
    expect(refused.failed, 1);
    expect(refused.error, isA<PackTaken>());
    expect(session.drafts.has(PacksPlace.newPack), isTrue);
    expect(
      (await session.drafts.save(PacksPlace.newPack, replaces: true)).saved,
      1,
    );

    session.drafts.write(PacksPlace.newPack, 'name = "x"', saved: '');
    await session.drafts.save(PacksPlace.newPack);
    expect(session.drafts.errorOf(PacksPlace.newPack), isA<ReactBadRequest>());
  });
}
