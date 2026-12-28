import 'dart:convert';
import 'dart:typed_data';

/// The files that ship with the app, by their path below the page.
abstract class AppFiles {
  const AppFiles();

  /// Throws [MissingFile] where there is no such file. Any other error says
  /// that it could not be read this time.
  Future<Uint8List> read(String path);

  Future<String> text(String path) async => utf8.decode(await read(path));

  Future<Object?> json(String path) async => jsonDecode(await text(path));
}

final class MissingFile implements Exception {
  const MissingFile(this.path);

  final String path;

  @override
  String toString() => 'Missing file: $path';
}
