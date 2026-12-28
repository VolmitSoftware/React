import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/go_to.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/action_descriptor.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'earlier_list.dart';
import 'now_model.dart';
import 'problem_details.dart';
import 'problem_list.dart';
import 'score_details.dart';
import 'tick_chart.dart';
import 'vitals.dart';

/// What is wrong with a server, since when, where, and what to do.
class NowView extends PlaceView<NowModel> {
  const NowView();

  @override
  NowModel create(ReactConsole console, ServerSession? server) =>
      NowModel(console, server!);

  @override
  HeaderView header(BuildContext context, NowModel model) {
    final (String text, WorkTone tone) = model.lead;
    final ActionDescriptor? playbook = model.playbook;
    final bool phone = model.console.frame.fit == FrameFit.phone;
    return HeaderView(
      title: reactorText(SharedText.placeNow),
      lead: <Widget>[if (text.isNotEmpty) LeadText(text, tone: tone)],
      content: reactorText(WatchText.nowProblems),
      saves: true,
      primary: playbook == null
          ? null
          : HeaderAction(
              reactorText(WatchText.nowRun, <String, Object?>{
                'action': playbook.name,
              }),
              icon: phone ? null : ArcaneIcon.play,
              onPressed: () => model.run(playbook),
              reason: model.refusal(playbook),
              shrinks: true,
            ),
      more: <ArcaneMenuItem>[
        if (model.server.supports<IConsoleClient>())
          MenuItemAction(
            label: reactorText(WatchText.nowOpenConsole),
            icon: ArcaneIcon.terminal(size: IconSize.sm),
            onSelect: () =>
                openPlace(model.console, ConsolePlace(model.server.serverId)),
          ),
        MenuItemAction(
          label: reactorText(WatchText.nowCopyReport),
          icon: ArcaneIcon.copy(size: IconSize.sm),
          onSelect: model.copyReport,
        ),
      ],
      foldsBelow: 600,
      readAt: model.console.live.server(model.server.serverId)?.lastSeen,
      stale: switch (model.incidents) {
        final incidents? when incidents.stale => StaleMark(
          readAt: incidents.readAt!,
          error: incidents.error!,
          retry: () => incidents.now().ignore(),
        ),
        _ => null,
      },
    );
  }

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    basis: Length.zero,
    minWidth: Length.zero,
    minHeight: Length.zero,
  );
  static const BoxStyle _parts = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
  );

  @override
  Widget body(BuildContext context, NowModel model) => StyledBox(
    styles: const <BoxStyle>[_column],
    children: <Widget>[
      Vitals(model),
      WorkScroll(
        id: 'now-scroll',
        child: StyledBox(
          styles: const <BoxStyle>[_parts],
          children: <Widget>[
            ProblemList(model),
            Follow<bool>(
              of: <Watchable>[model],
              pick: () => model.placed,
              builder: (BuildContext context, bool placed) => placed
                  ? StyledBox(
                      styles: const <BoxStyle>[_parts],
                      children: <Widget>[
                        const WorkDivider(rows: true),
                        TickChart(model),
                        const WorkDivider(rows: true),
                        EarlierList(model),
                      ],
                    )
                  : nothing,
            ),
          ],
        ),
      ),
    ],
  );

  @override
  DockView dock(BuildContext context, NowModel model) => DockView(
    id: NowModel.dockId,
    title: model.picked?.title ?? reactorText(SharedText.commonIncidentScore),
    child: !model.ready
        ? nothing
        : model.picked == null
        ? ScoreDetails(model)
        : ProblemDetails(model),
  );

  @override
  List<WorkShortcut> shortcuts(NowModel model) => <WorkShortcut>[
    WorkShortcut(
      'A',
      reactorText(WatchText.nowAcknowledge),
      action: () => model.acknowledge(model.picked),
    ),
    WorkShortcut(
      'Escape',
      reactorText(SharedText.commonIncidentScore),
      action: model.clear,
    ),
  ];
}
