import 'dart:async';

import '../host/react_host.dart';
import 'notifier.dart';
import 'preferences.dart';

/// Whether the page is dark: what the person has chosen, else what the
/// computer uses.
final class Look extends Notifier {
  Look(this._host, this._preferences) : _dark = _host.prefersDark {
    _system = _host.prefersDarkChanges.listen((bool _) => _follow());
    _preferences.addListener(_follow);
    _follow();
  }

  final ReactHost _host;
  final Preferences _preferences;
  late final StreamSubscription<bool> _system;
  bool _dark;

  bool get dark => _dark;

  void _follow() {
    final bool dark = switch (_preferences.theme) {
      ThemeChoice.system => _host.prefersDark,
      ThemeChoice.light => false,
      ThemeChoice.dark => true,
    };
    if (dark == _dark) return;
    _dark = dark;
    notifyListeners();
  }

  @override
  void dispose() {
    if (disposed) return;
    _preferences.removeListener(_follow);
    unawaited(_system.cancel());
    super.dispose();
  }
}
