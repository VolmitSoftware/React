import 'access.dart';

/// The JSON Pointer to [trail], whose parts are keys and indexes.
String pointerOf(Iterable<Object> trail) => trail
    .map(
      (Object part) =>
          '/${'$part'.replaceAll('~', '~0').replaceAll('/', '~1')}',
    )
    .join();

List<String> partsOf(String pointer) {
  if (pointer.isEmpty) return const <String>[];
  if (!pointer.startsWith('/') || RegExp('~(?![01])').hasMatch(pointer)) {
    throw const Refusal('Use a JSON Pointer beginning with /.');
  }
  return <String>[
    for (final String part in pointer.substring(1).split('/'))
      part.replaceAll('~1', '/').replaceAll('~0', '~'),
  ];
}

Object? readAt(Object? document, String pointer) {
  Object? value = document;
  for (final String part in partsOf(pointer)) {
    value = _inside(value, part);
  }
  return value;
}

/// [document] with one change, `add`, `replace` or `remove`. The document itself stays as it is.
Object? changeAt(Object? document, String op, String pointer, {Object? value}) {
  final List<String> parts = partsOf(pointer);
  if (parts.isEmpty) throw const Refusal('Use write for the whole document.');
  return _changed(document, parts, 0, op, value);
}

Object? _changed(
  Object? holder,
  List<String> parts,
  int depth,
  String op,
  Object? value,
) {
  final String part = parts[depth];
  final bool last = depth == parts.length - 1;
  if (!last) {
    final Object? next = _changed(
      _inside(holder, part),
      parts,
      depth + 1,
      op,
      value,
    );
    return switch (holder) {
      final List<Object?> list => <Object?>[
        ...list,
      ]..[_slot(list, part)] = next,
      final Json object => <String, Object?>{...object, part: next},
      _ => throw Refusal('Missing field $part.'),
    };
  }
  if (!const <String>['add', 'replace', 'remove'].contains(op)) {
    throw const Refusal('Unknown edit operation.');
  }
  switch (holder) {
    case final List<Object?> list:
      final int slot = _slot(list, part, adds: op == 'add');
      return switch (op) {
        'add' => <Object?>[...list]..insert(slot, value),
        'replace' => <Object?>[...list]..[slot] = value,
        _ => <Object?>[...list]..removeAt(slot),
      };
    case final Json object:
      if (op != 'add' && !object.containsKey(part)) {
        throw Refusal('Missing key $part.');
      }
      return op == 'remove'
          ? (<String, Object?>{...object}..remove(part))
          : <String, Object?>{...object, part: value};
    default:
      throw const Refusal('Choose a key in an object or list.');
  }
}

Object? _inside(Object? holder, String part) => switch (holder) {
  final List<Object?> list => list[_slot(list, part)],
  final Json object when object.containsKey(part) => object[part],
  _ => throw Refusal('Missing field $part.'),
};

int _slot(List<Object?> list, String part, {bool adds = false}) {
  if (adds && part == '-') return list.length;
  final int? slot = int.tryParse(part);
  if (slot == null ||
      '$slot' != part ||
      slot < 0 ||
      slot >= list.length + (adds ? 1 : 0)) {
    throw Refusal('Invalid list index $part.');
  }
  return slot;
}
