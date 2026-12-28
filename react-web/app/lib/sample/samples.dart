import 'package:http/http.dart' as http;

/// Servers that answer inside the page. Known without the program that
/// answers for them, because only a page opened from disk loads that.
abstract interface class Samples {
  static bool answers(String host) => host.endsWith('.sample');

  /// The saved servers of a first visit, as `reactor.fleet` keeps them.
  Future<List<Object?>> saved();

  /// Requests to the sample servers stay here; all others go to [others].
  http.Client requests(http.Client others);
}
