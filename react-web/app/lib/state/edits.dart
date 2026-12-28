/// Values that a person has typed and not sent yet.
library;

final class StagedEdit {
  const StagedEdit(this.value, this.base, {this.moved = false, this.error});

  final Object? value;

  /// What the server had when the edit began.
  final Object? base;

  /// The server has another value than [base] by now.
  final bool moved;

  /// Why the last try to save it failed.
  final Object? error;
}

/// What came of saving several edits.
final class SaveResult {
  const SaveResult({required this.saved, required this.failed, this.error});

  static const SaveResult nothing = SaveResult(saved: 0, failed: 0);

  final int saved;
  final int failed;

  /// The first thing that went wrong.
  final Object? error;

  SaveResult operator +(SaveResult other) => SaveResult(
    saved: saved + other.saved,
    failed: failed + other.failed,
    error: error ?? other.error,
  );
}

/// Edits by the id of their thing and their own key.
typedef StagedEdits = Map<String, Map<String, StagedEdit>>;

/// Something whose edits wait to be saved.
abstract interface class EditSource {
  int get editCount;

  /// Sends what is staged. What fails stays staged with its reason.
  Future<SaveResult> saveEdits();

  /// Empties the list and gives what was in it, for [putEdits].
  StagedEdits takeEdits();

  /// Adds what [takeEdits] gave, but nothing that was edited again since.
  void putEdits(StagedEdits taken);
}

/// The staged values of a list of things, each value under the id of its
/// thing and its own key.
final class StagedValues {
  final StagedEdits _all = <String, Map<String, StagedEdit>>{};

  bool get isEmpty => _all.isEmpty;

  int get count => _all.values.fold(
    0,
    (int sum, Map<String, StagedEdit> edits) => sum + edits.length,
  );

  /// The things with staged values, in the order in which they were edited.
  List<String> get ids => _all.keys.toList();

  Map<String, StagedEdit> of(String id) =>
      _all[id] ?? const <String, StagedEdit>{};

  StagedEdit? edit(String id, String key) => _all[id]?[key];

  /// Keeps [value] while it differs from [now], the server's value.
  void stage(String id, String key, Object? value, Object? now) {
    if (value == now) {
      unstage(id, key);
      return;
    }
    final Map<String, StagedEdit> edits = _all.putIfAbsent(
      id,
      () => <String, StagedEdit>{},
    );
    final StagedEdit? before = edits[key];
    final Object? base = before == null ? now : before.base;
    edits[key] = StagedEdit(value, base, moved: base != now);
  }

  void unstage(String id, String key) {
    final Map<String, StagedEdit>? edits = _all[id];
    edits?.remove(key);
    if (edits?.isEmpty ?? false) _all.remove(id);
  }

  /// Compares every edit with what the server has [now].
  void compare(Object? Function(String id, String key) now) {
    for (final String id in ids) {
      final Map<String, StagedEdit> edits = _all[id]!;
      for (final String key in edits.keys.toList()) {
        final StagedEdit edit = edits[key]!;
        final Object? value = now(id, key);
        if (value == edit.value) {
          unstage(id, key);
        } else if (edit.moved != (value != edit.base)) {
          edits[key] = StagedEdit(
            edit.value,
            edit.base,
            moved: value != edit.base,
            error: edit.error,
          );
        }
      }
    }
  }

  Map<String, Object?> valuesOf(String id) => <String, Object?>{
    for (final MapEntry<String, StagedEdit> edit in of(id).entries)
      edit.key: edit.value.value,
  };

  /// The server took [sent]. What was typed since stays.
  void saved(String id, Map<String, Object?> sent) {
    for (final MapEntry<String, Object?> value in sent.entries) {
      final StagedEdit? edit = _all[id]?[value.key];
      if (edit == null) continue;
      if (edit.value == value.value) {
        unstage(id, value.key);
      } else {
        _all[id]![value.key] = StagedEdit(edit.value, value.value);
      }
    }
  }

  void failed(String id, Iterable<String> keys, Object error) {
    for (final String key in keys) {
      final StagedEdit? edit = _all[id]?[key];
      if (edit == null) continue;
      _all[id]![key] = StagedEdit(
        edit.value,
        edit.base,
        moved: edit.moved,
        error: error,
      );
    }
  }

  /// Empties the list and gives what was in it, for [putBack].
  StagedEdits take() {
    final StagedEdits taken = <String, Map<String, StagedEdit>>{..._all};
    _all.clear();
    return taken;
  }

  /// Returns what [take] gave, but nothing that was edited again since.
  void putBack(StagedEdits taken) {
    for (final MapEntry<String, Map<String, StagedEdit>> entry
        in taken.entries) {
      final Map<String, StagedEdit> edits = _all.putIfAbsent(
        entry.key,
        () => <String, StagedEdit>{},
      );
      for (final MapEntry<String, StagedEdit> edit in entry.value.entries) {
        edits.putIfAbsent(edit.key, () => edit.value);
      }
    }
  }
}
