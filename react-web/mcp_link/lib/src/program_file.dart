import 'dart:convert';

const String emptyKey = "const KEY = '';\n";
const String emptyOrigin = "const ORIGIN = '';\n";

/// The program as this browser downloads it: with its key and the address of this page.
String fillProgram(
  String template, {
  required String key,
  required String origin,
}) {
  if (!template.contains(emptyKey) || !template.contains(emptyOrigin)) {
    throw StateError('The program is not beside the page.');
  }
  return template
      .replaceFirst(emptyKey, 'const KEY = ${jsonEncode(key)};\n')
      .replaceFirst(emptyOrigin, 'const ORIGIN = ${jsonEncode(origin)};\n');
}
