import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../routes/place.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'config_sections.dart';
import 'feature_list.dart';
import 'feature_rows.dart';
import 'features_model.dart';
import 'preset_dialog.dart';
import 'switch_run.dart';
import 'tuning_model.dart';
import 'world_limits.dart';
import 'worlds_model.dart';

class TuningView extends PlaceView<TuningModel> {
  const TuningView();

  @override
  TuningModel create(ReactConsole console, ServerSession? server) =>
      TuningModel(console, server!);

  @override
  HeaderView header(BuildContext context, TuningModel model) {
    final int unsaved = model.unsaved;
    return HeaderView(
      title: reactorText(SharedText.pageTuningTitle),
      lead: _lead(context, model),
      stale: switch (model.tab) {
        TuningTab.features => model.features.stale,
        TuningTab.worlds => model.worlds.stale,
        TuningTab.config => _configStale(model),
      },
      readAt: switch (model.tab) {
        TuningTab.features => model.features.loads.readAt,
        TuningTab.worlds => model.worlds.worlds.readAt,
        TuningTab.config => model.config.readAt,
      },
      tabs: <HeaderTab>[
        for (final TuningTab tab in TuningTab.values)
          if (tab != TuningTab.config || model.offersConfig) _tab(tab),
      ],
      tab: model.tab.name,
      onTab: (String id) => model.show(TuningTab.values.byName(id)),
      controls: <Widget>[
        if (model.tab != TuningTab.worlds) _searchField(model),
        if (model.tab == TuningTab.features) _filter(model),
      ],
      menu: model.tab == TuningTab.features ? _presets(model) : null,
      saves: true,
      secondary: unsaved == 0
          ? null
          : HeaderAction(
              reactorText(OperateText.editsDiscard),
              onPressed: model.saving ? null : model.discard,
            ),
      primary: unsaved == 0
          ? null
          : HeaderAction(
              countedText(
                unsaved,
                OperateText.editsSaveOne,
                OperateText.editsSave,
              ),
              keys: 'Mod+S',
              busy: model.saving,
              reason: switch (model.maySave) {
                Refused(:final String reason) => reason,
                Allowed() => null,
              },
              onPressed: () => model.save().ignore(),
            ),
      more: model.tab == TuningTab.features ? _bulk(model) : const [],
      foldsBelow: 1240,
      tabsBelow: 920,
    );
  }

  static HeaderTab _tab(TuningTab tab) => HeaderTab(
    tab.name,
    reactorText(switch (tab) {
      TuningTab.features => SharedText.searchFeatures,
      TuningTab.worlds => OperateText.worldsTab,
      TuningTab.config => OperateText.configTab,
    }),
  );

  static StaleMark? _configStale(TuningModel model) =>
      switch ((model.config.error, model.config.readAt)) {
        (final Object error, final DateTime at) => StaleMark(
          readAt: at,
          error: error,
          retry: () => model.config.load().ignore(),
        ),
        _ => null,
      };

  static List<Widget> _lead(BuildContext context, TuningModel model) {
    switch (model.tab) {
      case TuningTab.features:
        final FeaturesModel features = model.features;
        if (features.run case final SwitchRun run) return _running(model, run);
        if (features.count == 0) return const <Widget>[];
        return <Widget>[
          LeadText(
            reactorText(OperateText.featuresOn, <String, Object?>{
              'on': features.on,
              'count': features.count,
            }),
          ),
          if (model.readOnly) _readOnly(context),
        ];
      case TuningTab.worlds:
        final int count = model.worlds.worlds.worlds.length;
        if (count == 0) return const <Widget>[];
        final Place metric = MetricsPlace(
          model.server.serverId,
          metric: WorldsModel.slowestSampler,
        );
        return <Widget>[
          LeadText(
            countedText(count, OperateText.worldsOne, OperateText.worldsCount),
          ),
          if (model.slowest case final double slowest)
            Button.link(
              label: reactorText(OperateText.worldsSlowest, <String, Object?>{
                'value': '${slowest.round()} ms',
              }),
              href: model.console.route.href(metric),
              onNavigate: (Uri _) => model.console.route.go(metric),
            ),
          if (model.readOnly) _readOnly(context),
        ];
      case TuningTab.config:
        return <Widget>[
          const LeadText('react.toml'),
          if (model.readOnly) _readOnly(context),
        ];
    }
  }

  static List<Widget> _running(TuningModel model, SwitchRun run) => <Widget>[
    LeadText(
      reactorText(
        run.back
            ? OperateText.switchesBack
            : run.on
            ? OperateText.switchesRunningOn
            : OperateText.switchesRunningOff,
        <String, Object?>{
          'done': run.done < run.rows.length ? run.done + 1 : run.done,
          'count': run.rows.length,
        },
      ),
    ),
    Button.outline(
      label: reactorText(OperateText.switchesStop),
      disabled: run.stopped,
      onPressed: model.features.stop,
    ),
  ];

  static Widget _readOnly(BuildContext context) {
    final Color muted = WorkColors.of(context).muted;
    return StyledBox(
      styles: <BoxStyle>[
        const BoxStyle(
          display: BoxDisplay.inlineFlex,
          align: BoxAlign.center,
          columnGap: Length.px(4),
          whiteSpace: WhiteSpace.nowrap,
        ),
        BoxStyle(color: muted),
      ],
      children: <Widget>[
        Icon.catalogue(ArcaneIcon.lock, size: IconSize.xs, tint: muted),
        TextRun(reactorText(OperateText.readOnly)),
      ],
    );
  }

  static Widget _searchField(TuningModel model) => StyledBox(
    styles: const <BoxStyle>[headerSearch],
    children: <Widget>[
      WorkSearch(
        id: 'tuning-search',
        label: reactorText(SharedText.frameSearch),
        clearLabel: reactorText(SharedText.frameClear),
        value: model.query,
        matches: model.tab == TuningTab.features
            ? model.features.shown.length
            : null,
        onChanged: model.search,
      ),
    ],
  );

  static Widget _filter(TuningModel model) => ArcaneSelect(
    id: 'tuning-kind',
    ariaLabel: reactorText(OperateText.featuresFilter),
    value: model.features.kind.name,
    onChanged: (String name) => model.filter(FeatureKind.named(name)),
    options: <ArcaneSelectOption>[
      for (final FeatureKind kind in FeatureKind.values)
        ArcaneSelectOption(
          value: kind.name,
          label: reactorText(switch (kind) {
            FeatureKind.all => OperateText.featuresAll,
            FeatureKind.features => OperateText.featuresOnly,
            FeatureKind.tweaks => OperateText.tweaksTitle,
            FeatureKind.governors => OperateText.governorsTitle,
            FeatureKind.on => SharedText.switchOn,
            FeatureKind.off => SharedText.switchOff,
            FeatureKind.changed => OperateText.featuresChanged,
          }),
        ),
    ],
  );

  static HeaderMenu _presets(TuningModel model) =>
      HeaderMenu(reactorText(OperateText.presetTitle), <ArcaneMenuItem>[
        for (final Preset preset in Preset.values)
          MenuItemAction(
            label: preset.words,
            onSelect: () => model.console.messages.layer.open(
              (void Function() close) =>
                  PresetDialog(model, preset, onClose: close),
            ),
          ),
      ], grant: model.mayPreset);

  /// Names how many it changes, because what shows depends on the filter.
  static List<ArcaneMenuItem> _bulk(TuningModel model) {
    final FeaturesModel features = model.features;
    final int shown = features.shown.length;
    return <ArcaneMenuItem>[
      for (final bool on in const <bool>[true, false])
        if (features.toSwitch(on: on).length case final int count)
          MenuItemAction(
            label: count == shown || count == 0
                ? reactorText(
                    on ? OperateText.bulkOn : OperateText.bulkOff,
                    <String, Object?>{'count': shown},
                  )
                : reactorText(
                    on ? OperateText.bulkOnSome : OperateText.bulkOffSome,
                    <String, Object?>{'count': count, 'all': shown},
                  ),
            description: switch (features.grant) {
              Refused(:final String reason) => reason,
              Allowed() => null,
            },
            disabled:
                count == 0 || features.run != null || features.grant is Refused,
            onSelect: () => features.switchShown(on: on),
          ),
    ];
  }

  @override
  Widget body(BuildContext context, TuningModel model) => Follow<TuningTab>(
    of: <Watchable>[model],
    pick: () => model.tab,
    builder: (BuildContext context, TuningTab tab) => WorkFade(
      show: tab,
      fills: true,
      child: switch (tab) {
        TuningTab.features => FeatureList(model),
        TuningTab.worlds => WorldLimits(model),
        TuningTab.config => ConfigSections(model),
      },
    ),
  );
}
