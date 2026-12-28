/// What a translation has to keep from its English text, checked by
/// `tool/locale_catalog.dart` and by the tests.
library;

import 'dart:convert';
import 'dart:io';

import 'package:react_web/localization/reactor_locale.dart';
import 'package:react_web/localization/reactor_text.dart';
import 'package:react_web/localization/text/shared_text.dart';

const JsonEncoder catalogEncoder = JsonEncoder.withIndent('  ');

/// The folders this tool reads and writes, next to `app/`.
final class CatalogFolders {
  const CatalogFolders({
    this.languages = '../languages',
    this.sameAsEnglish = 'tool/same_as_english',
    this.manifests = '../web/web/manifests',
  });

  final String languages;
  final String sameAsEnglish;
  final String manifests;

  File catalog(String locale, String area) =>
      File('$languages/$locale/$area.json');
  File names(String area) => File('$sameAsEnglish/$area.json');
  File manifest(String locale) => File('$manifests/$locale.webmanifest');
}

/// What is wrong in the 18 catalogs of [area], one line each.
List<String> catalogProblems(CatalogFolders folders, String area) {
  final List<ReactorText> texts = reactorTextAreas[area]!;
  final Map<String, ReactorText> byKey = <String, ReactorText>{
    for (final ReactorText text in texts) text.key: text,
  };
  final Map<String, Object?> names = _readObject(folders.names(area));
  Set<String> namesOf(String locale) => <String>{
    ...?(names[locale] as List<Object?>?)?.cast<String>(),
  };
  final List<String> problems = <String>[
    for (final MapEntry<String, Object?> each in names.entries)
      for (final Object? key in each.value! as List<Object?>)
        if (!byKey.containsKey(key))
          '${folders.names(area).path}: ${each.key} names $key, which is gone',
  ];
  for (final String locale in reactorSupportedLocales) {
    final File file = folders.catalog(locale, area);
    final Map<String, Object?> catalog;
    try {
      catalog = _readObject(file);
    } on FileSystemException {
      problems.add('${file.path}: missing');
      continue;
    } on FormatException catch (error) {
      problems.add('${file.path}: ${error.message}');
      continue;
    }
    for (final String key in byKey.keys) {
      if (!catalog.containsKey(key)) problems.add('${file.path}: no $key');
    }
    final Set<String> mayStayEnglish = namesOf('*').union(namesOf(locale));
    for (final MapEntry<String, Object?> entry in catalog.entries) {
      final ReactorText? text = byKey[entry.key];
      final Object? value = entry.value;
      final String? problem = text == null
          ? 'is not a text of this area'
          : value is! String
          ? 'is not a string'
          : locale == reactorEnglishLocale
          ? value == text.english
                ? null
                : 'differs from the enum'
          : value == text.english && !mayStayEnglish.contains(entry.key)
          ? 'is not translated'
          : translationProblem(text, locale, value);
      if (problem != null) problems.add('${file.path}: ${entry.key} $problem');
    }
  }
  return problems;
}

/// What is wrong with [value] as [text] in [locale]. Null when nothing is.
String? translationProblem(ReactorText text, String locale, String value) {
  final String? malformed = ReactorLocalizations.validateTemplate(text, value);
  if (malformed != null) return 'is refused by the page: $malformed';
  if (!_sameCounts(_protocolCounts(value), _protocolCounts(text.english))) {
    return 'repeats a placeholder or changes a command or value';
  }
  if (_brokenText.hasMatch(value)) return 'holds a known translation mistake';
  if (_hasForeignScript(locale, value)) return 'holds another writing system';
  if (!_hasBalancedBrackets(value)) return 'has unbalanced brackets';
  final int longest = text.english.length * 4 + 80;
  if (value.length > (longest > 300 ? longest : 300)) return 'is too long';
  if (_repeats(value) && !_repeats(text.english)) return 'repeats itself';
  return null;
}

List<String> manifestProblems(CatalogFolders folders) {
  final Set<String> names = <String>{
    for (final String locale in reactorSupportedLocales) '$locale.webmanifest',
  };
  return <String>[
    for (final String locale in reactorSupportedLocales)
      if (!folders.manifest(locale).existsSync() ||
          folders.manifest(locale).readAsStringSync() !=
              installManifest(folders, locale))
        '${folders.manifest(locale).path}: missing or out of date',
    for (final FileSystemEntity file in Directory(folders.manifests).listSync())
      if (!names.contains(file.uri.pathSegments.last))
        '${file.path}: belongs to no language',
  ];
}

/// The install manifest of [locale] with its name and description.
String installManifest(CatalogFolders folders, String locale) {
  final Map<String, Object?> catalog = _readObject(
    folders.catalog(locale, 'shared'),
  );
  final ReactorLocaleDefinition definition = reactorLocaleDefinition(locale);
  return '${catalogEncoder.convert(<String, Object?>{
    'name': catalog[SharedText.appTitle.key],
    'short_name': 'React',
    'description': catalog[SharedText.appDescription.key],
    'lang': definition.languageTag,
    'dir': definition.rtl ? 'rtl' : 'ltr',
    'id': '/',
    'start_url': '/',
    'scope': '/',
    'display': 'standalone',
    'background_color': '#0a0a0b',
    'theme_color': '#0a0a0b',
    'categories': <String>['developer', 'utilities'],
  })}\n';
}

/// The catalog of [locale] in the order of the enum, English from the enum
/// itself.
String sortedCatalog(CatalogFolders folders, String area, String locale) {
  final List<ReactorText> texts = reactorTextAreas[area]!;
  final Map<String, Object?> catalog = locale == reactorEnglishLocale
      ? <String, Object?>{
          for (final ReactorText text in texts) text.key: text.english,
        }
      : _readObject(folders.catalog(locale, area));
  final Map<String, Object?> sorted = <String, Object?>{
    for (final ReactorText text in texts)
      if (catalog.containsKey(text.key)) text.key: catalog.remove(text.key),
  };
  // What the enum does not know stays at the end, where --check reports it.
  return '${catalogEncoder.convert(<String, Object?>{...sorted, ...catalog})}\n';
}

Map<String, Object?> _readObject(File file) =>
    switch (jsonDecode(file.readAsStringSync())) {
      final Map<String, Object?> object => object,
      _ => throw const FormatException('must be a JSON object'),
    };

final RegExp _protocolToken = RegExp(
  r'''(?:<=|>=|==|!=|<|>)\s*-?\d+(?:\.\d+)?|\{[a-z][a-zA-Z0-9_]*\}|<[^>\n]+>|\b(?:https?|[a-z][a-z0-9+.-]*)://\S+|\[(?:SKIP|PASS|FAIL|INFO|WARN)\]|\[customCommands\.day\]|\["value-a", "value-b"\]|/give\s+<item>\s+<amount>|/re\s+map|/(?:react|reload|give|more|gms|gmc|gmsp|rl)\b|\b(?:lazy-gravity|nms-bridge|nms-hooks|crop-fast-forward)\b|\b[A-Za-z][A-Za-z0-9_]*[a-z][A-Z][A-Za-z0-9_]*\b|\b[A-Za-z][A-Za-z0-9_]*\s*=\s*(?:"[^"\n]*"|'[^'\n]*'|true|false|-?\d+(?:\.\d+)?)|\bNORMAL/PRESSURE/PANIC\b|\btrue/false\b|\b(?:sample|reset)\(\)''',
);

/// Mistakes that machine translations of these texts have made, and marks of
/// broken text.
final RegExp _brokenText = RegExp(
  r'\uFFFD|⟬|⟭|garrapat|refrigeraci|proyector|artículo 1|governacion|Estados Unidos|unregistered|for switching|anfitrión|guardia de marea|guardia del horizonte|teléfono|atún|paracaid|제품\s*정보|뚱|의논|자주 묻는|이름\s*\*|관련 기사|지원하다|연락처|회사연혁|내 계정|여행\s*일정|기타\s*제품|문의\s*사항|东道主|東道主|调值|調值|电话|電話|警卫|警衛|投手|鑄造|铸造|短手|裸體|裸体|跳伞|跳傘|金枪鱼|金槍魚|死刑|代币|代幣|萍萍|ưμ㼯A|无t|無t|预源|預源|女士:',
  caseSensitive: false,
  unicode: true,
);

final Map<String, RegExp> _scripts = <String, RegExp>{
  'ko_KR': RegExp(r'[\u1100-\u11FF\u3130-\u318F\uAC00-\uD7AF]', unicode: true),
  'he_IL': RegExp(r'[\u0590-\u05FF]', unicode: true),
  'ru_RU': RegExp(r'[\u0400-\u052F]', unicode: true),
  'ja-JP': RegExp(r'[\u3040-\u30FF]', unicode: true),
};

bool _hasForeignScript(String locale, String value) => _scripts.entries.any(
  (MapEntry<String, RegExp> script) =>
      script.key != locale && script.value.hasMatch(value),
);

Map<String, int> _protocolCounts(String value) {
  final Map<String, int> counts = <String, int>{};
  for (final RegExpMatch match in _protocolToken.allMatches(value)) {
    counts.update(match[0]!, (int count) => count + 1, ifAbsent: () => 1);
  }
  return counts;
}

bool _sameCounts(Map<String, int> left, Map<String, int> right) =>
    left.length == right.length &&
    left.entries.every(
      (MapEntry<String, int> each) => right[each.key] == each.value,
    );

bool _hasBalancedBrackets(String value) {
  final List<String> open = <String>[];
  for (final String character in value.split('')) {
    switch (character) {
      case '(' || '[':
        open.add(character == '(' ? ')' : ']');
      case ')' || ']':
        if (open.isEmpty || open.removeLast() != character) return false;
    }
  }
  return open.isEmpty;
}

final RegExp _wordSeparator = RegExp(
  r'[^A-Za-z0-9_\u00C0-\uFFFF]+',
  unicode: true,
);

/// Whether one to four words stand three times in a row.
bool _repeats(String value) {
  final List<String> words = value
      .toLowerCase()
      .split(_wordSeparator)
      .where((String word) => word.isNotEmpty)
      .toList();
  for (int size = 1; size <= 4; size++) {
    for (int start = 0; start + size * 3 <= words.length; start++) {
      final bool same = Iterable<int>.generate(size * 2).every(
        (int offset) => words[start + offset] == words[start + offset + size],
      );
      if (same) return true;
    }
  }
  return false;
}
