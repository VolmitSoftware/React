/// How a person wants the page to look and how much it shows, kept per
/// browser.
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

/// Simple shows what an admin checks every day, Advanced also the views for
/// experts. It only hides: rights and data stay the same.
enum ReactorMode {
  simple,
  advanced;

  static ReactorMode parse(String? stored) =>
      stored == advanced.name ? advanced : simple;
}

class Preferences extends Notifier {
  Preferences(this._storage)
    : _theme = ThemeChoice.parse(_read(_storage, themeKey)),
      _mode = ReactorMode.parse(_read(_storage, modeKey));

  static const String themeKey = 'reactor.theme';
  static const String modeKey = 'reactor.mode';

  final FleetStorage _storage;
  ThemeChoice _theme;
  ReactorMode _mode;

  ThemeChoice get theme => _theme;

  set theme(ThemeChoice next) {
    if (next == _theme) return;
    _theme = next;
    _write(themeKey, next.name);
    notifyListeners();
  }

  ReactorMode get mode => _mode;

  bool get advanced => _mode == ReactorMode.advanced;

  set mode(ReactorMode next) {
    if (next == _mode) return;
    _mode = next;
    _write(modeKey, next.name);
    notifyListeners();
  }

  /// Takes over what another tab has written.
  void reload() {
    final ThemeChoice theme = ThemeChoice.parse(_read(_storage, themeKey));
    final ReactorMode mode = ReactorMode.parse(_read(_storage, modeKey));
    if (theme == _theme && mode == _mode) return;
    _theme = theme;
    _mode = mode;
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
