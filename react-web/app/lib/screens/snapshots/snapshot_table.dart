import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/snapshot.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'snapshot_words.dart';
import 'snapshots_model.dart';

typedef _Now = (
  bool offered,
  List<SnapshotMeta>? rows,
  Object? error,
  Set<String> exporting,
  String? refusal,
  TableSort,
  FrameFit fit,
);

class SnapshotTable extends StatelessWidget {
  const SnapshotTable(this.model, {super.key});

  final SnapshotsModel model;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<_Now>(
      of: <Watchable>[model, ...model.watches, console.frame],
      pick: () {
        final List<SnapshotMeta>? rows = model.rows;
        return (
          model.offered,
          rows,
          rows == null ? model.list?.error : null,
          model.desk.exporting,
          model.desk.refusal,
          model.sort,
          console.frame.fit,
        );
      },
      builder: (BuildContext context, _Now now) => switch (now) {
        (false, _, _, _, _, _, _) => WorkEmpty(
          title: reactorText(CodeText.snapshotsUnsupported),
        ),
        (_, null, final Object error, _, _, _, _) => FailedArea(
          title: reactorText(CodeText.snapshotsLoadFailed),
          error: error,
          retry: model.list!.now,
        ),
        (_, null, _, _, _, _, _) => WorkLoading(
          reactorText(CodeText.snapshotsLoading),
        ),
        (_, final List<SnapshotMeta> rows, _, _, _, _, _) when rows.isEmpty =>
          WorkEmpty(
            title: reactorText(CodeText.snapshotsNone),
            reason: now.$5 == null
                ? reactorText(CodeText.snapshotsSaveOne)
                : null,
          ),
        (_, final List<SnapshotMeta> rows, _, _, _, _, _) => PlaceScroll(
          id: 'snapshots-scroll',
          child: _table(context, rows, now),
        ),
      },
    );
  }

  Widget _table(BuildContext context, List<SnapshotMeta> rows, _Now now) =>
      WorkTable<SnapshotMeta>(
        id: 'snapshots',
        label: reactorText(CodeText.profilerSnapshots),
        columns: _columns(),
        rows: rows,
        keyOf: (SnapshotMeta row) => row.id,
        hrefOf: (SnapshotMeta row) =>
            model.console.route.href(model.placeOf(row)),
        onOpen: model.show,
        sort: now.$6,
        onSort: (TableSort sort) => model.sort = sort,
        arrangedBy: model.kind,
        tools: (SnapshotMeta row) => <RowTool>[
          RowTool(
            reactorText(CodeText.snapshotExport),
            icon: now.$7 == FrameFit.wide ? null : ArcaneIcon.download,
            busy: now.$4.contains(row.id),
            onPressed: () => model.desk.export(row).ignore(),
          ),
          RowTool(
            reactorText(CodeText.snapshotDelete),
            icon: ArcaneIcon.trash2,
            more: true,
            danger: true,
            reason: now.$5,
            onPressed: () => model.delete(row).ignore(),
          ),
        ],
      );

  static List<TableColumn<SnapshotMeta>> _columns() =>
      <TableColumn<SnapshotMeta>>[
        TableColumn<SnapshotMeta>(
          'name',
          reactorText(CodeText.snapshotLabel),
          text: nameOf,
          cell: (SnapshotMeta row) => _Name(row),
          look: (SnapshotMeta row) => row.kind,
          order: (SnapshotMeta row) => nameOf(row).toLowerCase(),
          width: 150,
          share: 2,
        ),
        TableColumn<SnapshotMeta>(
          'taken',
          reactorText(CodeText.snapshotTakenAt),
          text: (SnapshotMeta row) => takenText(row.createdAt),
          order: (SnapshotMeta row) => row.createdAt,
          priority: 1,
          width: 124,
        ),
        TableColumn<SnapshotMeta>(
          'summary',
          reactorText(CodeText.snapshotSummary),
          text: (SnapshotMeta row) => row.summary,
          order: (SnapshotMeta row) => row.summary.toLowerCase(),
          priority: 3,
          width: 180,
          share: 3,
        ),
        TableColumn<SnapshotMeta>(
          'size',
          reactorText(CodeText.snapshotSize),
          text: (SnapshotMeta row) => snapshotSizeText(row.bytes),
          order: (SnapshotMeta row) => row.bytes,
          priority: 2,
          width: 80,
          end: true,
        ),
      ];
}

/// The mark of the kind and the name.
class _Name extends StatelessWidget {
  const _Name(this.meta);

  final SnapshotMeta meta;

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minWidth: Length.zero,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[_line],
    children: <Widget>[
      if (switch (meta.kind) {
            SnapshotKind.profile => ArcaneIcon.flame,
            SnapshotKind.heatmap => ArcaneIcon.map,
            null => null,
          }
          case final IconData icon)
        Icon.catalogue(
          icon,
          size: IconSize.sm,
          tint: WorkColors.of(context).muted,
        ),
      StyledBox.text(nameOf(meta), styles: const <BoxStyle>[oneLine]),
    ],
  );
}
