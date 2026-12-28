library;

import 'dart:io';

import 'package:react_web/localization/reactor_locale.dart';
import 'package:test/test.dart';

/// The names that `boot.js` knows a language by, with its tag, direction and
/// code. It runs before the program and cannot ask it.
Map<String, (String, bool, String)> _table() {
  final String source = File('../web/web/boot.js').readAsStringSync();
  return <String, (String, bool, String)>{
    for (final RegExpMatch row in RegExp(
      r"'?([\w-]+)'?: \['([\w-]+)', (true|false), '([\w-]+)'\]",
    ).allMatches(source))
      row[1]!: (row[2]!, row[3] == 'true', row[4]!),
  };
}

void main() {
  final Map<String, (String, bool, String)> table = _table();

  test('boot.js knows every language as the program does', () {
    expect(table, hasLength(24));
    for (final MapEntry<String, (String, bool, String)> row in table.entries) {
      final ReactorLocaleDefinition language = reactorLocaleDefinition(
        matchReactorLocale(row.key)!,
      );
      expect(row.value, (
        language.languageTag,
        language.rtl,
        language.code,
      ), reason: row.key);
    }
    expect(
      <String>{for (final (_, _, String code) in table.values) code},
      <String>{
        for (final ReactorLocaleDefinition language in reactorLocales)
          language.code,
      },
    );
  });
}
