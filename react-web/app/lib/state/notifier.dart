/// Listeners of plain Dart objects, so that state needs no interface library.
library;

/// Something that says when it changed.
abstract interface class Watchable {
  void addListener(void Function() listener);
  void removeListener(void Function() listener);
}

/// Tells its listeners in the order in which they were added. One that is
/// removed while they are told is not told any more, one that is added then
/// waits for the next change.
class Notifier implements Watchable {
  final List<void Function()?> _listeners = <void Function()?>[];
  int _telling = 0;
  bool _holes = false;
  bool _disposed = false;

  bool get disposed => _disposed;

  @override
  void addListener(void Function() listener) {
    assert(!_disposed, '$runtimeType is disposed');
    _listeners.add(listener);
  }

  @override
  void removeListener(void Function() listener) {
    final int index = _listeners.indexOf(listener);
    if (index < 0) return;
    if (_telling == 0) {
      _listeners.removeAt(index);
      return;
    }
    // The positions have to stay while they are told.
    _listeners[index] = null;
    _holes = true;
  }

  void notifyListeners() {
    assert(!_disposed, '$runtimeType is disposed');
    final int count = _listeners.length;
    _telling++;
    try {
      for (int index = 0; index < count; index++) {
        _listeners[index]?.call();
      }
    } finally {
      _telling--;
      if (_telling == 0 && _holes) {
        _holes = false;
        _listeners.removeWhere((void Function()? listener) => listener == null);
      }
    }
  }

  void dispose() {
    assert(!_disposed, '$runtimeType is disposed');
    _disposed = true;
    if (_telling == 0) {
      _listeners.clear();
    } else {
      _listeners.fillRange(0, _listeners.length);
      _holes = true;
    }
  }
}

/// One value that tells when it changes.
final class Flag extends Notifier {
  bool _value = false;

  bool get value => _value;

  set value(bool next) {
    if (next == _value || disposed) return;
    _value = next;
    notifyListeners();
  }
}
