import 'dart:io';
import 'dart:typed_data';

Stream<List<int>> inflateSnapshotGzip(Uint8List bytes) =>
    gzip.decoder.bind(_chunks(bytes));

Stream<Uint8List> _chunks(Uint8List bytes) async* {
  const int chunkSize = 16 * 1024;
  for (int offset = 0; offset < bytes.length; offset += chunkSize) {
    yield Uint8List.sublistView(
      bytes,
      offset,
      (offset + chunkSize).clamp(0, bytes.length),
    );
  }
}
