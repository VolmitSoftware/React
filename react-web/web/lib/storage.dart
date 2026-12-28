import 'package:react_web/state/fleet_storage.dart';
import 'package:web/web.dart' as web;

/// `localStorage`, or `sessionStorage` which is gone with the tab. What the
/// browser refuses to store (a private window, a full quota) is kept for the
/// life of the page.
final class BrowserStorage implements FleetStorage {
  BrowserStorage.kept() : _area = _open(() => web.window.localStorage);

  BrowserStorage.tab() : _area = _open(() => web.window.sessionStorage);

  final web.Storage? _area;
  final Map<String, String> _refused = <String, String>{};

  static web.Storage? _open(web.Storage Function() area) {
    try {
      return area();
    } on Object {
      return null;
    }
  }

  /// False once the browser has refused to store something.
  bool get keeps => _area != null && _refused.isEmpty;

  /// Keys that another tab has written or removed.
  Stream<String> get changes =>
      const web.EventStreamProvider<web.StorageEvent>('storage')
          .forTarget(web.window)
          .where(
            (web.StorageEvent event) =>
                event.key != null && event.storageArea == _area,
          )
          .map((web.StorageEvent event) => event.key!);

  @override
  String? read(String key) {
    final String? refused = _refused[key];
    if (refused != null) return refused;
    try {
      return _area?.getItem(key);
    } on Object {
      return null;
    }
  }

  @override
  void write(String key, String value) {
    final web.Storage? area = _area;
    try {
      if (area == null) throw StateError('no storage');
      area.setItem(key, value);
      _refused.remove(key);
    } on Object {
      _refused[key] = value;
    }
  }

  @override
  void remove(String key) {
    _refused.remove(key);
    try {
      _area?.removeItem(key);
    } on Object {
      // Nothing is stored there.
    }
  }
}
