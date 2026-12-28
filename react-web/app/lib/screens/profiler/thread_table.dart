import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/profiler.dart';
import '../../model/units.dart';
import '../../ui/ui.dart';
import 'profile_parts.dart';
import 'profile_source.dart';

/// The threads that were sampled.
class ThreadTable extends StatefulWidget {
  const ThreadTable(this.source, {super.key});

  final ProfileSource source;

  @override
  State<ThreadTable> createState() => _ThreadTableState();
}

class _ThreadTableState extends State<ThreadTable> {
  TableSort _sort = const TableSort('share', descending: true);

  @override
  Widget build(BuildContext context) => Follow<List<ProfilerThread>?>(
    of: <ProfileSource>[widget.source],
    pick: () => widget.source.profile?.threads,
    builder: (BuildContext context, List<ProfilerThread>? threads) {
      final List<ProfilerThread> rows = threads ?? const <ProfilerThread>[];
      return StyledBox(
        styles: const <BoxStyle>[profileColumn],
        children: <Widget>[
          ProfileBar(widget.source),
          PlaceScroll(
            id: 'profile-threads-scroll',
            child: WorkTable<ProfilerThread>(
              id: 'profile-threads',
              label: reactorText(CodeText.profilerThreads),
              columns: _columns(
                states: rows.any((ProfilerThread row) => row.state.isNotEmpty),
              ),
              rows: rows,
              keyOf: (ProfilerThread row) => row.name,
              sort: _sort,
              onSort: (TableSort sort) => setState(() => _sort = sort),
              empty: WorkEmpty(title: reactorText(CodeText.profilerNoSamples)),
            ),
          ),
        ],
      );
    },
  );

  static List<TableColumn<ProfilerThread>> _columns({required bool states}) =>
      <TableColumn<ProfilerThread>>[
        TableColumn<ProfilerThread>(
          'thread',
          reactorText(CodeText.profilerThread),
          text: (ProfilerThread row) => row.name,
          order: (ProfilerThread row) => row.name.toLowerCase(),
          width: 180,
          share: 3,
        ),
        if (states)
          TableColumn<ProfilerThread>(
            'state',
            reactorText(CodeText.profilerThreadState),
            text: (ProfilerThread row) => row.state,
            order: (ProfilerThread row) => row.state,
            priority: 3,
            width: 130,
          ),
        TableColumn<ProfilerThread>(
          'share',
          reactorText(CodeText.profilerShare),
          text: (ProfilerThread row) => profilerPercentText(row.percent),
          cell: (ProfilerThread row) => ShareCell(row.percent),
          order: (ProfilerThread row) => row.percent,
          priority: 1,
          width: ShareCell.width,
        ),
        TableColumn<ProfilerThread>(
          'samples',
          reactorText(CodeText.profilerSamples),
          text: (ProfilerThread row) => groupThousands(row.samples),
          order: (ProfilerThread row) => row.samples,
          priority: 2,
          width: 80,
          end: true,
        ),
      ];
}
