/// Where the texts of a language come from: the files beside the page.
library;

import 'dart:convert';

import 'package:http/http.dart' as http;

import '../host/app_files.dart';
import 'reactor_locale.dart';
import 'reactor_text.dart';

/// The language of this copy of the page when neither the person nor the
/// browser names one.
const String configuredReactorLocale = String.fromEnvironment(
  'REACTOR_LANGUAGE',
  defaultValue: reactorEnglishLocale,
);

const String _configuredOwnTexts = String.fromEnvironment(
  'REACTOR_LANGUAGE_URL',
  defaultValue: 'reactor-language.json',
);

/// The complete catalog of a language. Whoever hosts the page can put own
/// texts over the ones of the language it is configured for.
final class ReactorCatalogs {
  const ReactorCatalogs({
    required this.files,
    required this.requests,
    this.configuredLocale = configuredReactorLocale,
    this.ownTexts = _configuredOwnTexts,
    this.log = print,
  });

  final AppFiles files;

  /// For [ownTexts] that lie on another host.
  final http.Client Function() requests;
  final String configuredLocale;

  /// A path below the page, or an address that names a host.
  final String ownTexts;

  /// Takes a line for whoever hosts the page.
  final void Function(String line) log;

  /// The catalog of [requested] as JSON. Throws when it is incomplete or
  /// cannot be read.
  Future<String> load(String requested) async {
    final String locale = canonicalReactorLocale(requested);
    final String shipped = locale == reactorEnglishLocale
        ? jsonEncode(<String, String>{
            for (final ReactorText text in reactorTexts) text.key: text.english,
          })
        : await files.text('languages/$locale.json');
    final String? problem = ReactorLocalizations().installCatalog(shipped);
    if (problem != null) throw FormatException(problem);
    if (!_isConfigured(locale)) return shipped;
    final String? own = await _readOwnTexts();
    return own == null
        ? shipped
        : jsonEncode(<String, Object?>{
            ..._object(shipped),
            ..._usable(_object(own)),
          });
  }

  /// [own] without the texts that an update of the page has dropped or given
  /// other placeholders.
  Map<String, Object?> _usable(Map<String, Object?> own) {
    final Map<String, ReactorText> known = <String, ReactorText>{
      for (final ReactorText text in reactorTexts) text.key: text,
    };
    final Map<String, Object?> usable = <String, Object?>{};
    for (final MapEntry<String, Object?>(:String key, :Object? value)
        in own.entries) {
      final String? problem = switch ((known[key], value)) {
        (null, _) => 'React Web has no such text.',
        (final ReactorText text, final String words) =>
          ReactorLocalizations.validateTemplate(text, words),
        _ => 'It must be a string.',
      };
      if (problem == null) {
        usable[key] = value;
      } else {
        log('$ownTexts: $key is left out. $problem');
      }
    }
    return usable;
  }

  bool _isConfigured(String locale) =>
      matchReactorLocale(configuredLocale) == locale;

  Future<String?> _readOwnTexts() async {
    final Uri address = Uri.parse(ownTexts);
    if (address.hasAuthority) return _request(address);
    try {
      return await files.text(ownTexts.replaceFirst(RegExp('^/+'), ''));
    } on MissingFile {
      return null;
    }
  }

  Future<String?> _request(Uri address) async {
    final http.Client client = requests();
    try {
      final http.Response answer = await client.get(address);
      if (answer.statusCode == 404) return null;
      if (answer.statusCode < 200 || answer.statusCode >= 300) {
        throw StateError('HTTP ${answer.statusCode}: $address');
      }
      return utf8.decode(answer.bodyBytes);
    } finally {
      client.close();
    }
  }
}

Map<String, Object?> _object(String source) => switch (jsonDecode(source)) {
  final Map<String, Object?> texts => texts,
  _ => throw const FormatException('A catalog must be a JSON object.'),
};
