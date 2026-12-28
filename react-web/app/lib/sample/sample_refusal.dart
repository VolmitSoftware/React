/// A refused request, with the code the plugin sends.
final class SampleRefusal implements Exception {
  const SampleRefusal(this.status, this.code, this.message);

  const SampleRefusal.unknown(String what)
    : this(404, 'not_found', 'Unknown: $what');

  final int status;
  final String code;
  final String message;
}
