import 'dart:convert';

import 'fleet_storage.dart';
import 'notifier.dart';

/// Sizes and open panes of the frame and the notices that a person has
/// closed, kept per browser. Another tab may have written since, so the
/// stored text is read again before each change.
final class LayoutStore extends Notifier {
  LayoutStore(this._storage) : _all = _load(_storage);

  static const String storageKey = 'reactor.layout';
  static const double defaultSideWidth = 280;
  static const double defaultDockWidth = 340;

  final FleetStorage _storage;
  Map<String, Object?> _all;

  static Map<String, Object?> _load(FleetStorage storage) {
    try {
      final Object? stored = jsonDecode(storage.read(storageKey) ?? '{}');
      return stored is Map<String, Object?> ? stored : <String, Object?>{};
    } on Object {
      return <String, Object?>{};
    }
  }

  /// Takes over what another tab has written.
  void reload() {
    _all = _load(_storage);
    notifyListeners();
  }

  static Map<String, Object?> _map(Object? value) =>
      value is Map<String, Object?> ? value : const <String, Object?>{};

  static double? _number(Object? value) =>
      value is num && value.isFinite ? value.toDouble() : null;

  Map<String, Object?> get _side => _map(_all['side']);

  bool get sideOpen => _side['open'] != false;

  double get sideWidth => _number(_side['width']) ?? defaultSideWidth;

  set sideOpen(bool open) =>
      _change('side', (Map<String, Object?> side) => side['open'] = open);

  set sideWidth(double width) =>
      _change('side', (Map<String, Object?> side) => side['width'] = width);

  Map<String, Object?> _dock(String id) => _map(_map(_all['dock'])[id]);

  /// [otherwise] is what the place wants until a person has decided.
  bool dockOpen(String id, {required bool otherwise}) =>
      switch (_dock(id)['open']) {
        final bool open => open,
        _ => otherwise,
      };

  double dockWidth(String id) =>
      _number(_dock(id)['width']) ?? defaultDockWidth;

  void setDockOpen(String id, bool open) => _changeDock(id, 'open', open);

  void setDockWidth(String id, double width) => _changeDock(id, 'width', width);

  void _changeDock(String id, String key, Object value) =>
      _change('dock', (Map<String, Object?> docks) {
        docks[id] = <String, Object?>{..._map(docks[id]), key: value};
      });

  /// The height or width of the first half of a split, null for its own.
  double? split(String id) => _number(_map(_all['splits'])[id]);

  void setSplit(String id, double size) =>
      _change('splits', (Map<String, Object?> splits) => splits[id] = size);

  List<String> get _closed => switch (_all['closed']) {
    final List<Object?> ids => ids.whereType<String>().toList(),
    _ => const <String>[],
  };

  /// Whether a person has closed the notice [id].
  bool closed(String id) => _closed.contains(id);

  void close(String id) {
    _all = _load(_storage);
    if (closed(id)) return;
    _write('closed', <String>[..._closed, id]);
  }

  /// Forgets closed notices whose cause is gone, so that the list stays short.
  void keepClosed(bool Function(String id) still) {
    final List<String> kept = _closed.where(still).toList();
    if (kept.length == _closed.length) return;
    _all = _load(_storage);
    _write('closed', _closed.where(still).toList());
  }

  void _change(String key, void Function(Map<String, Object?> part) change) {
    _all = _load(_storage);
    final Map<String, Object?> part = <String, Object?>{..._map(_all[key])};
    change(part);
    _write(key, part);
  }

  void _write(String key, Object? value) {
    _all = <String, Object?>{..._all, key: value};
    _storage.write(storageKey, jsonEncode(_all));
    notifyListeners();
  }
}
