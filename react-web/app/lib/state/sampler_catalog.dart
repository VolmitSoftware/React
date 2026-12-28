import 'dart:async';

import '../model/metric_history.dart';
import '../service/client_interfaces.dart';
import '../service/react_exceptions.dart';
import 'notifier.dart';

/// The samplers a server says it cannot report (Folia has no tick time),
/// from its metrics catalog. Live frames leave such samplers out, so
/// without this a page could only wait for them. Loaded once, when the
/// first page listens.
class SamplerCatalog extends Notifier {
  SamplerCatalog(this._client);

  final IHistoryClient? _client;
  Set<String> _notReported = const <String>{};
  List<MetricHistoryDescriptor>? _entries;
  bool _absent = false;
  bool _requested = false;
  bool _answered = false;
  bool _disposed = false;

  /// True when the server reported [samplerId] as one it cannot read.
  bool notReported(String samplerId) => _notReported.contains(samplerId);

  /// Every sampler that the server knows of or has stored values for. Null
  /// until it has answered.
  List<MetricHistoryDescriptor>? get entries => _entries;

  /// Whether the first question has come to an end, with or without an answer.
  bool get answered => _client == null || _answered;

  /// Whether the server stores no values at all.
  bool get absent => _client == null || _absent;

  /// Asks again, for a place that shows what is stored.
  void refresh() {
    if (_requested) unawaited(_load());
  }

  @override
  void addListener(void Function() listener) {
    super.addListener(listener);
    if (_requested) return;
    _requested = true;
    unawaited(_load());
  }

  Future<void> _load() async {
    final IHistoryClient? client = _client;
    if (client == null) return;
    try {
      final List<MetricHistoryDescriptor> catalog = await client
          .historyCatalog();
      if (_disposed) return;
      _entries = catalog;
      _answered = true;
      _absent = false;
      _notReported = <String>{
        for (final MetricHistoryDescriptor entry in catalog)
          if (entry.notReported) entry.id,
      };
      notifyListeners();
    } on ReactNotFound {
      if (_disposed) return;
      _absent = _answered = true;
      notifyListeners();
    } on Object {
      // Without a catalog nothing is marked; samplers simply wait.
      if (_disposed || _answered) return;
      _answered = true;
      notifyListeners();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
}
