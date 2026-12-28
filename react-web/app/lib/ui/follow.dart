import 'package:arcane_ui/arcane_ui.dart';

import '../state/notifier.dart';

/// A part of the page that is built again only when what it shows changes.
///
/// It listens to [of] and asks [pick] after each news. Whatever [builder]
/// shows has to be in that value, as a record or text with an equality of its
/// own. A callback in there reads everything else when it runs.
class Follow<T> extends StatefulWidget {
  const Follow({
    required this.of,
    required this.pick,
    required this.builder,
    super.key,
  });

  final List<Watchable> of;
  final T Function() pick;
  final Widget Function(BuildContext context, T value) builder;

  @override
  State<Follow<T>> createState() => _FollowState<T>();
}

class _FollowState<T> extends State<Follow<T>> {
  List<Watchable> _heard = const <Watchable>[];
  late T _value;

  @override
  void initState() {
    _listen();
    _value = widget.pick();
  }

  @override
  void didUpdateWidget(Follow<T> oldWidget) {
    _listen();
    _value = widget.pick();
  }

  @override
  void dispose() {
    for (final Watchable each in _heard) {
      each.removeListener(_look);
    }
  }

  void _listen() {
    final List<Watchable> next = widget.of;
    if (next.length == _heard.length) {
      bool same = true;
      for (int index = 0; same && index < next.length; index++) {
        same = identical(next[index], _heard[index]);
      }
      if (same) return;
    }
    // First the new ones: a source that both have must not think that
    // nobody listens any more.
    for (final Watchable each in next) {
      each.addListener(_look);
    }
    for (final Watchable each in _heard) {
      each.removeListener(_look);
    }
    _heard = next;
  }

  void _look() {
    if (!mounted) return;
    final T next = widget.pick();
    if (next == _value) return;
    setState(() => _value = next);
  }

  @override
  Widget build(BuildContext context) => widget.builder(context, _value);
}
