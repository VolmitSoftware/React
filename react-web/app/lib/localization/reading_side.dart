/// Texts that mix a language which reads from the right with values, names
/// and addresses which do not.
library;

final RegExp _fromRight = RegExp(r'[\u0590-\u08FF]');
final RegExp _bareNumber = RegExp(r'^\d+(?:[.,]\d+)*$');

/// Whether [text] has letters that read from the right.
bool readsFromRight(String text) => _fromRight.hasMatch(text);

/// [text] in its own order inside a sentence that reads from the right: a value
/// with its unit, an address. Without it "8.4 ms" turns around, and a number
/// below zero has its minus sign behind it.
String setApart(String text) =>
    text.isEmpty || readsFromRight(text) || _bareNumber.hasMatch(text)
    ? text
    : '\u2066$text\u2069';

/// [text] for a drawing, which counts from the left in every language.
String inDrawing(String text) =>
    readsFromRight(text) ? '\u2067$text\u2069' : text;

/// "8.4 ms, limit 10".
String inOneLine(Iterable<String> parts, {String between = ', '}) =>
    parts.any(readsFromRight)
    ? parts.map(setApart).join(between)
    : parts.join(between);
