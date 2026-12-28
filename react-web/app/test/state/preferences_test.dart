library;

import 'package:react_web/state/fleet_storage.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import 'support/broken_storage.dart';

void main() {
  test('starts with the theme of the system and the simple mode', () {
    final Preferences preferences = Preferences(InMemoryFleetStorage());
    expect(preferences.theme, ThemeChoice.system);
    expect(preferences.mode, ReactorMode.simple);
    expect(preferences.advanced, isFalse);
  });

  test('keeps both choices under their keys', () {
    final FleetStorage storage = InMemoryFleetStorage();
    Preferences(storage)
      ..theme = ThemeChoice.dark
      ..mode = ReactorMode.advanced;
    expect(storage.read('reactor.theme'), 'dark');
    expect(storage.read('reactor.mode'), 'advanced');

    final Preferences next = Preferences(storage);
    expect(next.theme, ThemeChoice.dark);
    expect(next.advanced, isTrue);
  });

  test('unknown stored values fall back to the first choice', () {
    final Preferences preferences = Preferences(
      InMemoryFleetStorage()
        ..write('reactor.theme', 'sepia')
        ..write('reactor.mode', 'expert'),
    );
    expect(preferences.theme, ThemeChoice.system);
    expect(preferences.mode, ReactorMode.simple);
  });

  test('tells its listeners once per change', () {
    final Preferences preferences = Preferences(InMemoryFleetStorage());
    int told = 0;
    preferences.addListener(() => told++);
    preferences.theme = ThemeChoice.light;
    preferences.theme = ThemeChoice.light;
    preferences.mode = ReactorMode.advanced;
    expect(told, 2);
  });

  test('works without storage', () {
    final Preferences preferences = Preferences(const BrokenStorage())
      ..theme = ThemeChoice.dark;
    expect(preferences.theme, ThemeChoice.dark);
  });
}
