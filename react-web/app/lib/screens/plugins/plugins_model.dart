import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../model/metric_catalog.dart';
import '../../model/owner_info.dart';
import '../../model/plugin_api_pack.dart';
import '../../model/sampler_sample.dart';
import '../../model/server_snapshot.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../state/owners_controller.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import '../packs/pack_words.dart';
import 'plugin_costs.dart';

/// The plugins or mods of a server and what they cost.
final class PluginsModel extends PlaceModel {
  PluginsModel(this.console, this.server)
    : costs = PluginCosts(console, server);

  static const String dockId = 'plugin';

  final ReactConsole console;
  final ServerSession server;
  final PluginCosts costs;

  bool _shown = false;
  bool _hearsPacks = false;
  String _query = '';
  String? _picked;
  TableSort _sort = const TableSort('cost', descending: true);

  OwnersController get _owners => server.owners;

  String get query => _query;
  TableSort get sort => _sort;

  /// The id in the address, also one that the server does not have.
  String? get picked => _picked;
  bool get modded => server.identity.modded;

  String get failedText => reactorText(
    modded ? OperateText.modsLoadFailed : OperateText.pluginsLoadFailed,
  );

  List<OwnerInfo> get all => _owners.owners ?? const <OwnerInfo>[];

  /// Those that the search finds.
  List<OwnerInfo> get rows {
    final List<String> words = _query.toLowerCase().split(RegExp(r'\s+'))
      ..removeWhere((String word) => word.isEmpty);
    return <OwnerInfo>[
      for (final OwnerInfo owner in all)
        if (words.every('${owner.name} ${owner.id}'.toLowerCase().contains))
          owner,
    ];
  }

  OwnerInfo? ownerOf(String id) {
    final String wanted = id.toLowerCase();
    return all
        .where((OwnerInfo owner) => owner.id.toLowerCase() == wanted)
        .firstOrNull;
  }

  /// The one whose cost holds that of [owner].
  String? withinOf(OwnerInfo owner) => switch (owner.includedIn) {
    final String id => ownerOf(id)?.name ?? id,
    null => null,
  };

  @override
  void open(PluginsPlace place) {
    if (!_shown) {
      _shown = true;
      _owners.addListener(notifyListeners);
      costs.open();
      console.roles.addListener(_lookForPacks);
      console.live.watch(server.serverId).addListener(_lookForPacks);
    }
    _lookForPacks();
    _picked = place.owner;
    if (_picked != null) console.frame.showDock(dockId);
    notifyListeners();
  }

  @override
  void close() {
    if (!_shown) return;
    _shown = false;
    _owners.removeListener(notifyListeners);
    costs.close();
    console.roles.removeListener(_lookForPacks);
    console.live.watch(server.serverId).removeListener(_lookForPacks);
    if (_hearsPacks) server.packs.removeListener(notifyListeners);
    _hearsPacks = false;
  }

  /// The tab counts the packs that need care. Only an admin may read them.
  void _lookForPacks() {
    if (_hearsPacks || !_shown || !mayReadPacks(server)) return;
    _hearsPacks = true;
    server.packs.addListener(notifyListeners);
  }

  /// Shows what is known about [owner]; a second press puts that away.
  void pick(OwnerInfo owner) =>
      owner.id == _picked ? putAway() : show(owner.id);

  void show(String id) =>
      console.route.change(PluginsPlace(server.serverId, owner: id));

  void putAway() => console.route.change(PluginsPlace(server.serverId));

  void search(String text) {
    _query = text;
    notifyListeners();
  }

  void sortBy(TableSort sort) {
    _sort = sort;
    notifyListeners();
  }

  /// The metrics that a plugin gives by itself or through an API pack.
  List<String> metricsOf(OwnerInfo owner) {
    final ServerSnapshot? snapshot = console.live
        .server(server.serverId)
        ?.snapshot;
    if (snapshot == null) return const <String>[];
    bool isOwner(String name) =>
        name.toLowerCase() == owner.name.toLowerCase() ||
        name.toLowerCase() == owner.id.toLowerCase();
    return <String>{
      for (final MapEntry<String, List<SamplerSample>> found
          in availableIntegrationSamples(snapshot).entries)
        if (isOwner(found.key))
          for (final SamplerSample sample in found.value) sample.id,
      if (mayReadPacks(server))
        for (final PluginApiPack pack
            in server.packs.catalog?.packs ?? const <PluginApiPack>[])
          if (isOwner(pack.targetPlugin))
            for (final PluginApiMetric metric in pack.metrics)
              if (snapshot.sampler(metric.samplerId) != null) metric.samplerId,
    }.toList();
  }

  StaleMark? get stale =>
      switch ((_owners.hasValue, _owners.error, _owners.readAt)) {
        (true, final Object error, final DateTime at) => StaleMark(
          readAt: at,
          error: error,
          retry: () => _owners.load().ignore(),
        ),
        _ => switch ((costs.error, costs.readAt)) {
          (final Object error, final DateTime at) => StaleMark(
            readAt: at,
            error: error,
            retry: () => costs.now().ignore(),
          ),
          _ => null,
        },
      };

  @override
  List<Watchable> get watches => <Watchable>[
    costs,
    server.identity,
    server.drafts,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    all.length,
    costs.known ? costs.total.toStringAsFixed(1) : null,
    costs.measuring,
    _query,
    rows.length,
    modded,
    packTrouble(server),
    server.drafts.count,
    stale?.readAt,
  );

  @override
  Object? get dockState => switch (_picked) {
    null => null,
    final String id => ownerOf(id)?.name ?? id,
  };

  @override
  void dispose() {
    close();
    costs.dispose();
    super.dispose();
  }
}
