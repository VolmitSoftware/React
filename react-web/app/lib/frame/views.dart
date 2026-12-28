import '../routes/place.dart';
import '../screens/alerts/alerts_view.dart';
import '../screens/console/console_view.dart';
import '../screens/map/map_view.dart';
import '../screens/metrics/metrics_view.dart';
import '../screens/network/proxy_now_view.dart';
import '../screens/now/now_view.dart';
import '../screens/packs/pack_view.dart';
import '../screens/packs/packs_view.dart';
import '../screens/pair/pair_view.dart';
import '../screens/plugins/plugins_view.dart';
import '../screens/profiler/profiler_view.dart';
import '../screens/servers/servers_view.dart';
import '../screens/settings/settings_view.dart';
import '../screens/snapshots/snapshot_view.dart';
import '../screens/snapshots/snapshots_view.dart';
import '../screens/tuning/tuning_view.dart';
import 'place_view.dart';

/// Which view draws [place]. Null for an address without a place.
PlaceView<PlaceModel>? viewOf(Place place, {required bool proxy}) =>
    switch (place) {
      StartPlace() || PairPlace() => const PairView(),
      ServersPlace() => const ServersView(),
      AlertsPlace() => const AlertsView(),
      SettingsPlace() => const SettingsView(),
      NowPlace() => proxy ? const ProxyNowView() : const NowView(),
      MetricsPlace() => const MetricsView(),
      MapPlace() => const MapView(),
      ProfilerPlace() => const ProfilerView(),
      SnapshotsPlace() => const SnapshotsView(),
      SnapshotPlace() => const SnapshotView(),
      ConsolePlace() => const ConsoleView(),
      PluginsPlace() => const PluginsView(),
      PacksPlace(pack: null) => const PacksView(),
      PacksPlace() => const PackView(),
      TuningPlace() => const TuningView(),
      UnknownPlace() => null,
    };
