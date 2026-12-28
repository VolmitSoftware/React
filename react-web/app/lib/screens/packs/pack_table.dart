import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/frame_state.dart';
import '../../frame/go_to.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/plugin_api_pack.dart';
import '../../routes/place.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'pack_metrics.dart';
import 'pack_words.dart';
import 'packs_model.dart';

/// Every pack in the folder of the server, those with a problem first.
class PackTable extends StatelessWidget {
  const PackTable(this.model, {super.key});

  final PacksModel model;

  @override
  Widget build(BuildContext context) => Follow<bool>(
    of: <Watchable>[model],
    pick: () => model.refused,
    builder: (BuildContext context, bool refused) => refused
        ? NotAllowed(reactorText(OperateText.packsNeedRole))
        : LoadArea(
            source: model.packs,
            loading: reactorText(OperateText.pluginApiLoading),
            failed: reactorText(OperateText.pluginApiLoadFailed),
            isEmpty: () => model.rows.isEmpty,
            empty: (BuildContext _) => WorkEmpty(
              title: reactorText(OperateText.pluginApiNone),
              actions: <Widget>[
                Button.outline(
                  label: reactorText(OperateText.pluginApiNew),
                  onPressed: model.openNew,
                ),
              ],
            ),
            builder: (BuildContext context) => PlaceScroll(
              id: 'pack-list',
              child: Follow<Object?>(
                of: <Watchable>[
                  model,
                  model.server.drafts,
                  model.console.preferences,
                  model.console.frame,
                ],
                pick: () => (
                  model.version,
                  model.server.drafts.count,
                  model.console.preferences.advanced,
                  model.grant is Allowed,
                  model.console.frame.fit == FrameFit.phone,
                ),
                builder: (BuildContext context, Object? _) =>
                    _table(context, model.console.preferences.advanced),
              ),
            ),
          ),
  );

  Widget _table(BuildContext context, bool advanced) => WorkTable<PackRow>(
    id: 'packs',
    label: reactorText(SharedText.pagePluginsApiPacks),
    rows: model.rows,
    keyOf: (PackRow row) => row.key,
    hrefOf: (PackRow row) => switch (row.pack) {
      final PluginApiPack pack => model.console.route.href(_placeOf(pack)),
      null => null,
    },
    onOpen: (PackRow row) {
      if (row.pack case final PluginApiPack pack) {
        openPlace(model.console, _placeOf(pack));
      }
    },
    noteOf: (PackRow row) => switch (row.pack) {
      final PluginApiPack pack => packNote(pack),
      null => serverReason(row.error!.message),
    },
    expanded: advanced
        ? (PackRow row) =>
              row.pack?.metrics.isNotEmpty ?? false ? model.isOpen(row) : null
        : null,
    onExpand: model.setOpen,
    under: (PackRow row) => switch (row.pack) {
      final PluginApiPack pack when advanced && model.isOpen(row) =>
        PackMetrics(pack),
      _ => null,
    },
    tools: (PackRow row) => <RowTool>[
      if (row.pack case final PluginApiPack pack)
        RowTool(
          reactorText(OperateText.pluginApiDelete),
          icon: ArcaneIcon.trash2,
          danger: true,
          more: true,
          reason: switch (model.grant) {
            Refused(:final String reason) => reason,
            Allowed() => null,
          },
          onPressed: () => model.delete(pack).ignore(),
        ),
    ],
    columns: <TableColumn<PackRow>>[
      TableColumn<PackRow>(
        'name',
        reactorText(OperateText.pluginApiColumnPack),
        text: (PackRow row) => row.name,
        cell: (PackRow row) => _Name(
          row,
          unsaved: row.pack != null && model.server.drafts.has(row.pack!.id),
        ),
        marked: true,
        width: 220,
        share: 3,
      ),
      // A phone has room for the name alone.
      if (model.console.frame.fit != FrameFit.phone)
        TableColumn<PackRow>(
          'id',
          reactorText(OperateText.pluginId),
          text: (PackRow row) => row.pack?.id ?? '',
          priority: 5,
          width: 200,
          share: 3,
        ),
      TableColumn<PackRow>(
        'target',
        reactorText(OperateText.pluginApiTarget),
        text: (PackRow row) => row.pack?.targetPlugin ?? '',
        priority: 3,
        width: 130,
      ),
      TableColumn<PackRow>(
        'version',
        reactorText(OperateText.ownersVersion),
        text: (PackRow row) => switch (row.pack) {
          final PluginApiPack pack => pack.version,
          null => '',
        },
        priority: 4,
        width: 80,
      ),
      TableColumn<PackRow>(
        'state',
        reactorText(SharedText.commonState),
        text: (PackRow row) => packStateText(row.state),
        cell: _State.new,
        priority: 1,
        width: 140,
      ),
      TableColumn<PackRow>(
        'metrics',
        reactorText(SharedText.metricsTitle),
        text: (PackRow row) => switch (row.pack) {
          final PluginApiPack pack => packMetricsText(pack),
          null => '',
        },
        priority: 2,
        width: 80,
        end: true,
      ),
    ],
  );

  PacksPlace _placeOf(PluginApiPack pack) =>
      PacksPlace(model.server.serverId, pack: pack.id);
}

class _Name extends StatelessWidget {
  const _Name(this.row, {required this.unsaved});

  final PackRow row;
  final bool unsaved;

  static const BoxStyle _small = BoxStyle(fontSize: Length.rem(.75), shrink: 0);

  Widget _mark() {
    final WorkTone tone = packTone(row.state);
    return WorkMark(
      packStateText(row.state),
      tone: tone,
      icon: switch (tone) {
        WorkTone.problem => ArcaneIcon.octagonAlert,
        WorkTone.warning => ArcaneIcon.triangleAlert,
        WorkTone.success => ArcaneIcon.circleCheck,
        _ => ArcaneIcon.circleMinus,
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[markedLine],
      children: <Widget>[
        _mark(),
        StyledBox.text(row.name, styles: const <BoxStyle>[oneLine]),
        if (row.pack?.trusted ?? false)
          StyledBox.text(
            reactorText(OperateText.pluginApiTrusted),
            styles: <BoxStyle>[
              _small,
              BoxStyle(color: c.muted),
            ],
          ),
        if (unsaved)
          StyledBox.text(
            reactorText(OperateText.packUnsaved),
            styles: <BoxStyle>[
              _small,
              BoxStyle(color: c.link),
            ],
          ),
      ],
    );
  }
}

class _State extends StatelessWidget {
  const _State(this.row);

  final PackRow row;

  @override
  Widget build(BuildContext context) {
    final WorkTone tone = packTone(row.state);
    return StyledBox.text(
      packStateText(row.state),
      styles: <BoxStyle>[
        oneLine,
        if (isTrouble(tone))
          BoxStyle(color: WorkColors.of(context).inkOf(tone)),
      ],
    );
  }
}
