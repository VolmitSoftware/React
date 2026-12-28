import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/frame_state.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/owner_cost_text.dart';
import '../../model/owner_info.dart';
import '../../model/reading.dart';
import '../../plot/share_bar.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'plugin_costs.dart';
import 'plugins_model.dart';

/// Every plugin with its cost, the costliest first.
class PluginTable extends StatelessWidget {
  const PluginTable(this.model, {super.key});

  final PluginsModel model;

  static const String tableId = 'plugins';

  @override
  Widget build(BuildContext context) => Follow<bool>(
    of: <Watchable>[model.server.identity],
    pick: () => model.modded,
    builder: (BuildContext context, bool modded) => LoadArea(
      source: model.server.owners,
      loading: reactorText(OperateText.pluginsLoading),
      failed: model.failedText,
      isEmpty: () => model.all.isEmpty,
      empty: (BuildContext _) => WorkEmpty(
        title: reactorText(
          modded ? OperateText.ownersNoneMods : OperateText.ownersNonePlugins,
        ),
      ),
      builder: (BuildContext context) => PlaceScroll(
        id: 'plugin-list',
        child: StyledBox(
          children: <Widget>[
            Follow<bool>(
              of: <Watchable>[model.console.frame],
              pick: () => model.console.frame.fit == FrameFit.phone,
              builder: (BuildContext context, bool phone) => StyledBox(
                children: <Widget>[
                  if (!phone) KindLegend(model.costs),
                  Follow<Object?>(
                    of: <Watchable>[model, model.costs],
                    // The rows follow their own values.
                    pick: () => (
                      model.server.owners.stamp,
                      model.query,
                      model.sort,
                      model.picked,
                      model.costs.known,
                    ),
                    builder: (BuildContext context, Object? _) =>
                        _table(context, modded, phone),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    ),
  );

  Widget _table(BuildContext context, bool modded, bool phone) =>
      WorkTable<OwnerInfo>(
        id: tableId,
        label: reactorText(
          modded ? SharedText.pageModsTitle : SharedText.pagePluginsTitle,
        ),
        columns: _columns(context, modded, phone),
        rows: model.rows,
        keyOf: (OwnerInfo owner) => owner.id,
        active: model.picked,
        hrefOf: (OwnerInfo owner) => model.console.route.href(
          PluginsPlace(model.server.serverId, owner: owner.id),
        ),
        onOpen: model.pick,
        sort: model.sort,
        onSort: model.sortBy,
        arrangedBy: model.query,
        follows: (OwnerInfo _) => <Watchable>[model.costs],
        empty: NoneFound(
          model.query,
          searchId: 'plugin-search',
          clear: () => model.search(''),
        ),
      );

  List<TableColumn<OwnerInfo>> _columns(
    BuildContext context,
    bool modded,
    bool phone,
  ) {
    final PluginCosts costs = model.costs;
    final String tip = reactorText(
      costs.known || costs.measuring
          ? OperateText.pluginsCostTip
          : OperateText.pluginsNoCost,
    );
    return <TableColumn<OwnerInfo>>[
      TableColumn<OwnerInfo>(
        'name',
        reactorText(modded ? OperateText.ownersMod : OperateText.ownersPlugin),
        text: (OwnerInfo owner) => inOneLine(<String>[
          owner.name,
          if (!owner.enabled) stateText(owner),
        ]),
        cell: _Name.new,
        order: (OwnerInfo owner) => owner.name.toLowerCase(),
        width: 150,
        share: 2,
      ),
      TableColumn<OwnerInfo>(
        'version',
        reactorText(OperateText.ownersVersion),
        text: (OwnerInfo owner) => owner.version,
        order: (OwnerInfo owner) => owner.version,
        priority: 3,
        width: 110,
      ),
      TableColumn<OwnerInfo>(
        'cost',
        reactorText(OperateText.ownersCost),
        text: (OwnerInfo owner) => costText(model, owner),
        look: (OwnerInfo _) => costs.known,
        order: (OwnerInfo owner) => costs.of(owner)?.msPerSecond,
        priority: 1,
        width: 116,
        end: true,
        tip: tip,
      ),
      if (!phone)
        TableColumn<OwnerInfo>(
          'share',
          reactorText(OperateText.ownersCostShare),
          text: (OwnerInfo owner) => shareText(model, owner),
          look: (OwnerInfo owner) =>
              costs.partsOf(owner).map((SharePart part) => part.share).join(),
          cell: (OwnerInfo owner) => _Share(model, owner),
          order: (OwnerInfo owner) => costs.of(owner)?.share,
          priority: 2,
          width: 170,
          share: 2,
          tip: tip,
        ),
    ];
  }

  static String stateText(OwnerInfo owner) => reactorText(
    owner.enabled ? OperateText.pluginEnabled : SharedText.commonDisabled,
  );

  /// "1.23 ms/s", "In Essentials" where that is counted, or "--".
  static String costText(PluginsModel model, OwnerInfo owner) =>
      switch (model.withinOf(owner)) {
        final String other => reactorText(
          OperateText.ownersIncludedIn,
          <String, Object?>{'owner': other},
        ),
        null => switch (model.costs.known ? model.costs.of(owner) : null) {
          final PluginCost cost => ownerCostText(cost.msPerSecond),
          null => '--',
        },
      };

  static String shareText(PluginsModel model, OwnerInfo owner) =>
      switch (model.costs.known ? model.costs.of(owner) : null) {
        final PluginCost cost => ownerShareText(cost.share),
        null => '',
      };
}

/// The name, the id when that is another word, and that it is off.
class _Name extends StatelessWidget {
  const _Name(this.owner);

  final OwnerInfo owner;

  static const BoxStyle _names = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.baseline,
    columnGap: Length.px(8),
    minWidth: Length.zero,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[_names],
    children: <Widget>[
      StyledBox.text(owner.name, styles: const <BoxStyle>[oneLine]),
      if (owner.id.toLowerCase() != owner.name.toLowerCase())
        StyledBox.text(
          owner.id,
          styles: <BoxStyle>[
            oneLine,
            BoxStyle(
              color: WorkColors.of(context).muted,
              fontSize: const Length.px(12),
              shrink: 4,
            ),
          ],
        ),
      if (!owner.enabled)
        StyledBox.text(
          PluginTable.stateText(owner),
          styles: <BoxStyle>[
            const BoxStyle(shrink: 0),
            BoxStyle(color: WorkColors.of(context).warning),
          ],
        ),
    ],
  );
}

class _Share extends StatelessWidget {
  const _Share(this.model, this.owner);

  final PluginsModel model;
  final OwnerInfo owner;

  static const BoxStyle _cell = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(10),
    grow: 1,
    minWidth: Length.zero,
  );
  static const BoxStyle _number = BoxStyle(
    width: Length.px(48),
    shrink: 0,
    textAlign: TextAlign.end,
    tabularFigures: true,
  );
  static const BoxStyle _bar = BoxStyle(grow: 1, minWidth: Length.zero);

  @override
  Widget build(BuildContext context) {
    final String text = PluginTable.shareText(model, owner);
    if (text.isEmpty) {
      return model.withinOf(owner) == null
          ? const ValueText(Reading.none)
          : nothing;
    }
    return StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[_cell],
      children: <Widget>[
        StyledBox(
          tag: BoxTag.span,
          styles: const <BoxStyle>[_number],
          children: <Widget>[StyledBox.text(text, reading: BoxReading.ofText)],
        ),
        StyledBox(
          styles: const <BoxStyle>[_bar],
          children: <Widget>[ShareBar(model.costs.partsOf(owner), height: 10)],
        ),
      ],
    );
  }
}

/// Which colour is which kind of work.
class KindLegend extends StatelessWidget {
  const KindLegend(this.costs, {super.key});

  final PluginCosts costs;

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    columnGap: Length.px(16),
    rowGap: Length.px(4),
    align: BoxAlign.center,
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(horizontal: Length.px(8)),
  );
  static const BoxStyle _kind = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(6),
  );

  @override
  Widget build(BuildContext context) => Follow<String>(
    of: <Watchable>[costs],
    pick: () => costs.known && costs.split
        ? costs.legend.map((KindColor each) => each.label).join('\n')
        : '',
    // The rows under it stay where they are once the first costs arrive.
    builder: (BuildContext context, String now) => now.isEmpty
        ? StyledBox(styles: <BoxStyle>[if (costs.measuring) _line])
        : StyledBox(
            semantics: BoxSemantics(
              role: BoxRole.list,
              label: reactorText(OperateText.ownersCostByKind),
            ),
            styles: <BoxStyle>[
              _line,
              BoxStyle(color: WorkColors.of(context).muted),
            ],
            children: <Widget>[
              for (final KindColor kind in costs.legend)
                StyledBox(
                  semantics: const BoxSemantics(role: BoxRole.listItem),
                  styles: const <BoxStyle>[_kind],
                  children: <Widget>[
                    SeriesSwatch(kind.color),
                    TextRun(kind.label),
                  ],
                ),
            ],
          ),
  );
}
