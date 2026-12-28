import '../model/range_history.dart';
import 'fleet_storage.dart';
import 'notifier.dart';

/// The storage key the last picked range is kept under, per browser.
const String chartRangeStorageKey = 'reactor.chart_range';

/// The time range of every chart, one for all servers. The browser keeps it
/// for the next visit.
class RangePick extends Notifier {
  RangePick([this._storage]) : _range = _remembered(_storage);

  final FleetStorage? _storage;
  ChartRange _range;

  ChartRange get range => _range;

  /// The range for a chart that has only [offers], the shortest one first.
  ChartRange within(List<ChartRange> offers) =>
      offers.contains(_range) ? _range : offers.first;

  void select(ChartRange range) {
    if (range == _range) return;
    _range = range;
    try {
      _storage?.write(chartRangeStorageKey, range.id);
    } on Object {
      // Storage is switched off: the pick lasts as long as the page.
    }
    notifyListeners();
  }

  /// Takes over what another tab has written.
  void reload() {
    final ChartRange stored = _remembered(_storage);
    if (stored == _range) return;
    _range = stored;
    notifyListeners();
  }

  static ChartRange _remembered(FleetStorage? storage) {
    try {
      final String? stored = storage?.read(chartRangeStorageKey);
      return (stored == null ? null : ChartRange.byId(stored)) ??
          ChartRange.live;
    } on Object {
      return ChartRange.live;
    }
  }
}
