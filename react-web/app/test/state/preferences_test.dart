library;

import 'package:react_web/state/fleet_storage.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/preferences.dart';
import 'package:test/test.dart';

import 'support/broken_storage.dart';

void main() {
  test('starts with the theme of the system', () {
    final Preferences preferences = Preferences(InMemoryFleetStorage());
    expect(preferences.theme, ThemeChoice.system);
  });

  test('keeps the theme under its key', () {
    final FleetStorage storage = InMemoryFleetStorage();
    Preferences(storage).theme = ThemeChoice.dark;
    expect(storage.read('reactor.theme'), 'dark');
    expect(Preferences(storage).theme, ThemeChoice.dark);
  });

  test('an unknown stored value falls back to the first choice', () {
    final Preferences preferences = Preferences(
      InMemoryFleetStorage()..write('reactor.theme', 'sepia'),
    );
    expect(preferences.theme, ThemeChoice.system);
  });

  test('tells its listeners once per change', () {
    final Preferences preferences = Preferences(InMemoryFleetStorage());
    int told = 0;
    preferences.addListener(() => told++);
    preferences.theme = ThemeChoice.light;
    preferences.theme = ThemeChoice.light;
    expect(told, 1);
  });

  test('works without storage', () {
    final Preferences preferences = Preferences(const BrokenStorage())
      ..theme = ThemeChoice.dark;
    expect(preferences.theme, ThemeChoice.dark);
  });
}
