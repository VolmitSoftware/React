import 'access.dart';

/// One argument of a tool: what the client is told about it, and what the page accepts.
sealed class Arg {
  const Arg({this.about = '', this.needed = false});

  final String about;
  final bool needed;

  Json get _kind;

  /// A sentence about what is wrong with [value], which stands [at] this place.
  String? _fault(Object value, String at);

  Json get schema => <String, Object?>{
    ..._kind,
    if (about.isNotEmpty) 'description': about,
  };
}

final class TextArg extends Arg {
  const TextArg({
    super.about,
    super.needed,
    this.choices = const <String>[],
    this.longest,
  });

  final List<String> choices;
  final int? longest;

  @override
  Json get _kind => <String, Object?>{
    'type': 'string',
    if (choices.isNotEmpty) 'enum': choices,
    'maxLength': ?longest,
  };

  @override
  String? _fault(Object value, String at) {
    if (value is! String) return '$at is a text.';
    if (choices.isNotEmpty && !choices.contains(value)) {
      return '$at is one of ${choices.join(', ')}.';
    }
    final int? most = longest;
    return most != null && value.length > most
        ? '$at has at most $most characters.'
        : null;
  }
}

final class WholeArg extends Arg {
  const WholeArg({super.about, super.needed, this.least, this.most});

  final int? least;
  final int? most;

  @override
  Json get _kind => <String, Object?>{
    'type': 'integer',
    'minimum': ?least,
    'maximum': ?most,
  };

  @override
  String? _fault(Object value, String at) =>
      value is! num || !value.isFinite || value != value.roundToDouble()
      ? '$at is a whole number.'
      : _range(value, at, least, most);
}

final class NumberArg extends Arg {
  const NumberArg({super.about, super.needed, this.least, this.most});

  final num? least;
  final num? most;

  @override
  Json get _kind => <String, Object?>{
    'type': 'number',
    'minimum': ?least,
    'maximum': ?most,
  };

  @override
  String? _fault(Object value, String at) => value is! num || !value.isFinite
      ? '$at is a number.'
      : _range(value, at, least, most);
}

String? _range(num value, String at, num? least, num? most) {
  if (least != null && value < least) return '$at is at least $least.';
  return most != null && value > most ? '$at is at most $most.' : null;
}

final class FlagArg extends Arg {
  const FlagArg({super.about, super.needed});

  @override
  Json get _kind => const <String, Object?>{'type': 'boolean'};

  @override
  String? _fault(Object value, String at) =>
      value is bool ? null : '$at is true or false.';
}

final class ListArg extends Arg {
  const ListArg(
    this.items, {
    super.about,
    super.needed,
    this.least = 0,
    this.most = 1000,
  });

  final Arg items;
  final int least;
  final int most;

  @override
  Json get _kind => <String, Object?>{
    'type': 'array',
    'items': items.schema,
    if (least > 0) 'minItems': least,
    'maxItems': most,
  };

  @override
  String? _fault(Object value, String at) {
    if (value is! List<Object?>) return '$at is a list.';
    if (value.length < least || value.length > most) {
      return '$at has $least to $most entries.';
    }
    for (final (int index, Object? item) in value.indexed) {
      final String? fault = item == null && items is! AnyArg
          ? 'Give $at/$index.'
          : item == null
          ? null
          : items._fault(item, '$at/$index');
      if (fault != null) return fault;
    }
    return null;
  }
}

final class ObjectArg extends Arg {
  const ObjectArg(this.fields, {super.about, super.needed});

  final Map<String, Arg> fields;

  @override
  Json get _kind => schemaOf(fields);

  @override
  String? _fault(Object value, String at) =>
      value is Json ? _faultIn(fields, value, '$at/') : '$at is an object.';
}

/// Any JSON value, null as well.
final class AnyArg extends Arg {
  const AnyArg({super.about, super.needed});

  @override
  Json get _kind => const <String, Object?>{};

  @override
  String? _fault(Object value, String at) => null;
}

Json schemaOf(Map<String, Arg> fields) {
  final List<String> needed = <String>[
    for (final MapEntry<String, Arg>(:String key, :Arg value) in fields.entries)
      if (value.needed) key,
  ];
  return <String, Object?>{
    'type': 'object',
    'properties': <String, Object?>{
      for (final MapEntry<String, Arg>(:String key, :Arg value)
          in fields.entries)
        key: value.schema,
    },
    if (needed.isNotEmpty) 'required': needed,
    'additionalProperties': false,
  };
}

/// What is wrong with [given], or null.
String? faultOf(Map<String, Arg> fields, Json given) =>
    _faultIn(fields, given, '');

String? _faultIn(Map<String, Arg> fields, Json given, String before) {
  for (final String name in given.keys) {
    if (!fields.containsKey(name)) return 'There is no argument $before$name.';
  }
  for (final MapEntry<String, Arg>(key: String name, value: Arg field)
      in fields.entries) {
    final Object? value = given[name];
    if (value != null) {
      final String? fault = field._fault(value, '$before$name');
      if (fault != null) return fault;
    } else if (field.needed && !(field is AnyArg && given.containsKey(name))) {
      return 'Give $before$name.';
    }
  }
  return null;
}
