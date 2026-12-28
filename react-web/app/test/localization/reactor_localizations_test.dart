library;

import 'dart:convert';

import 'package:react_web/localization/reactor_locale.dart';
import 'package:react_web/localization/reactor_text.dart';
import 'package:react_web/localization/text/operate_text.dart';
import 'package:react_web/localization/text/shared_text.dart';
import 'package:test/test.dart';

const Map<String, Object?> _renamed = <String, Object?>{'app.title': 'Reaktor'};

/// The English catalog as JSON with [changes] over it.
String _catalog(Map<String, Object?> changes) => jsonEncode(<String, Object?>{
  for (final ReactorText key in reactorTexts) key.key: key.english,
  ...changes,
});

void main() {
  group('ReactorLocalizations', () {
    test('mirrors the exact shared non-English locale manifest', () {
      expect(reactorNonEnglishLocales, <String>[
        'de_DE',
        'es_ES',
        'fi_FI',
        'fr_FR',
        'he_IL',
        'it_IT',
        'ja-JP',
        'ko_KR',
        'lt_LT',
        'nl_NL',
        'pl_PL',
        'pt_PT',
        'ru_RU',
        'tr_TR',
        'vi_VI',
        'zh_CN',
        'zh_TW',
      ]);
      expect(canonicalReactorLocale('ja_JP'), equals('ja-JP'));
      expect(canonicalReactorLocale('ZH-tw'), equals('zh_TW'));
      expect(() => canonicalReactorLocale('en_GB'), throwsArgumentError);
    });

    test('code-first English definitions are valid', () {
      expect(ReactorLocalizations.validateDefinitions(), isNull);
    });

    test('shows the texts of a complete catalog', () {
      final ReactorLocalizations localizations = ReactorLocalizations();
      expect(localizations.installCatalog(_catalog(_renamed)), isNull);
      expect(localizations.text(SharedText.appTitle), 'Reaktor');
    });

    test('keeps values in order inside a text that reads from the right', () {
      final ReactorLocalizations localizations = ReactorLocalizations();
      final Map<String, Object?> from = <String, Object?>{'time': '14:05'};
      expect(localizations.text(SharedText.staleFrom, from), 'From 14:05');
      localizations.installCatalog(
        _catalog(<String, Object?>{SharedText.staleFrom.key: 'מ-{time}'}),
      );
      expect(
        localizations.text(SharedText.staleFrom, from),
        'מ-\u206614:05\u2069',
      );
    });

    test('refuses a catalog it cannot use and keeps the last good one', () {
      final Map<String, String> refused = <String, String>{
        '{"app.title":"React Web français"}': 'every localization key',
        '{broken': 'invalid JSON',
        '[]': 'must be a JSON object',
        _catalog(<String, Object?>{SharedText.appDescription.key: ' \n\t '}):
            'must not be empty',
        _catalog(<String, Object?>{SharedText.appDescription.key: 4}):
            'must be a string',
        _catalog(<String, Object?>{'unknown.key': 'value'}):
            'Unknown localization key',
        _catalog(<String, Object?>{'preset.apply': 'Run {name}?'}):
            'placeholders',
        _catalog(<String, Object?>{'preset.apply': 'Run {{preset}}?'}):
            'malformed placeholders',
      };
      final ReactorLocalizations localizations = ReactorLocalizations()
        ..installCatalog(_catalog(_renamed));
      for (final MapEntry<String, String> entry in refused.entries) {
        expect(
          localizations.installCatalog(entry.key),
          contains(entry.value),
          reason: entry.value,
        );
        expect(localizations.text(SharedText.appTitle), 'Reaktor');
      }
    });

    test('published snapshots remain immutable after a later install', () {
      final ReactorLocalizations localizations = ReactorLocalizations();
      final ReactorLocaleSnapshot english = localizations.snapshot;
      localizations.installCatalog(_catalog(_renamed));
      expect(english.template(SharedText.appTitle), 'React Web');
      expect(localizations.snapshot.template(SharedText.appTitle), 'Reaktor');
    });

    test('substitutes untrusted values exactly once', () {
      final ReactorLocalizations localizations = ReactorLocalizations()
        ..installCatalog(
          _catalog(<String, Object?>{'preset.apply': 'Ausführen: {preset}'}),
        );
      expect(
        localizations.text(OperateText.presetApply, <String, Object?>{
          'preset': '{preset}<script>',
        }),
        'Ausführen: {preset}<script>',
      );
    });

    test('requires the exact named arguments at lookup time', () {
      final ReactorLocalizations localizations = ReactorLocalizations();

      expect(
        () => localizations.text(OperateText.presetApply),
        throwsArgumentError,
      );
      expect(
        () => localizations.text(OperateText.presetApply, <String, Object?>{
          'preset': 'GC',
          'extra': 'ignored',
        }),
        throwsArgumentError,
      );
    });
  });
}
