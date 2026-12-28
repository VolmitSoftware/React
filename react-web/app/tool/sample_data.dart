import 'dart:convert';
import 'dart:io';

import 'package:react_web/sample/sample_metrics.dart' show SampleJson;

import 'sample/fleet.dart';

/// Writes the servers that a page opened from disk shows:
/// `dart run tool/sample_data.dart <folder>`.
void main(List<String> arguments) {
  final String? target = arguments.firstOrNull;
  if (target == null) {
    stderr.writeln('Usage: dart run tool/sample_data.dart <folder>');
    exitCode = 64;
    return;
  }
  final Directory folder = Directory(target)..createSync(recursive: true);
  final DateTime now = DateTime.now();
  final Map<String, SampleJson> fleet = sampleFleet(
    DateTime.fromMillisecondsSinceEpoch(now.millisecondsSinceEpoch),
  );
  for (final MapEntry<String, SampleJson> file in fleet.entries) {
    final String text = jsonEncode(file.value);
    File('${folder.path}/${file.key}.json').writeAsStringSync(text);
    stdout.writeln('sample/${file.key}.json ${text.length ~/ 1024} KB');
  }
}
