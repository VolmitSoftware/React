import '../../console.dart';
import '../../frame/place_view.dart';
import '../../model/alert_thresholds.dart';
import '../../routes/place.dart';

final class SettingsModel extends PlaceModel {
  SettingsModel(this.console);

  final ReactConsole console;
  bool _browserOpen = true;
  bool _limitsOpen = true;
  int _asked = 0;

  bool get browserOpen => _browserOpen;
  bool get limitsOpen => _limitsOpen;

  /// Grows each time an address asks for the limits.
  int get limitsAsked => _asked;

  set browserOpen(bool open) {
    _browserOpen = open;
    notifyListeners();
  }

  set limitsOpen(bool open) {
    _limitsOpen = open;
    notifyListeners();
  }

  @override
  void open(SettingsPlace place) {
    if (place.section != SettingsSection.alerts) return;
    _limitsOpen = true;
    _asked++;
    notifyListeners();
  }

  @override
  void close() {}

  AlertThresholds get limits => console.alerts.limits;

  bool isDefault(Threshold limit) =>
      limit.of(limits) == limit.of(AlertThresholds.defaults);

  @override
  bool get headerState => !Threshold.values.every(isDefault);
}
