typedef Json = Map<String, Object?>;

/// What a person allows programs on the computer to do.
enum Access { off, read, edit }

/// A call that is not carried out, with a sentence that says what to do instead.
final class Refusal implements Exception {
  const Refusal(this.message);

  static const Refusal readOnly = Refusal(
    'Read-only session. Edit draft is disabled.',
  );
  static const Refusal off = Refusal('Agent access (MCP) is off.');
  static const Refusal busy = Refusal(
    'Finish the current editor action first.',
  );
  static const Refusal late = Refusal(
    'Request cancelled or timed out. Check the current revision before retrying.',
  );

  final String message;

  @override
  String toString() => message;
}
