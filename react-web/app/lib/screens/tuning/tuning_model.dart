import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/control_item.dart';
import '../../model/preset.dart';
import '../../model/server_revisions.dart';
import '../../routes/place.dart';
import '../../state/config_controller.dart';
import '../../state/grants.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/preferences.dart';
import '../../state/server_session.dart';
import '../../ui/gate.dart';
import 'feature_rows.dart';
import 'features_model.dart';
import 'worlds_model.dart';

/// Everything that can be set on a server: its features and tweaks, the
/// limits of its worlds and its configuration file.
final class TuningModel extends PlaceModel {
  TuningModel(this.console, this.server)
    : features = FeaturesModel(console, server),
      worlds = WorldsModel(server),
      _place = TuningPlace(server.serverId);

  final ReactConsole console;
  final ServerSession server;
  final FeaturesModel features;
  final WorldsModel worlds;

  TuningPlace _place;
  bool _hearsConfig = false;
  final Set<String> _folded = <String>{};

  /// Another number after each change of the tab, its search or the
  /// configuration.
  int get version => _version;
  int _version = 0;

  TuningTab get tab => _place.tab;
  String get query => _place.query ?? '';
  ConfigController get config => server.config;

  @override
  void open(TuningPlace place) {
    _place = place;
    features.open(
      FeatureKind.named(place.kind),
      place.tab == TuningTab.features ? query : '',
    );
    _hearConfig(place.tab == TuningTab.config);
    _tell();
  }

  @override
  void close() {
    features.close();
    _hearConfig(false);
  }

  /// The file is read once its tab opens, and not before.
  void _hearConfig(bool hears) {
    if (hears == _hearsConfig) return;
    _hearsConfig = hears;
    hears ? config.addListener(_tell) : config.removeListener(_tell);
  }

  void _tell() {
    if (disposed) return;
    _version++;
    notifyListeners();
  }

  /// The configuration is for Advanced. It shows in Simple as well while it
  /// is open or has edits, so that no edit hides.
  bool get offersConfig =>
      console.preferences.advanced ||
      tab == TuningTab.config ||
      editsIn(TuningTab.config) > 0;

  int editsIn(TuningTab tab) => switch (tab) {
    TuningTab.features =>
      server.edits.countOf(RevisionKind.features) +
          server.edits.countOf(RevisionKind.tweaks),
    TuningTab.worlds => server.edits.countOf(RevisionKind.worlds),
    TuningTab.config => server.edits.countOf(RevisionKind.config),
  };

  /// All unsaved edits of the server. One press saves them all.
  int get unsaved => server.edits.count;

  bool get saving => server.edits.saving;

  Grant get maySave => console.maySave(server);
  Grant get mayPreset => grantFor(server, Need.administer);

  /// Whether nothing in the open tab can be changed now.
  bool get readOnly =>
      grantFor(server, tab == TuningTab.config ? Need.administer : Need.operate)
          is Refused;

  Future<void> save() => console.save(server.serverId);

  void discard() => console.discard(server.serverId);

  void show(TuningTab tab) =>
      console.route.change(TuningPlace(server.serverId, tab: tab));

  void search(String text) => console.route.change(
    TuningPlace(
      server.serverId,
      tab: tab,
      kind: _place.kind,
      query: text.isEmpty ? null : text,
    ),
  );

  void filter(FeatureKind kind) => console.route.change(
    TuningPlace(
      server.serverId,
      kind: kind == FeatureKind.all ? null : kind.name,
      query: _place.query,
    ),
  );

  void showAll() => console.route.change(TuningPlace(server.serverId));

  /// Leads to the settings of the feature behind the world limits.
  void showDefaults() {
    final ControlItem? feature = worlds.feature;
    if (feature == null) return;
    if (!console.preferences.advanced) console.showMode(ReactorMode.advanced);
    features.unfold(feature.id);
    console.route.change(TuningPlace(server.serverId, query: feature.name));
  }

  bool isFolded(String section) => _folded.contains(section);

  void toggleSection(String section) {
    if (!_folded.remove(section)) _folded.add(section);
    _tell();
  }

  /// The features of a preset that this server has, in the order of the
  /// plugin.
  List<ControlItem> get presetFeatures {
    final Map<String, ControlItem> known = <String, ControlItem>{
      for (final ControlItem item in server.features.items) item.id: item,
    };
    return <ControlItem>[for (final String id in kPresetFeatureIds) ?known[id]];
  }

  /// Applies [preset] and answers with the error, if any. Unsaved edits stay
  /// as they are.
  Future<Object?> apply(String preset, String name) async {
    final Map<String, bool> before = <String, bool>{
      for (final ControlItem item in server.features.items)
        item.id: item.enabled,
    };
    final Object? error = await config.applyPreset(preset);
    if (error != null || disposed) return error;
    await server.features.load();
    if (disposed) return null;
    final List<String> changed = <String>[
      for (final ControlItem item in server.features.items)
        if (before[item.id] != item.enabled) item.id,
    ];
    features.touch(changed);
    console.messages.done(
      'preset ${server.serverId}',
      reactorText(
        switch (changed.length) {
          0 => OperateText.presetApplied,
          1 => OperateText.presetAppliedOne,
          _ => OperateText.presetAppliedMany,
        },
        <String, Object?>{
          'preset': name,
          if (changed.length > 1) 'count': changed.length,
        },
      ),
      action: changed.isEmpty
          ? null
          : MessageAction(
              reactorText(SharedText.frameShow),
              () => console.route.go(
                TuningPlace(server.serverId, kind: FeatureKind.changed.name),
              ),
            ),
    );
    return null;
  }

  double? get slowest => console.live
      .server(server.serverId)
      ?.snapshot
      ?.byId[WorldsModel.slowestSampler]
      ?.value;

  @override
  List<Watchable> get watches => <Watchable>[
    features,
    worlds.worlds,
    server.edits,
    console.preferences,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    (tab, query, features.kind, saving, unsaved, offersConfig),
    (
      editsIn(TuningTab.features),
      editsIn(TuningTab.worlds),
      editsIn(TuningTab.config),
    ),
    (
      features.on,
      features.count,
      features.run,
      features.run?.done,
      features.run?.stopped,
      features.toSwitch(on: true).length,
      features.toSwitch(on: false).length,
      features.shown.length,
    ),
    (features.stale?.readAt, worlds.stale?.readAt, config.error),
    worlds.worlds.contradicted,
    (worlds.worlds.worlds.length, slowest?.round()),
    switch (features.grant) {
      Allowed() => null,
      Refused(:final String reason) => reason,
    },
    readOnly,
    switch (mayPreset) {
      Allowed() => null,
      Refused(:final String reason) => reason,
    },
    switch (maySave) {
      Allowed() => null,
      Refused(:final String reason) => reason,
    },
  );

  @override
  void dispose() {
    close();
    features.dispose();
    worlds.dispose();
    super.dispose();
  }
}
