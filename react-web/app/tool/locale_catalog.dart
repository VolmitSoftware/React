/// Checks and sorts the texts of the 18 languages.
///
///     dart run tool/locale_catalog.dart --check [area ...]
///     dart run tool/locale_catalog.dart --sort <area>
///     dart run tool/locale_catalog.dart --write-manifests
library;

import 'dart:io';

import 'package:react_web/localization/reactor_locale.dart';
import 'package:react_web/localization/reactor_text.dart';

import 'catalog_checks.dart';

const CatalogFolders _folders = CatalogFolders();

void main(List<String> arguments) {
  final List<String> areas = arguments.skip(1).toList();
  final bool known = areas.every(reactorTextAreas.containsKey);
  switch (arguments.firstOrNull) {
    case '--check' when known:
      _check(areas);
    case '--sort' when known && areas.length == 1:
      for (final String locale in reactorSupportedLocales) {
        _folders
            .catalog(locale, areas.single)
            .writeAsStringSync(sortedCatalog(_folders, areas.single, locale));
      }
    case '--write-manifests' when areas.isEmpty:
      for (final String locale in reactorSupportedLocales) {
        _folders
            .manifest(locale)
            .writeAsStringSync(installManifest(_folders, locale));
      }
    default:
      stderr.writeln(
        'Usage: dart run tool/locale_catalog.dart '
        '--check [area ...] | --sort <area> | --write-manifests\n'
        'Areas: ${reactorTextAreas.keys.join(', ')}',
      );
      exitCode = 64;
  }
}

void _check(List<String> areas) {
  final List<String> problems = <String>[
    ?ReactorLocalizations.validateDefinitions(),
    for (final String area in areas.isEmpty ? reactorTextAreas.keys : areas)
      ...catalogProblems(_folders, area),
    if (areas.isEmpty) ...manifestProblems(_folders),
  ];
  if (problems.isEmpty) {
    stdout.writeln('${reactorSupportedLocales.length} languages are complete.');
    return;
  }
  problems.forEach(stderr.writeln);
  exitCode = 1;
}
