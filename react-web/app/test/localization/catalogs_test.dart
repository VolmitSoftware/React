library;

import 'dart:convert';
import 'dart:typed_data';

import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:react_web/host/app_files.dart';
import 'package:react_web/localization/catalogs.dart';
import 'package:react_web/localization/reactor_locale.dart';
import 'package:react_web/localization/reactor_text.dart';
import 'package:react_web/localization/text/shared_text.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:test/test.dart';

final class _Files extends AppFiles {
  _Files(this.texts, {this.broken = const <String>{}});

  final Map<String, String> texts;
  final Set<String> broken;
  final List<String> asked = <String>[];

  @override
  Future<Uint8List> read(String path) async {
    asked.add(path);
    if (broken.contains(path)) throw StateError('HTTP 500: $path');
    final String? text = texts[path];
    if (text == null) throw MissingFile(path);
    return utf8.encode(text);
  }
}

String _catalog(String title) => jsonEncode(<String, String>{
  for (final ReactorText text in reactorTexts)
    text.key: text == SharedText.appTitle ? title : text.english,
});

http.Client _noRequests() => fail('nothing to ask another host for');

void main() {
  ReactorCatalogs catalogs(
    _Files files, {
    String configured = reactorEnglishLocale,
    String ownTexts = 'reactor-language.json',
    http.Client Function() requests = _noRequests,
  }) => ReactorCatalogs(
    files: files,
    requests: requests,
    configuredLocale: configured,
    ownTexts: ownTexts,
  );

  Future<Map<String, Object?>> load(
    ReactorCatalogs catalogs,
    String locale,
  ) async => jsonDecode(await catalogs.load(locale)) as Map<String, Object?>;

  test('English needs no file of its own', () async {
    final _Files files = _Files(const <String, String>{});
    final Map<String, Object?> english = await load(catalogs(files), 'en_US');
    expect(english['app.title'], 'React Web');
    expect(english, hasLength(reactorTexts.length));
    expect(files.asked, <String>['reactor-language.json']);
  });

  test('another language comes from its file', () async {
    final _Files files = _Files(<String, String>{
      'languages/de_DE.json': _catalog('Reaktor-Web'),
      'reactor-language.json': '{"app.title":"Own"}',
    });
    expect((await load(catalogs(files), 'de-de'))['app.title'], 'Reaktor-Web');
    expect(files.asked, <String>[
      'languages/de_DE.json',
    ], reason: 'the own texts are for the configured language');
  });

  test('own texts lie over the configured language', () async {
    final _Files files = _Files(<String, String>{
      'languages/de_DE.json': _catalog('Reaktor-Web'),
      'own/texts.json': '{"app.title":"Own"}',
    });
    final Map<String, Object?> german = await load(
      catalogs(files, configured: 'de-DE', ownTexts: '/own/texts.json'),
      'de_DE',
    );
    expect(german['app.title'], 'Own');
    expect(german, hasLength(reactorTexts.length));
  });

  test('own texts that fit no more are left out and named', () async {
    final List<String> lines = <String>[];
    final ReactorCatalogs own = ReactorCatalogs(
      files: _Files(<String, String>{
        'reactor-language.json': jsonEncode(<String, Object?>{
          'app.title': 'Own',
          'screen.worlds.subtitle': 'Ours',
          'language.load_failed': 'No {code}',
          'pair.link': 7,
        }),
      }),
      requests: _noRequests,
      configuredLocale: reactorEnglishLocale,
      ownTexts: 'reactor-language.json',
      log: lines.add,
    );
    final ReactorLocalizations texts = ReactorLocalizations();
    expect(texts.installCatalog(await own.load('en_US')), isNull);
    expect(texts.text(SharedText.appTitle), 'Own');
    expect(
      texts.snapshot.template(SharedText.languageLoadFailed),
      SharedText.languageLoadFailed.english,
    );
    expect(lines, hasLength(3));
    expect(lines[0], contains('screen.worlds.subtitle'));
    expect(lines[1], contains('language.load_failed'));
    expect(lines[2], contains('pair.link'));
  });

  test('own texts of another host are asked for there', () async {
    final List<Uri> asked = <Uri>[];
    int status = 200;
    final ReactorCatalogs remote = catalogs(
      _Files(const <String, String>{}),
      ownTexts: 'https://texts.example/react.json',
      requests: () => MockClient((http.Request request) async {
        asked.add(request.url);
        return http.Response('{"app.title":"Remote"}', status);
      }),
    );
    expect((await load(remote, 'en_US'))['app.title'], 'Remote');
    expect(asked, <Uri>[Uri.parse('https://texts.example/react.json')]);
    status = 404;
    expect((await load(remote, 'en_US'))['app.title'], 'React Web');
    status = 500;
    expect(() => remote.load('en_US'), throwsStateError);
  });

  test('a failed or incomplete file is an error, not English', () {
    expect(
      () => catalogs(_Files(const <String, String>{})).load('de_DE'),
      throwsA(isA<MissingFile>()),
    );
    expect(
      () => catalogs(
        _Files(const <String, String>{
          'languages/de_DE.json': '{"app.title":"Reaktor"}',
        }),
      ).load('de_DE'),
      throwsFormatException,
    );
    expect(
      () => catalogs(
        _Files(
          const <String, String>{},
          broken: const <String>{'reactor-language.json'},
        ),
      ).load('en_US'),
      throwsStateError,
    );
  });

  test('switching keeps the language when the file is missing', () async {
    final InMemoryFleetStorage storage = InMemoryFleetStorage();
    final ReactorLocalizations texts = ReactorLocalizations();
    final ReactorLocaleManager manager = ReactorLocaleManager(
      initialLocale: 'en_US',
      loader: catalogs(
        _Files(<String, String>{
          'languages/de_DE.json': _catalog('Reaktor-Web'),
        }),
      ).load,
      storage: storage,
      localizations: texts,
    );
    expect((await manager.switchTo('de_DE')).applied, isTrue);
    final ReactorLocaleSwitchResult french = await manager.switchTo('fr_FR');
    expect(french.applied, isFalse);
    expect(french.error, contains('languages/fr_FR.json'));
    expect(texts.text(SharedText.appTitle), 'Reaktor-Web');
    expect(storage.read(reactorLocaleStorageKey), 'de_DE');
  });
}
