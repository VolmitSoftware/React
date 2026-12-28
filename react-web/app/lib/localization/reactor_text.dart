/// The texts of the interface and the language they are shown in.
library;

import 'dart:collection';
import 'dart:convert';

import 'reading_side.dart';
import 'text/code_text.dart';
import 'text/operate_text.dart';
import 'text/servers_text.dart';
import 'text/shared_text.dart';
import 'text/watch_text.dart';

/// One text of the interface. Each area of the app has its own enum, so that
/// two areas never edit the same file.
abstract interface class ReactorText {
  String get key;
  String get english;
  Set<String> get placeholders;
}

/// The areas in the order of the published catalog. The name of an area is
/// the name of its file under `languages/<locale>/`.
const Map<String, List<ReactorText>> reactorTextAreas =
    <String, List<ReactorText>>{
      'shared': SharedText.values,
      'servers': ServersText.values,
      'watch': WatchText.values,
      'code': CodeText.values,
      'operate': OperateText.values,
    };

final List<ReactorText> reactorTexts = List<ReactorText>.unmodifiable(
  reactorTextAreas.values.expand((List<ReactorText> area) => area),
);

final class ReactorLocaleSnapshot {
  final Map<ReactorText, String> _messages;

  ReactorLocaleSnapshot._(Map<ReactorText, String> messages)
    : _messages = UnmodifiableMapView<ReactorText, String>(messages);

  factory ReactorLocaleSnapshot.english() =>
      ReactorLocaleSnapshot._(<ReactorText, String>{
        for (final ReactorText key in reactorTexts) key: key.english,
      });

  String template(ReactorText key) => _messages[key] ?? key.english;
}

final class ReactorLocalizations {
  static final RegExp _placeholderPattern = RegExp(r'\{([a-z][a-zA-Z0-9_]*)\}');

  ReactorLocaleSnapshot _snapshot = ReactorLocaleSnapshot.english();

  ReactorLocaleSnapshot get snapshot => _snapshot;

  String text(
    ReactorText key, [
    Map<String, Object?> arguments = const <String, Object?>{},
  ]) {
    _validateArguments(key, arguments);
    final String template = _snapshot.template(key);
    if (arguments.isEmpty) return template;
    final Map<String, String> said = <String, String>{
      for (final MapEntry<String, Object?> argument in arguments.entries)
        argument.key: '${argument.value ?? ''}',
    };
    final bool fromRight =
        readsFromRight(template) || said.values.any(readsFromRight);
    return template.replaceAllMapped(_placeholderPattern, (Match match) {
      final String value = said[match.group(1)!]!;
      return fromRight ? setApart(value) : value;
    });
  }

  /// Shows the texts of [source], a complete catalog as JSON. Returns why
  /// it cannot be used, and then the texts stay as they are.
  String? installCatalog(String source) {
    final Object? decoded;
    try {
      decoded = jsonDecode(source);
    } on FormatException catch (error) {
      return 'The locale catalog is invalid JSON: ${error.message}';
    }
    if (decoded is! Map<String, Object?>) {
      return 'The locale catalog must be a JSON object.';
    }
    final Map<String, ReactorText> keysById = <String, ReactorText>{
      for (final ReactorText key in reactorTexts) key.key: key,
    };
    final Map<ReactorText, String> messages = <ReactorText, String>{};
    for (final MapEntry<String, Object?> entry in decoded.entries) {
      final ReactorText? key = keysById[entry.key];
      if (key == null) return 'Unknown localization key: ${entry.key}';
      final Object? template = entry.value;
      if (template is! String) {
        return 'Localization value for ${entry.key} must be a string.';
      }
      final String? problem = validateTemplate(key, template);
      if (problem != null) return problem;
      messages[key] = template;
    }
    if (messages.length != keysById.length) {
      return 'A locale catalog must define every localization key.';
    }
    _snapshot = ReactorLocaleSnapshot._(messages);
    return null;
  }

  static String? validateDefinitions() {
    final Set<String> ids = <String>{};
    for (final ReactorText key in reactorTexts) {
      if (!ids.add(key.key)) {
        return 'Duplicate localization key ID: ${key.key}';
      }
      final String? validationError = validateTemplate(key, key.english);
      if (validationError != null) {
        return validationError;
      }
    }
    return null;
  }

  /// Why [template] cannot stand for [key]. Null when it can.
  static String? validateTemplate(ReactorText key, String template) {
    if (template.trim().isEmpty) {
      return 'Localization key ${key.key} must not be empty.';
    }
    final Set<String> found = _extractPlaceholders(template);
    if (!_sameNames(found, key.placeholders)) {
      return 'Localization key ${key.key} must use placeholders '
          '${key.placeholders.toList()..sort()}, found '
          '${found.toList()..sort()}.';
    }

    final String withoutPlaceholders = template.replaceAll(
      _placeholderPattern,
      '',
    );
    if (withoutPlaceholders.contains('{') ||
        withoutPlaceholders.contains('}')) {
      return 'Localization key ${key.key} contains malformed placeholders.';
    }
    return null;
  }

  static Set<String> _extractPlaceholders(String template) =>
      _placeholderPattern
          .allMatches(template)
          .map((Match match) => match.group(1)!)
          .toSet();

  static void _validateArguments(
    ReactorText key,
    Map<String, Object?> arguments,
  ) {
    final Set<String> supplied = arguments.keys.toSet();
    if (!_sameNames(supplied, key.placeholders)) {
      throw ArgumentError.value(
        supplied,
        'arguments',
        'Localization key ${key.key} requires ${key.placeholders}.',
      );
    }
  }

  static bool _sameNames(Set<String> left, Set<String> right) =>
      left.length == right.length && left.containsAll(right);
}

final ReactorLocalizations reactorLocalizations = ReactorLocalizations();

String reactorText(
  ReactorText key, [
  Map<String, Object?> arguments = const <String, Object?>{},
]) => reactorLocalizations.text(key, arguments);
