/// How a person wants the page to look, kept per browser.
library;

import 'fleet_storage.dart';
import 'notifier.dart';

/// Light, dark, or whatever the computer uses.
enum ThemeChoice {
  system,
  light,
  dark;

  static ThemeChoice parse(String? stored) => switch (stored) {
    'light' => light,
    'dark' => dark,
    _ => system,
  };
}

class Preferences extends Notifier {
  Preferences(this._storage)
    : _theme = ThemeChoice.parse(_read(_storage, themeKey));

  static const String themeKey = 'reactor.theme';

  final FleetStorage _storage;
  ThemeChoice _theme;

  ThemeChoice get theme => _theme;

  set theme(ThemeChoice next) {
    if (next == _theme) return;
    _theme = next;
    _write(themeKey, next.name);
    notifyListeners();
  }

  /// Takes over what another tab has written.
  void reload() {
    final ThemeChoice theme = ThemeChoice.parse(_read(_storage, themeKey));
    if (theme == _theme) return;
    _theme = theme;
    notifyListeners();
  }

  static String? _read(FleetStorage storage, String key) {
    try {
      return storage.read(key);
    } on Object {
      return null;
    }
  }

  void _write(String key, String value) {
    try {
      _storage.write(key, value);
    } on Object {
      // Storage is switched off: the choice lasts as long as the page.
    }
  }
}
