import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/owner_cost_text.dart';
import '../../model/metric_catalog.dart';
import '../../model/owner_info.dart';
import '../../plot/share_bar.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../state/owners_controller.dart';
import '../../ui/ui.dart';
import 'plugin_table.dart';
import 'plugins_model.dart';

/// What one plugin costs and where its metrics are.
class PluginDetails extends StatelessWidget {
  const PluginDetails(this.model, this.ownerId, {super.key});

  final PluginsModel model;
  final String ownerId;

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    minWidth: Length.zero,
  );

  @override
  Widget build(BuildContext context) {
    final OwnersController owners = model.server.owners;
    return LoadArea(
      source: owners,
      loading: reactorText(OperateText.pluginsLoading),
      failed: model.failedText,
      builder: (BuildContext context) => Follow<OwnerInfo?>(
        of: <Watchable>[owners],
        pick: () => model.ownerOf(ownerId),
        builder: (BuildContext context, OwnerInfo? owner) => owner == null
            ? WorkEmpty(
                title: reactorText(
                  model.modded
                      ? OperateText.modUnknown
                      : OperateText.pluginUnknown,
                  <String, Object?>{'name': ownerId},
                ),
              )
            : StyledBox(
                styles: const <BoxStyle>[_column],
                children: <Widget>[
                  _Cost(model, owner),
                  _facts(owner),
                  _Links(model, owner),
                ],
              ),
      ),
    );
  }

  /// What the row beside the dock shows already is not said again.
  Widget _facts(OwnerInfo owner) => Follow<bool>(
    of: <Watchable>[model.console.frame],
    pick: () => model.console.frame.fit == FrameFit.wide,
    builder: (BuildContext context, bool beside) => beside
        ? nothing
        : DockPart(
            reactorText(OperateText.pluginFacts),
            rows: <Widget>[
              FactRow(reactorText(OperateText.pluginId), owner.id),
              if (owner.version.isNotEmpty)
                FactRow(reactorText(OperateText.ownersVersion), owner.version),
              FactRow(
                reactorText(SharedText.commonState),
                PluginTable.stateText(owner),
              ),
            ],
          ),
  );
}

class _Cost extends StatelessWidget {
  const _Cost(this.model, this.owner);

  final PluginsModel model;
  final OwnerInfo owner;

  @override
  Widget build(BuildContext context) => Follow<(String, String, String, bool)>(
    of: <Watchable>[model.costs, model.console.frame],
    pick: () => (
      PluginTable.costText(model, owner),
      PluginTable.shareText(model, owner),
      _kinds.map(((String, double) kind) => '${kind.$1} ${kind.$2}').join(),
      model.console.frame.fit == FrameFit.wide,
    ),
    builder: (BuildContext context, (String, String, String, bool) now) {
      final (String cost, String share, String _, bool beside) = now;
      final bool within = model.withinOf(owner) != null;
      final List<(String, double)> kinds = _kinds;
      final double whole = model.costs.of(owner)?.msPerSecond ?? 0;
      return StyledBox(
        children: <Widget>[
          if (within || !beside)
            StyledBox(
              styles: const <BoxStyle>[dockFacts],
              children: <Widget>[
                if (within)
                  DockLink(
                    cost,
                    href: model.console.route.href(
                      PluginsPlace(
                        model.server.serverId,
                        owner: owner.includedIn,
                      ),
                    ),
                  )
                else
                  LeadText(
                    inOneLine(<String>[cost, if (share.isNotEmpty) share]),
                  ),
              ],
            ),
          if (kinds.isNotEmpty)
            DockPart(
              reactorText(OperateText.ownersCostByKind),
              rows: <Widget>[
                for (final (String kind, double value) in kinds)
                  _Kind(
                    model.costs.labelOf(kind),
                    color: model.costs.colorOf(kind),
                    value: value,
                    share: whole > 0 ? value / whole : 0,
                    key: ValueKey<String>(kind),
                  ),
              ],
            ),
        ],
      );
    },
  );

  /// What it spends its time on, the most first.
  List<(String, double)> get _kinds => <(String, double)>[
    for (final MapEntry<String, double> kind
        in model.costs.of(owner)?.kinds.entries ??
            const <MapEntry<String, double>>[])
      (kind.key, kind.value),
  ]..sort(((String, double) a, (String, double) b) => b.$2.compareTo(a.$2));
}

class _Kind extends StatelessWidget {
  const _Kind(
    this.label, {
    required this.color,
    required this.value,
    required this.share,
    super.key,
  });

  final String label;
  final int color;
  final double value;
  final double share;

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(vertical: Length.px(3), horizontal: Length.px(8)),
  );
  static const BoxStyle _bar = BoxStyle(width: Length.px(72), shrink: 0);
  static const BoxStyle _value = BoxStyle(
    width: Length.px(76),
    shrink: 0,
    textAlign: TextAlign.end,
    tabularFigures: true,
    whiteSpace: WhiteSpace.nowrap,
  );
  static final BoxStyle _name = const BoxStyle(grow: 1).under(oneLine);

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_row],
    children: <Widget>[
      SeriesSwatch(color),
      StyledBox.text(label, title: label, styles: <BoxStyle>[_name]),
      StyledBox(
        styles: const <BoxStyle>[_bar],
        children: <Widget>[
          ShareBar(<SharePart>[
            SharePart(id: label, label: label, share: share, color: color),
          ], height: 6),
        ],
      ),
      StyledBox(
        styles: const <BoxStyle>[_value],
        children: <Widget>[
          StyledBox.text(ownerCostText(value), reading: BoxReading.ofText),
        ],
      ),
    ],
  );
}

/// The places that say more about the plugin.
class _Links extends StatelessWidget {
  const _Links(this.model, this.owner);

  final PluginsModel model;
  final OwnerInfo owner;

  static const BoxStyle _links = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    padding: Insets.only(top: Length.px(10)),
  );

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = model.console;
    final String server = model.server.serverId;
    return Follow<(int, String?)>(
      of: <Watchable>[console.live.watch(server), model],
      pick: () {
        final List<String> metrics = model.metricsOf(owner);
        return (metrics.length, metrics.firstOrNull);
      },
      builder: (BuildContext context, (int, String?) metrics) => StyledBox(
        styles: const <BoxStyle>[_links],
        children: <Widget>[
          if (metrics.$2 case final String first)
            DockLink(
              reactorText(OperateText.pluginMetrics, <String, Object?>{
                'name': owner.name,
                'count': metrics.$1,
              }),
              href: console.route.href(
                MetricsPlace(server, group: MetricGroup.plugins, metric: first),
              ),
            ),
          DockLink(
            reactorText(OperateText.pluginProfiler),
            href: console.route.href(ProfilerPlace(server, owner: owner.id)),
          ),
        ],
      ),
    );
  }
}
