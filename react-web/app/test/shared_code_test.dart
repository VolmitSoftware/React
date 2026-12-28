import 'dart:io';

import 'package:test/test.dart';

final RegExp _browser = RegExp(
  r'''^\s*(?:import|export)\s+['"](?:package:(?:jaspr|web|arcane_ui_jaspr|universal_web)[/_]|dart:(?:html|js|js_interop|js_interop_unsafe|ui_web)['"])''',
  multiLine: true,
);

void main() {
  test('the shared code never asks for a browser', () {
    final List<String> found = <String>[
      for (final FileSystemEntity file in Directory(
        'lib',
      ).listSync(recursive: true))
        if (file is File && file.path.endsWith('.dart'))
          if (_browser.hasMatch(file.readAsStringSync())) file.path,
    ];
    expect(found, isEmpty);
  });
}
