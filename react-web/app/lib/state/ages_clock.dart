import 'dart:async';

import 'notifier.dart';
import 'polled.dart' show PageSight;

/// Tells every 10 s that ages may read differently. One timer for all of
/// them, and none while nobody listens or the page is hidden.
class AgesClock extends Notifier {
  AgesClock(this._sight) {
    _sub = _sight.visibleChanges.listen((bool visible) {
      if (visible && _count > 0) notifyListeners();
      _run();
    });
  }

  static const Duration every = Duration(seconds: 10);

  final PageSight _sight;
  late final StreamSubscription<bool> _sub;
  Timer? _timer;
  int _count = 0;

  @override
  void addListener(void Function() listener) {
    super.addListener(listener);
    _count++;
    _run();
  }

  @override
  void removeListener(void Function() listener) {
    super.removeListener(listener);
    _count--;
    _run();
  }

  void _run() {
    final bool wanted = _count > 0 && _sight.visible && !disposed;
    if (wanted == (_timer != null)) return;
    _timer?.cancel();
    _timer = wanted
        ? Timer.periodic(every, (Timer _) => notifyListeners())
        : null;
  }

  @override
  void dispose() {
    _timer?.cancel();
    _timer = null;
    unawaited(_sub.cancel());
    super.dispose();
  }
}
