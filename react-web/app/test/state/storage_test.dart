library;

import 'dart:convert';

import 'package:react_web/model/alert_thresholds.dart';
import 'package:react_web/model/range_history.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/state/alert_store.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/layout_store.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/preferences.dart';
import 'package:react_web/state/range_pick.dart';
import 'package:react_web/state/server_tags_store.dart';
import 'package:react_web/state/use_counts.dart';
import 'package:test/test.dart';

import 'support/fake_react_client.dart';

ServerCredential _saved(String id, {bool remember = true, String? bearer}) =>
    ServerCredential(
      id: id,
      label: 'Server $id',
      host: '$id.example.org',
      port: 9000,
      bearer: bearer ?? 'tok_$id.secret',
      remember: remember,
      linked: true,
    );

FleetManager _tab(
  InMemoryFleetStorage storage, [
  InMemoryFleetStorage? session,
]) => FleetManager(
  storage: storage,
  session: session,
  clientFactory: (ServerCredential _) => FakeReactClient(),
);

List<String> _ids(FleetManager fleet) => <String>[
  for (final ServerCredential cred in fleet.servers) cred.id,
];

void main() {
  group('what the old page stored is read the same way', () {
    test('every key', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write('reactor.fleet', jsonEncode(<Object?>[_saved('a').toJson()]))
        ..write('reactor.fleet.tags', '{"a":["eu","survival"]}')
        ..write('reactor.alerts.acked', '["a/tick-time"]')
        ..write('reactor.alerts.resolved', '["a/gc-time-percent"]')
        ..write(
          'reactor.alerts.thresholds',
          jsonEncode(AlertThresholds.defaults.copyWith(msptWarn: 45).toJson()),
        )
        ..write('reactor.theme', 'dark')
        ..write('reactor.mode', 'advanced')
        ..write('reactor.chart_range', '6h')
        ..write('reactor.actions.used', '{"collect-garbage":3}');
      final FleetManager fleet = _tab(storage);
      expect(fleet.servers.single.label, 'Server a');
      expect(ServerTagsStore(storage).tagsFor('a'), <String>['eu', 'survival']);
      final AlertStore alerts = AlertStore(storage);
      expect(alerts.isAcknowledged('a/tick-time'), isTrue);
      expect(alerts.isAcknowledged('a/gc-time-percent'), isTrue);
      expect(alerts.thresholds.msptWarn, 45);
      final Preferences preferences = Preferences(storage);
      expect(preferences.theme, ThemeChoice.dark);
      expect(preferences.advanced, isTrue);
      expect(RangePick(storage).range, ChartRange.sixHours);
      expect(UseCounts(storage).read(), <String, int>{'collect-garbage': 3});
      fleet.dispose();
    });

    test('a pairing that ends with the tab has its token there', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      final InMemoryFleetStorage session = InMemoryFleetStorage()
        ..write('reactor.token.a', 'tok_a.secret');
      storage.write(
        'reactor.fleet',
        jsonEncode(<Object?>[
          _saved('a', remember: false).withoutBearer().toJson(),
        ]),
      );
      final FleetManager fleet = _tab(storage, session);
      expect(fleet.pairingEnded('a'), isFalse);
      expect(fleet.servers.single.bearer, 'tok_a.secret');
      fleet.dispose();
    });
  });

  group('two tabs over one storage', () {
    test('a server that each of them adds stays', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      final FleetManager first = _tab(storage);
      final FleetManager second = _tab(storage);
      first.add(_saved('a'));
      second.add(_saved('b'));
      expect(_ids(second), unorderedEquals(<String>['a', 'b']));
      expect(_ids(_tab(storage)), unorderedEquals(<String>['a', 'b']));
      first.reload();
      expect(_ids(first), unorderedEquals(<String>['a', 'b']));
    });

    test('forgetting and renaming reach the other tab', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      _tab(storage)
        ..add(_saved('a'))
        ..add(_saved('b'))
        ..dispose();
      final FleetManager first = _tab(storage);
      final FleetManager second = _tab(storage);
      first
        ..remove('a')
        ..rename('b', 'Creative');
      int told = 0;
      second
        ..addListener(() => told++)
        ..reload();
      expect(_ids(second), <String>['b']);
      expect(second.servers.single.label, 'Creative');
      expect(told, 1);
      second.reload();
      expect(told, 1, reason: 'nothing is new');
    });

    test('a rename here and a server from there both stay', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      _tab(storage)
        ..add(_saved('a'))
        ..dispose();
      final FleetManager first = _tab(storage);
      final FleetManager second = _tab(storage);
      first.add(_saved('b'));
      second.rename('a', 'Survival');
      final FleetManager third = _tab(storage);
      expect(
        third.servers.map((ServerCredential cred) => cred.label),
        unorderedEquals(<String>['Survival', 'Server b']),
      );
    });

    test('a token of the other tab is not taken over and not lost', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      final FleetManager first = _tab(storage, InMemoryFleetStorage());
      final FleetManager second = _tab(storage, InMemoryFleetStorage());
      first.add(_saved('a', remember: false));
      second
        ..reload()
        ..add(_saved('b'));
      expect(_ids(second), <String>['b']);
      first.reload();
      expect(_ids(first), unorderedEquals(<String>['a', 'b']));
      expect(first.pairingEnded('a'), isFalse);
      second.remove('b');
      expect(storage.read('reactor.fleet'), contains('"a"'));
    });

    test('tags of both stay', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      final ServerTagsStore first = ServerTagsStore(storage);
      final ServerTagsStore second = ServerTagsStore(storage);
      first.setTags('a', <String>['eu']);
      second.setTags('b', <String>['us']);
      final ServerTagsStore stored = ServerTagsStore(storage);
      expect(stored.tagsFor('a'), <String>['eu']);
      expect(stored.tagsFor('b'), <String>['us']);
      first.reload();
      expect(first.tagsFor('b'), <String>['us']);
    });
  });

  group('a list that cannot be read', () {
    test('is kept until a new pairing or until the person gives it up', () {
      const String broken = '[{"id": "a", "labe';
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write('reactor.fleet', broken);
      final FleetManager fleet = _tab(storage);
      expect(fleet.servers, isEmpty);
      expect(fleet.unreadable, broken);
      fleet.startEmpty();
      expect(fleet.unreadable, isNull);
      expect(storage.read('reactor.fleet'), '[]');

      storage.write('reactor.fleet', broken);
      final FleetManager next = _tab(storage)..add(_saved('b'));
      expect(next.unreadable, isNull);
      expect(_ids(_tab(storage)), <String>['b']);
    });

    test('goes once another tab has written a good one', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write('reactor.fleet', '{broken');
      final FleetManager fleet = _tab(storage);
      _tab(storage).add(_saved('a'));
      fleet.reload();
      expect(fleet.unreadable, isNull);
      expect(_ids(fleet), <String>['a']);
    });

    for (final bool told in <bool>[true, false]) {
      test('a pairing stays after another tab wrote a good one, '
          '${told ? 'heard' : 'not heard'} of here', () {
        final InMemoryFleetStorage storage = InMemoryFleetStorage()
          ..write('reactor.fleet', '{broken');
        final FleetManager fleet = _tab(storage);
        _tab(storage).startEmpty();
        if (told) fleet.reload();
        fleet.add(_saved('b'));
        expect(fleet.unreadable, isNull);
        expect(_ids(_tab(storage)), <String>['b']);
      });
    }

    test('is given up with one word, and what another tab added stays', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write('reactor.fleet', '{broken');
      final FleetManager fleet = _tab(storage);
      _tab(storage).add(_saved('a'));
      fleet.startEmpty();
      expect(fleet.unreadable, isNull);
      expect(_ids(fleet), <String>['a']);
      expect(_ids(_tab(storage)), <String>['a']);
    });

    test('a server that was behind the bad part comes with a good list', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write('reactor.fleet', jsonEncode(<Object?>[_saved('a').toJson()]));
      final FleetManager fleet = _tab(storage);
      final String bad = jsonEncode(<Object?>[
        _saved('a').toJson(),
        _saved('b').toJson(),
        <String, Object?>{'id': 7},
      ]);
      storage.write('reactor.fleet', bad);
      fleet.reload();
      expect(fleet.unreadable, bad);
      final String good = jsonEncode(<Object?>[
        _saved('a').toJson(),
        _saved('b').toJson(),
      ]);
      storage.write('reactor.fleet', good);
      fleet
        ..reload()
        ..rename('a', 'Survival');
      expect(_ids(fleet), <String>['a', 'b']);
      expect(_ids(_tab(storage)), <String>['a', 'b']);
    });

    test('shows the entries that are good and writes over none', () {
      final String raw = jsonEncode(<Object?>[
        _saved('a').toJson(),
        <String, Object?>{'id': 7},
      ]);
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write('reactor.fleet', raw);
      final FleetManager fleet = _tab(storage);
      expect(_ids(fleet), <String>['a']);
      expect(fleet.unreadable, raw);
      fleet.rename('a', 'Survival');
      expect(storage.read('reactor.fleet'), raw);
    });
  });

  group('LayoutStore', () {
    test('keeps sizes and panes, and leaves what it does not know', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage()
        ..write('reactor.layout', '{"later":1,"side":{"open":false}}');
      final LayoutStore layout = LayoutStore(storage);
      expect(layout.sideOpen, isFalse);
      expect(layout.sideWidth, LayoutStore.defaultSideWidth);
      layout
        ..sideWidth = 320
        ..setDockOpen('now', false)
        ..setDockWidth('now', 400)
        ..setSplit('metrics', 260)
        ..close('ended:tok_1');
      final LayoutStore again = LayoutStore(storage);
      expect(again.sideWidth, 320);
      expect(again.dockOpen('now', otherwise: true), isFalse);
      expect(again.dockWidth('now'), 400);
      expect(again.dockOpen('map', otherwise: true), isTrue);
      expect(again.split('metrics'), 260);
      expect(again.closed('ended:tok_1'), isTrue);
      expect(storage.read('reactor.layout'), contains('"later":1'));
    });

    test('an unreadable value means the defaults', () {
      for (final String raw in <String>['nonsense', '[]', '{"side":7}']) {
        final LayoutStore layout = LayoutStore(
          InMemoryFleetStorage()..write('reactor.layout', raw),
        );
        expect(layout.sideOpen, isTrue, reason: raw);
        expect(layout.dockWidth('now'), LayoutStore.defaultDockWidth);
      }
    });
  });
}
