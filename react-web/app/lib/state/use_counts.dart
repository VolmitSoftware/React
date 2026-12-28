import 'dart:convert';

import '../model/action_descriptor.dart';
import 'fleet_storage.dart';

/// How often this browser has run each action on any server, so that a list
/// leads with the ones in use, and what the search has opened in this visit.
class UseCounts {
  UseCounts(this._storage);

  static const String storageKey = 'reactor.actions.used';

  static const int _keptAddresses = 5;

  final FleetStorage _storage;
  final List<String> _opened = <String>[];

  /// The addresses that the search opened last, the latest first.
  List<String> get opened => List<String>.unmodifiable(_opened);

  void open(String address) {
    _opened
      ..remove(address)
      ..insert(0, address);
    if (_opened.length > _keptAddresses) _opened.removeLast();
  }

  Map<String, int> read() {
    try {
      final Object? decoded = jsonDecode(_storage.read(storageKey) ?? '{}');
      if (decoded is! Map<String, Object?>) return <String, int>{};
      return <String, int>{
        for (final MapEntry<String, Object?> entry in decoded.entries)
          if (entry.value case final int count) entry.key: count,
      };
    } on Object {
      return <String, int>{};
    }
  }

  void count(String actionId) {
    final Map<String, int> counts = read();
    counts[actionId] = (counts[actionId] ?? 0) + 1;
    try {
      _storage.write(storageKey, jsonEncode(counts));
    } on Object {
      // Storage is switched off: the order stays the server's.
    }
  }

  /// [actions] with the most used first; ties keep the server's order.
  List<ActionDescriptor> order(List<ActionDescriptor> actions) {
    final Map<String, int> counts = read();
    final List<(int, ActionDescriptor)> indexed = actions.indexed.toList()
      ..sort(((int, ActionDescriptor) a, (int, ActionDescriptor) b) {
        final int used = (counts[b.$2.id] ?? 0).compareTo(counts[a.$2.id] ?? 0);
        return used != 0 ? used : a.$1.compareTo(b.$1);
      });
    return <ActionDescriptor>[
      for (final (int, ActionDescriptor) entry in indexed) entry.$2,
    ];
  }
}
