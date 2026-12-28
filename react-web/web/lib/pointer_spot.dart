import 'dart:js_interop';

/// Where an event is. `package:web` takes it for whole pixels, but a pointer
/// also stands between two of them.
extension type PointerSpot(JSObject _event) implements JSObject {
  external double get clientX;
  external double get clientY;
}
