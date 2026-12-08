import 'dart:js_interop';
import 'dart:typed_data';

import 'package:web/web.dart' as web;

Stream<List<int>> inflateSnapshotGzip(Uint8List bytes) async* {
  final web.DecompressionStream gzip = web.DecompressionStream('gzip');
  final web.ReadableStream stream = web.Blob(<JSAny>[bytes.toJS].toJS)
      .stream()
      .pipeThrough(
        web.ReadableWritablePair(
          readable: gzip.readable,
          writable: gzip.writable,
        ),
      );
  final web.ReadableStreamDefaultReader reader =
      stream.getReader() as web.ReadableStreamDefaultReader;
  bool done = false;
  try {
    while (!done) {
      final web.ReadableStreamReadResult result = await reader.read().toDart;
      done = result.done;
      if (!done) yield (result.value as JSUint8Array).toDart;
    }
  } finally {
    try {
      if (!done) await reader.cancel().toDart.catchError((Object _) => null);
    } finally {
      reader.releaseLock();
    }
  }
}
