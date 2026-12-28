import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';
import 'package:clock/clock.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/watch_text.dart';
import '../../state/notifier.dart';
import '../../state/problem_desk.dart';
import '../../ui/ui.dart';
import 'now_model.dart';

/// What is wrong now. A row shows what to do about it in the dock.
class ProblemList extends StatelessWidget {
  const ProblemList(this.model, {super.key});

  static const String tableId = 'problems';

  final NowModel model;

  static const BoxStyle _part = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
    padding: Insets.symmetric(
      vertical: Length.px(8),
      horizontal: Length.px(rowInset),
    ),
  );

  /// As a row, so that nothing moves when the first problem comes.
  static const BoxStyle _none = BoxStyle(
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(horizontal: Length.px(8)),
    display: BoxDisplay.flex,
    align: BoxAlign.center,
  );

  /// The ids of the open problems and the one that is picked.
  String _shown() => <String>[
    model.picked?.id ?? '',
    '${model.ready}',
    for (final Problem problem in model.problems)
      '${problem.id} ${problem.alert != null}',
  ].join('\n');

  @override
  Widget build(BuildContext context) => Follow<String>(
    of: <Watchable>[model],
    pick: _shown,
    builder: (BuildContext context, String _) {
      if (model.ready ? model.takeFocus() : null case final String id) {
        final PageWindow window = PageWindow.of(context);
        window.afterBuild(() => window.focus('$tableId-$id'));
      }
      final List<Problem> open = model.ready
          ? model.problems
          : const <Problem>[];
      return StyledBox(
        styles: const <BoxStyle>[_part],
        children: <Widget>[
          WorkHeading(
            reactorText(WatchText.nowProblems),
            actions: <Widget>[
              if (open.isNotEmpty)
                WorkCount(open.length, tone: open.first.tone),
            ],
          ),
          WorkTable<String>(
            id: tableId,
            label: reactorText(WatchText.nowProblems),
            columns: _columns,
            rows: <String>[for (final Problem problem in open) problem.id],
            keyOf: (String id) => id,
            active: model.picked?.id,
            onOpen: model.pick,
            tools: _tools,
            onKey: _onKey,
            follows: (String _) => <Watchable>[
              model,
              model.live,
              model.console.alerts,
              model.console.ages,
            ],
            empty: StyledBox.text(
              model.ready ? reactorText(WatchText.nowNoProblems) : '',
              tag: BoxTag.p,
              styles: <BoxStyle>[
                _none,
                BoxStyle(color: WorkColors.of(context).muted),
              ],
            ),
          ),
        ],
      );
    },
  );

  List<TableColumn<String>> get _columns => <TableColumn<String>>[
    TableColumn<String>(
      'problem',
      reactorText(WatchText.nowProblem),
      text: (String id) => model.byId(id)?.title ?? '',
      look: (String id) => model.byId(id)?.tone,
      cell: (String id) => ProblemName(model.byId(id)),
      width: 170,
      share: 1.4,
      marked: true,
    ),
    TableColumn<String>(
      'value',
      reactorText(WatchText.nowValue),
      text: (String id) => switch (model.byId(id)) {
        final Problem problem => model.valueOf(problem),
        null => '',
      },
      width: 130,
      share: 1,
      priority: 2,
    ),
    TableColumn<String>(
      'since',
      reactorText(WatchText.nowSince),
      text: (String id) => model.byId(id)?.since.text(clock.now()) ?? '',
      cell: (String id) => switch (model.byId(id)) {
        final Problem problem => AgeText.since(problem.since),
        null => nothing,
      },
      width: 88,
      priority: 1,
    ),
  ];

  List<RowTool> _tools(String id) => <RowTool>[
    if (model.byId(id)?.alert != null)
      RowTool(
        reactorText(WatchText.nowAcknowledge),
        icon: ArcaneIcon.check,
        onPressed: () => model.acknowledge(model.byId(id)),
      ),
  ];

  bool _onKey(KeyPress press, String id) {
    if (press.character != 'a' || press.alt || press.control || press.meta) {
      return false;
    }
    model.acknowledge(model.byId(id));
    return true;
  }
}

/// The mark and the title of a problem.
class ProblemName extends StatelessWidget {
  const ProblemName(this.problem, {this.marked = true, super.key});

  final Problem? problem;

  /// Whether it is still as bad as its mark says. Without the mark its place
  /// stays.
  final bool marked;

  static const BoxStyle _over = BoxStyle(width: Length.px(16), shrink: 0);

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[
      BoxStyle(
        display: BoxDisplay.flex,
        align: BoxAlign.center,
        columnGap: Length.px(8),
        minWidth: Length.zero,
      ),
    ],
    children: <Widget>[
      if (problem case final Problem problem when marked)
        SeverityMark(problem.tone)
      else
        const StyledBox(tag: BoxTag.span, styles: <BoxStyle>[_over]),
      StyledBox.text(problem?.title ?? '', styles: const <BoxStyle>[oneLine]),
    ],
  );
}
