import 'dart:math' as math;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/connection_manager.dart';
import '../../state/grants.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'action_list.dart';
import 'console_model.dart';
import 'log_lines.dart';
import 'log_model.dart';
import 'log_view.dart';
import 'recent_runs.dart';

class ConsoleView extends PlaceView<ConsoleModel> {
  const ConsoleView();

  /// What the search, the levels and the buttons need beside the number of
  /// lines, in the words of the language.
  static double get _room {
    final int letters = <String>[
      reactorText(SharedText.commonAll),
      reactorText(OperateText.logProblems),
      reactorText(OperateText.logsLevelError),
    ].join().length;
    return math.max(WorkSize.narrow, 560 + letters * 6.6);
  }

  @override
  ConsoleModel create(ReactConsole console, ServerSession? server) =>
      ConsoleModel(console, server!);

  @override
  HeaderView header(BuildContext context, ConsoleModel model) {
    final LogModel log = model.log;
    final bool readable = log.grant is Allowed;
    final bool some = log.lines.count > 0;
    // On a phone the tab of the actions takes the place of the log.
    final bool shows = readable && !model.console.frame.dockTab;
    return HeaderView(
      title: reactorText(SharedText.pageConsoleTitle),
      content: reactorText(OperateText.logTab),
      lead: <Widget>[
        if (readable && some) LeadText(_count(log.lines)),
        if (readable && log.paused)
          LeadText(
            log.held == 0
                ? reactorText(OperateText.logPaused)
                : reactorText(OperateText.logPausedHeld, <String, Object?>{
                    'count': log.held,
                  }),
          ),
        if (log.dropped > 0)
          LeadText(
            countedText(
              log.dropped,
              OperateText.logOneDropped,
              OperateText.logDropped,
            ),
            tone: WorkTone.warning,
            quiet: true,
          ),
        if (log.reconnecting && model.server.connection.state == ConnState.live)
          LeadText(reactorText(OperateText.logsReconnecting), quiet: true),
      ],
      readAt: some
          ? model.console.live.server(model.server.serverId)?.lastSeen
          : null,
      stale: log.stale,
      controls: <Widget>[
        if (shows) ...<Widget>[
          StyledBox(
            styles: const <BoxStyle>[headerSearch],
            children: <Widget>[
              WorkSearch(
                id: LogView.searchId,
                label: reactorText(OperateText.logsSearch),
                clearLabel: reactorText(SharedText.frameClear),
                value: log.query,
                matches: log.lines.shown.length,
                onChanged: log.search,
                onKey: (KeyPress press) {
                  if (press.key != BoxKey.enter) return false;
                  log.step(press.shift ? -1 : 1);
                  return true;
                },
              ),
            ],
          ),
          WorkChoice<LogShown>(
            label: reactorText(OperateText.logsLevel),
            value: log.levels,
            onChanged: log.showLevels,
            options: <WorkOption<LogShown>>[
              WorkOption<LogShown>(
                LogShown.all,
                reactorText(SharedText.commonAll),
              ),
              WorkOption<LogShown>(
                LogShown.problems,
                reactorText(OperateText.logProblems),
              ),
              WorkOption<LogShown>(
                LogShown.errors,
                reactorText(OperateText.logsLevelError),
              ),
            ],
          ),
        ],
      ],
      tools: <HeaderAction>[
        if (shows) ...<HeaderAction>[
          HeaderAction(
            reactorText(
              log.paused ? OperateText.logsResume : OperateText.logsPause,
            ),
            icon: log.paused ? ArcaneIcon.play : ArcaneIcon.pause,
            onPressed: log.pause,
          ),
          HeaderAction(
            reactorText(OperateText.logCopy),
            icon: ArcaneIcon.copy,
            onPressed: log.lines.shown.isEmpty ? null : log.copy,
          ),
        ],
      ],
      more: <ArcaneMenuItem>[
        if (shows) ...<ArcaneMenuItem>[
          MenuItemAction(
            label: reactorText(OperateText.logClear),
            icon: ArcaneIcon.eraser(size: IconSize.sm),
            disabled: !some,
            onSelect: log.clear,
          ),
          MenuItemAction(
            label: reactorText(OperateText.logSave),
            icon: ArcaneIcon.download(size: IconSize.sm),
            disabled: log.lines.shown.isEmpty,
            onSelect: log.save,
          ),
        ],
      ],
      foldsBelow: _room,
    );
  }

  static String _count(LogLines lines) => lines.narrowed
      ? reactorText(OperateText.logSome, <String, Object?>{
          'shown': lines.shown.length,
          'count': lines.count,
        })
      : countedText(
          lines.count,
          OperateText.logOneLine,
          OperateText.logLineCount,
        );

  @override
  Widget body(BuildContext context, ConsoleModel model) => LogView(model);

  @override
  DockView? dock(BuildContext context, ConsoleModel model) => DockView(
    id: ConsoleModel.dockId,
    title: reactorText(SharedText.actionsTitle),
    child: StyledBox(
      styles: const <BoxStyle>[
        BoxStyle(
          display: BoxDisplay.flex,
          direction: FlexDirection.column,
          rowGap: Length.px(12),
        ),
      ],
      children: <Widget>[ActionList(model), RecentRuns(model)],
    ),
  );
}
