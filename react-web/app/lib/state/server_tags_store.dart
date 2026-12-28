import 'dart:convert';

import 'fleet_storage.dart';
import 'notifier.dart';

/// The tags in a comma separated text.
List<String> parseTags(String text) => <String>{
  for (final String tag in text.split(','))
    if (tag.trim().isNotEmpty) tag.trim(),
}.toList();

/// The tags of each saved server. Another tab may have written since, so the
/// stored text is read again before each change.
class ServerTagsStore extends Notifier {
  ServerTagsStore(this.storage) : _tags = _load(storage);

  static const String storageKey = 'reactor.fleet.tags';

  final FleetStorage storage;
  Map<String, List<String>> _tags;

  static Map<String, List<String>> _load(FleetStorage storage) {
    final String? raw = storage.read(storageKey);
    if (raw == null) return <String, List<String>>{};
    try {
      return (jsonDecode(raw) as Map<String, Object?>).map(
        (String id, Object? tags) => MapEntry<String, List<String>>(
          id,
          List<String>.unmodifiable((tags as List<Object?>).cast<String>()),
        ),
      );
    } on Object {
      return <String, List<String>>{};
    }
  }

  /// Takes over what another tab has written.
  void reload() {
    _tags = _load(storage);
    notifyListeners();
  }

  List<String> tagsFor(String id) => _tags[id] ?? const <String>[];

  void setTags(String id, List<String> tags) {
    final List<String> cleaned =
        tags.where((String tag) => tag.isNotEmpty).toSet().toList()..sort();
    _tags = _load(storage);
    if (cleaned.isEmpty) {
      if (_tags.remove(id) == null) return;
    } else {
      _tags[id] = List<String>.unmodifiable(cleaned);
    }
    storage.write(storageKey, jsonEncode(_tags));
    notifyListeners();
  }
}
