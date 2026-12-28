import 'dart:js_interop';
import 'dart:typed_data';

import 'package:react_web/host/app_files.dart';
import 'package:web/web.dart' as web;

@JS('appFile')
external JSPromise<JSUint8Array> _file(JSString path);

extension type _Failure(JSObject _) implements JSObject {
  external JSString? get name;
}

/// Files next to the page. They come over the network, or through script tags
/// when the page was opened from disk (`web/app_files.js`).
class BrowserFiles extends AppFiles {
  const BrowserFiles();

  static bool get fromDisk => web.window.location.protocol == 'file:';

  @override
  Future<Uint8List> read(String path) async {
    try {
      return (await _file(path.toJS).toDart).toDart;
    } catch (error) {
      if (_isMissing(error)) throw MissingFile(path);
      rethrow;
    }
  }

  static bool _isMissing(Object error) {
    final JSAny? failure = error.jsify();
    return failure.isA<JSObject>() &&
        _Failure(failure! as JSObject).name?.toDart == 'MissingFile';
  }
}
