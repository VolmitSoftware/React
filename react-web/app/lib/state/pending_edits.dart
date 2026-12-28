import '../model/server_revisions.dart';
import '../routes/place.dart';
import 'edits.dart';
import 'notifier.dart';
import 'undo.dart';

/// The edits of the features, tweaks, worlds and the configuration of one
/// server. A controller reports here when its edits change, so nobody has to
/// load one to count them.
final class TuningEdits extends Notifier {
  TuningEdits(this._serverId);

  final String _serverId;
  final Map<RevisionKind, EditSource> _sources = <RevisionKind, EditSource>{};
  Future<SaveResult>? _running;

  static const List<RevisionKind> _order = <RevisionKind>[
    RevisionKind.features,
    RevisionKind.tweaks,
    RevisionKind.worlds,
    RevisionKind.config,
  ];

  void changed(RevisionKind kind, EditSource source) {
    if (disposed) return;
    _sources[kind] = source;
    notifyListeners();
  }

  int countOf(RevisionKind kind) => _sources[kind]?.editCount ?? 0;

  int get count =>
      _order.fold(0, (int sum, RevisionKind kind) => sum + countOf(kind));

  bool get saving => _running != null;

  /// Sends them all. Whoever asks while that runs gets the same answer.
  Future<SaveResult> save() {
    final Future<SaveResult>? running = _running;
    if (running != null) return running;
    final Future<SaveResult> started = _send().whenComplete(() {
      _running = null;
      if (!disposed) notifyListeners();
    });
    _running = started;
    notifyListeners();
    return started;
  }

  Future<SaveResult> _send() async {
    SaveResult result = SaveResult.nothing;
    for (final RevisionKind kind in _order) {
      if (countOf(kind) == 0) continue;
      result += await _sources[kind]!.saveEdits();
    }
    return result;
  }

  Undo discard() {
    final Map<RevisionKind, StagedEdits> taken = take();
    return Undo(() {
      for (final MapEntry<RevisionKind, StagedEdits> each in taken.entries) {
        _sources[each.key]!.putEdits(each.value);
      }
    });
  }

  /// Empties the lists and gives what was in each.
  Map<RevisionKind, StagedEdits> take() => <RevisionKind, StagedEdits>{
    for (final RevisionKind kind in _order)
      if (countOf(kind) > 0) kind: _sources[kind]!.takeEdits(),
  };

  /// Where a person finds the first of them.
  Place get place => TuningPlace(
    _serverId,
    tab: switch (_order.where((RevisionKind kind) => countOf(kind) > 0)) {
      Iterable<RevisionKind>(first: RevisionKind.worlds, isEmpty: false) =>
        TuningTab.worlds,
      Iterable<RevisionKind>(first: RevisionKind.config, isEmpty: false) =>
        TuningTab.config,
      _ => TuningTab.features,
    },
  );
}
