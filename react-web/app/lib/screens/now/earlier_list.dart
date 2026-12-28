import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';
import 'package:clock/clock.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/ages.dart';
import '../../model/incident_status.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart';
import '../../state/problem_desk.dart';
import '../../ui/ui.dart';
import 'now_model.dart';
import 'problem_list.dart';

/// What ended or was put aside, the latest first.
class EarlierList extends StatefulWidget {
  const EarlierList(this.model, {super.key});

  final NowModel model;

  @override
  State<EarlierList> createState() => _EarlierListState();
}

class _EarlierListState extends State<EarlierList> {
  static const int _first = 8;

  bool _all = false;

  NowModel get model => widget.model;

  static const BoxStyle _part = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
    padding: Insets.symmetric(
      vertical: Length.px(8),
      horizontal: Length.px(rowInset),
    ),
  );
  static const BoxStyle _more = BoxStyle(
    display: BoxDisplay.flex,
    padding: Insets.only(top: Length.px(4), left: Length.px(8)),
  );

  /// Null where the incidents say nothing at all.
  Object? _failure() => switch (model.incidents) {
    final Polled<IncidentStatus> all when !all.hasValue => all.error,
    _ => null,
  };

  @override
  Widget build(BuildContext context) => Follow<(Object?, String)?>(
    of: <Watchable>[model, ?model.incidents],
    pick: () => !model.ready
        ? null
        : (
            _failure(),
            <String>[
              model.picked?.id ?? '',
              for (final Problem problem in model.earlier)
                '${problem.id} ${problem.title}',
            ].join('\n'),
          ),
    builder: (BuildContext context, (Object?, String)? now) {
      final List<Problem> earlier = model.earlier;
      if (now == null || earlier.isEmpty && now.$1 == null) return nothing;
      final int more = _all ? 0 : earlier.length - _first;
      return StyledBox(
        styles: const <BoxStyle>[_part],
        children: <Widget>[
          WorkHeading(
            reactorText(WatchText.nowEarlier),
            actions: <Widget>[
              if (earlier.isNotEmpty) WorkCount(earlier.length),
            ],
          ),
          if (earlier.isNotEmpty) _table(more > 0 ? _first : earlier.length),
          if (more > 0)
            StyledBox(
              styles: const <BoxStyle>[_more],
              children: <Widget>[
                Button.ghost(
                  label: reactorText(WatchText.nowShowMore, <String, Object?>{
                    'count': more,
                  }),
                  onPressed: () => setState(() => _all = true),
                ),
              ],
            ),
          if (now.$1 case final Object error)
            FailedArea(
              title: reactorText(WatchText.nowIncidentsFailed),
              error: error,
              retry: model.incidents!.now,
            ),
        ],
      );
    },
  );

  Widget _table(int count) => WorkTable<String>(
    id: 'earlier',
    label: reactorText(WatchText.nowEarlier),
    columns: <TableColumn<String>>[
      TableColumn<String>(
        'problem',
        reactorText(WatchText.nowProblem),
        text: (String id) => model.byId(id)?.title ?? '',
        cell: (String id) => ProblemName(
          model.byId(id),
          // An acknowledged alert is still there, an ended incident is not.
          marked: model.byId(id)?.endedAt == null,
        ),
        width: 170,
        share: 1.4,
        marked: true,
      ),
      TableColumn<String>(
        'state',
        reactorText(SharedText.commonState),
        text: (String id) => switch (model.byId(id)) {
          final Problem problem => model.outcomeOf(problem),
          null => '',
        },
        width: 130,
        share: 1,
        priority: 2,
      ),
      TableColumn<String>(
        'age',
        reactorText(WatchText.nowAge),
        text: (String id) => switch (model.byId(id)) {
          final Problem problem => ageText(
            problem.endedAt ?? problem.since.at,
            clock.now(),
          ),
          null => '',
        },
        cell: (String id) => switch (model.byId(id)) {
          final Problem problem => AgeText(problem.endedAt ?? problem.since.at),
          null => nothing,
        },
        width: 88,
        priority: 1,
      ),
    ],
    rows: <String>[
      for (final Problem problem in model.earlier.take(count)) problem.id,
    ],
    keyOf: (String id) => id,
    active: model.picked?.id,
    onOpen: model.pick,
    follows: (String _) => <Watchable>[model, model.console.ages],
  );
}
