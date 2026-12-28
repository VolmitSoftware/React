import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../model/action_descriptor.dart';
import '../../model/ages.dart';
import '../../state/actions_controller.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'console_model.dart';

/// What was started in this visit, and what came of it.
class RecentRuns extends StatelessWidget {
  const RecentRuns(this.model, {super.key});

  final ConsoleModel model;

  @override
  Widget build(BuildContext context) {
    final ActionsController actions = model.server.actions;
    return Follow<(int, String?)>(
      of: <Watchable>[model, actions],
      pick: () => (actions.stamp, model.openRun),
      builder: (BuildContext context, (int, String?) now) {
        final List<ActionExecution> runs = actions.recent;
        final String title = reactorText(OperateText.actionsRecentRuns);
        return StyledBox(
          children: <Widget>[
            WorkHeading(title, tag: BoxTag.h3),
            if (runs.isEmpty)
              _Quiet(reactorText(OperateText.actionsNoneExecuted))
            else
              WorkList(
                label: title,
                children: <Widget>[
                  for (final ActionExecution run in runs)
                    WorkMemo(
                      key: ValueKey<String>(run.ticketId),
                      inputs: (
                        run.state,
                        run.message,
                        run.lastAsked,
                        now.$2 == run.ticketId,
                        model.actionOf(run.actionId)?.name,
                      ),
                      builder: () =>
                          _RunRow(model, run, open: now.$2 == run.ticketId),
                    ),
                ],
              ),
          ],
        );
      },
    );
  }
}

class _RunRow extends StatelessWidget {
  const _RunRow(this.model, this.run, {required this.open});

  final ConsoleModel model;
  final ActionExecution run;
  final bool open;

  static const BoxStyle _state = BoxStyle(
    fontSize: Length.rem(.75),
    whiteSpace: WhiteSpace.nowrap,
    shrink: 0,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final ReactConsole console = ReactConsole.of(context);
    final ActionDescriptor? action = model.actionOf(run.actionId);
    final String name = action?.name ?? run.actionId;
    return StyledBox(
      children: <Widget>[
        WorkRow(
          id: 'run-${run.ticketId}',
          name: name,
          expanded: open,
          onTap: () => model.toggleRun(run.ticketId),
          marks: <Widget>[
            StyledBox.text(
              _word,
              styles: <BoxStyle>[
                _state,
                BoxStyle(
                  color: switch (run.state) {
                    ActionTicketState.done => c.success,
                    ActionTicketState.failed => c.problem,
                    _ => c.muted,
                  },
                ),
              ],
            ),
            AgeText(run.at),
          ],
          keepsTools: true,
          tools: <Widget>[
            if (action != null)
              GrantBuilder(
                server: model.server,
                need: needOf(action),
                builder: (BuildContext context, Grant grant) {
                  final String label = reactorText(
                    OperateText.runAgain,
                    <String, Object?>{'action': name},
                  );
                  return Gated(
                    grant: grant,
                    label: label,
                    builder: (bool enabled) => IconButton(
                      icon: ArcaneIcon.rotateCw(size: IconSize.sm),
                      size: ButtonSize.iconSm,
                      tooltip: label,
                      disabled: !enabled,
                      onPressed: () => console.runAction(
                        model.server,
                        action,
                        values: run.values,
                      ),
                    ),
                  );
                },
              ),
          ],
        ),
        if (open) _Quiet(_message, problem: run.state == .failed),
      ],
    );
  }

  String get _word => reactorText(switch (run.state) {
    ActionTicketState.queued ||
    ActionTicketState.unknown => OperateText.actionsStateQueued,
    ActionTicketState.running => OperateText.actionsStateRunning,
    ActionTicketState.done => OperateText.actionsStateDone,
    ActionTicketState.failed => OperateText.actionsStateFailed,
  });

  String get _message => <String>[
    if (run.message.trim().isNotEmpty) run.message.trim(),
    if (run.lastAsked case final DateTime asked)
      reactorText(OperateText.runStillGoing, <String, Object?>{
        'time': clockText(asked),
      }),
    if (run.message.trim().isEmpty && run.lastAsked == null)
      reactorText(
        run.state.finished ? OperateText.runNoMessage : OperateText.runNoAnswer,
      ),
  ].join('\n');
}

class _Quiet extends StatelessWidget {
  const _Quiet(this.text, {this.problem = false});

  final String text;
  final bool problem;

  static const BoxStyle _text = BoxStyle(
    padding: Insets.symmetric(horizontal: Length.px(8), vertical: Length.px(4)),
    fontSize: Length.rem(.75),
    leading: 1.45,
    whiteSpace: WhiteSpace.preWrap,
    wordBreaking: WordBreaking.anywhere,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox.text(
      text,
      styles: <BoxStyle>[
        _text,
        BoxStyle(color: problem ? c.problem : c.muted),
      ],
    );
  }
}
