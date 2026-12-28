library;

import 'dart:async';
import 'dart:convert';

import 'package:react_web/localization/reactor_locale.dart';
import 'package:react_web/localization/reactor_text.dart';
import 'package:react_web/localization/text/shared_text.dart';
import 'package:react_web/state/fleet_storage.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:test/test.dart';

class _UnavailableStorage implements FleetStorage {
  @override
  String? read(String key) => throw StateError('Storage unavailable');

  @override
  void remove(String key) => throw StateError('Storage unavailable');

  @override
  void write(String key, String value) =>
      throw StateError('Storage unavailable');
}

String _completeCatalog({required String appTitle}) =>
    jsonEncode(<String, String>{
      for (final ReactorText key in reactorTexts)
        key.key: key == SharedText.appTitle ? appTitle : key.english,
    });

void main() {
  group('React Web locale selection', () {
    test(
      'matches exact, browser-style, language-only, and Chinese locales',
      () {
        expect(matchReactorLocale('ja_JP'), 'ja-JP');
        expect(matchReactorLocale('fr-CA'), 'fr_FR');
        expect(matchReactorLocale('zh-Hant-HK'), 'zh_TW');
        expect(matchReactorLocale('zh-SG'), 'zh_CN');
        expect(matchReactorLocale('en-GB'), 'en_US');
        expect(matchReactorLocale('xx-ZZ'), isNull);
      },
    );

    test('uses persisted, browser, configured, then English precedence', () {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      storage.write(reactorLocaleStorageKey, 'pl_PL');
      expect(
        resolveInitialReactorLocale(
          storage: storage,
          browserLocales: const <String>['fr-FR'],
          configuredLocale: 'de_DE',
        ),
        'pl_PL',
      );
      storage.write(reactorLocaleStorageKey, 'invalid');
      expect(
        resolveInitialReactorLocale(
          storage: storage,
          browserLocales: const <String>['xx-ZZ', 'fr-CA'],
          configuredLocale: 'de_DE',
        ),
        'fr_FR',
      );
      expect(
        resolveInitialReactorLocale(
          storage: _UnavailableStorage(),
          configuredLocale: 'tr_TR',
        ),
        'tr_TR',
      );
      expect(resolveInitialReactorLocale(configuredLocale: 'invalid'), 'en_US');
    });

    test('persists only a successfully installed locale', () async {
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      final ReactorLocalizations localizations = ReactorLocalizations();
      final ReactorLocaleManager manager = ReactorLocaleManager(
        initialLocale: 'en_US',
        storage: storage,
        localizations: localizations,
        loader: (String locale) async => locale == 'de_DE'
            ? _completeCatalog(appTitle: 'Reaktor-Web')
            : '{broken',
      );

      final ReactorLocaleSwitchResult german = await manager.switchTo('de_DE');
      expect(german.applied, isTrue);
      expect(manager.locale, 'de_DE');
      expect(storage.read(reactorLocaleStorageKey), 'de_DE');
      expect(localizations.text(SharedText.appTitle), 'Reaktor-Web');

      final ReactorLocaleSwitchResult failed = await manager.switchTo('fr_FR');
      expect(failed.applied, isFalse);
      expect(manager.locale, 'de_DE');
      expect(storage.read(reactorLocaleStorageKey), 'de_DE');
      expect(localizations.text(SharedText.appTitle), 'Reaktor-Web');
    });

    test(
      'retains the active locale for missing and partial catalogs',
      () async {
        final InMemoryFleetStorage storage = InMemoryFleetStorage();
        final ReactorLocalizations localizations = ReactorLocalizations();
        final ReactorLocaleManager manager = ReactorLocaleManager(
          initialLocale: 'en_US',
          storage: storage,
          localizations: localizations,
          loader: (String locale) async => switch (locale) {
            'de_DE' => _completeCatalog(appTitle: 'Reaktor-Web'),
            'fr_FR' => null,
            _ => '{"app.title":"React Web español"}',
          },
        );

        expect((await manager.switchTo('de_DE')).applied, isTrue);
        expect((await manager.switchTo('fr_FR')).applied, isFalse);
        expect((await manager.switchTo('es_ES')).applied, isFalse);
        expect(manager.locale, 'de_DE');
        expect(storage.read(reactorLocaleStorageKey), 'de_DE');
        expect(localizations.text(SharedText.appTitle), 'Reaktor-Web');
      },
    );

    test('ignores a slower superseded locale load', () async {
      final Completer<String?> german = Completer<String?>();
      final Completer<String?> french = Completer<String?>();
      final InMemoryFleetStorage storage = InMemoryFleetStorage();
      final ReactorLocalizations localizations = ReactorLocalizations();
      final ReactorLocaleManager manager = ReactorLocaleManager(
        initialLocale: 'en_US',
        storage: storage,
        localizations: localizations,
        loader: (String locale) =>
            locale == 'de_DE' ? german.future : french.future,
      );

      final Future<ReactorLocaleSwitchResult> germanResult = manager.switchTo(
        'de_DE',
      );
      final Future<ReactorLocaleSwitchResult> frenchResult = manager.switchTo(
        'fr_FR',
      );
      french.complete(_completeCatalog(appTitle: 'React Web français'));
      expect((await frenchResult).applied, isTrue);
      german.complete(_completeCatalog(appTitle: 'Reaktor-Web'));
      expect((await germanResult).superseded, isTrue);
      expect(manager.locale, 'fr_FR');
      expect(storage.read(reactorLocaleStorageKey), 'fr_FR');
      expect(localizations.text(SharedText.appTitle), 'React Web français');
    });

    test('only Hebrew is right-to-left', () {
      for (final ReactorLocaleDefinition locale in reactorLocales) {
        expect(locale.rtl, locale.code == 'he_IL', reason: locale.code);
      }
    });
  });
}
