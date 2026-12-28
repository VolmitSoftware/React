import 'dart:async';
import 'dart:js_interop';

import 'package:react_web/host/react_host.dart' show FrameBeat;
import 'package:web/web.dart' as web;

final class BrowserBeat implements FrameBeat {
  BrowserBeat(this.paint, Stream<bool> visibleChanges) {
    _visible = visibleChanges.listen((bool visible) {
      if (visible && _due) schedule();
    });
  }

  final void Function() paint;
  late final StreamSubscription<bool> _visible;
  int? _frame;
  bool _due = false;
  bool _disposed = false;

  @override
  void schedule() {
    if (_disposed) return;
    _due = true;
    if (web.document.hidden || _frame != null) return;
    _frame = web.window.requestAnimationFrame(
      ((double _) {
        _frame = null;
        if (_disposed || web.document.hidden) return;
        _due = false;
        paint();
      }).toJS,
    );
  }

  @override
  void dispose() {
    _disposed = true;
    if (_frame case final int frame) web.window.cancelAnimationFrame(frame);
    _frame = null;
    unawaited(_visible.cancel());
  }
}
