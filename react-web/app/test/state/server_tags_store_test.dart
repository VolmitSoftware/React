library;

import 'package:react_web/state/fleet_storage.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/server_tags_store.dart';
import 'package:test/test.dart';

void main() {
  group('ServerTagsStore', () {
    test('setTags deduplicates and sorts tags', () {
      final FleetStorage storage = InMemoryFleetStorage();
      final ServerTagsStore store = ServerTagsStore(storage);

      store.setTags('s1', <String>['prod', 'prod', 'eu']);

      expect(store.tagsFor('s1'), equals(<String>['eu', 'prod']));
    });

    test('tags persist across a new store instance', () {
      final FleetStorage storage = InMemoryFleetStorage();
      final ServerTagsStore store1 = ServerTagsStore(storage);
      store1.setTags('s1', <String>['prod', 'eu']);

      final ServerTagsStore store2 = ServerTagsStore(storage);
      expect(store2.tagsFor('s1'), equals(<String>['eu', 'prod']));
    });

    test('setTags with empty list removes the entry', () {
      final FleetStorage storage = InMemoryFleetStorage();
      final ServerTagsStore store = ServerTagsStore(storage);
      store.setTags('s1', <String>['prod']);
      store.setTags('s1', <String>[]);

      expect(store.tagsFor('s1'), isEmpty);
    });

    test('tagsFor returns empty list for unknown server', () {
      final FleetStorage storage = InMemoryFleetStorage();
      final ServerTagsStore store = ServerTagsStore(storage);

      expect(store.tagsFor('unknown'), isEmpty);
    });

    test('tags typed with commas lose spaces, blanks and repeats', () {
      expect(parseTags(' eu, survival ,,eu,'), <String>['eu', 'survival']);
      expect(parseTags('  '), isEmpty);
    });
  });
}
