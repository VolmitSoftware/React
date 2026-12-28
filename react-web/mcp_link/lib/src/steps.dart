import 'dart:math';

import 'access.dart';
import 'arguments.dart';

/// The edits that programs made, each with the states and revisions before and after it. A step
/// can be taken back only while the revision after it is still the current one.
final class EditSteps<State extends Object> {
  EditSteps({this.most = 50});

  final int most;
  final List<_Step<State>> _done = <_Step<State>>[];
  final List<_Step<State>> _undone = <_Step<State>>[];

  void add(
    State before,
    State after, {
    required String from,
    required String to,
  }) {
    _undone.clear();
    _done.add(_Step<State>(before, after, from, to));
    if (_done.length > most) _done.removeAt(0);
  }

  /// The state before the last step, or null when [revision] is not the one it led to.
  State? back(String revision) {
    if (_done.isEmpty || _done.last.to != revision) return null;
    final _Step<State> step = _done.removeLast();
    _undone.add(step);
    return step.before;
  }

  State? forth(String revision) {
    if (_undone.isEmpty || _undone.last.from != revision) return null;
    final _Step<State> step = _undone.removeLast();
    _done.add(step);
    return step.after;
  }

  void clear() {
    _done.clear();
    _undone.clear();
  }
}

final class _Step<State> {
  const _Step(this.before, this.after, this.from, this.to);

  final State before;
  final State after;
  final String from;
  final String to;
}

const Map<String, Arg> pageArguments = <String, Arg>{
  'offset': WholeArg(about: 'First entry, from 0.', least: 0),
  'limit': WholeArg(
    about: 'Entries in one answer. 100 when left out.',
    least: 1,
    most: 500,
  ),
};

/// One page of [all], with `next` as the offset of the page after it.
Json paged(List<Object?> all, Json given) {
  final int offset = min((given['offset'] as num?)?.toInt() ?? 0, all.length);
  final int end = min(
    offset + ((given['limit'] as num?)?.toInt() ?? 100),
    all.length,
  );
  return <String, Object?>{
    'items': all.sublist(offset, end),
    'total': all.length,
    if (end < all.length) 'next': end,
  };
}
