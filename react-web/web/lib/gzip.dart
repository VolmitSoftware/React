import 'dart:js_interop';
import 'dart:typed_data';

import 'package:web/web.dart' as web;

Stream<List<int>> inflate(Uint8List bytes) async* {
  final web.DecompressionStream gzip = web.DecompressionStream('gzip');
  final web.ReadableStreamDefaultReader reader =
      _through(bytes, gzip.readable, gzip.writable).getReader()
          as web.ReadableStreamDefaultReader;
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

Future<Uint8List> deflate(Uint8List bytes) async {
  final web.CompressionStream gzip = web.CompressionStream('gzip');
  final web.Response packed = web.Response(
    _through(bytes, gzip.readable, gzip.writable),
  );
  return (await packed.arrayBuffer().toDart).toDart.asUint8List();
}

web.ReadableStream _through(
  Uint8List bytes,
  web.ReadableStream readable,
  web.WritableStream writable,
) => web.Blob(<JSAny>[bytes.toJS].toJS).stream().pipeThrough(
  web.ReadableWritablePair(readable: readable, writable: writable),
);
