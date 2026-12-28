import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'command_model.dart';
import 'console_model.dart';

/// The row that sends a command to the console of the server.
class CommandField extends StatelessWidget {
  const CommandField(this.model, {super.key});

  final ConsoleModel model;

  static const String fieldId = 'console-command';

  static const BoxStyle _box = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(4),
    shrink: 0,
    padding: Insets.symmetric(horizontal: Length.px(8), vertical: Length.px(6)),
  );
  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(6),
  );
  static const BoxStyle _field = BoxStyle(grow: 1, minWidth: Length.zero);
  static const BoxStyle _problem = BoxStyle(
    fontSize: Length.rem(.75),
    leading: 1.45,
    wordBreaking: WordBreaking.anywhere,
  );

  void _send() {
    model.command.send().ignore();
    // The answer comes at the end of the log.
    model.log.goToEnd();
  }

  bool _onKey(KeyPress press) {
    if (press.shift || press.alt || press.control || press.meta) return false;
    return switch (press.key) {
      BoxKey.arrowUp => model.command.walk(-1),
      BoxKey.arrowDown => model.command.walk(1),
      _ => false,
    };
  }

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final CommandModel command = model.command;
    return StyledBox(
      styles: <BoxStyle>[
        _box,
        BoxStyle(
          background: c.panel,
          border: BoxLines.only(top: BoxLine(1, c.divider)),
        ),
      ],
      children: <Widget>[
        GrantBuilder(
          server: model.server,
          need: Need.sendCommand,
          builder: (BuildContext context, Grant grant) =>
              Follow<(String, bool, String?)>(
                of: <Watchable>[command],
                pick: () => (command.text, command.sending, command.problem),
                builder: (BuildContext context, (String, bool, String?) now) {
                  final String? reason = switch (grant) {
                    Refused(:final String reason) => reason,
                    Allowed() => null,
                  };
                  return StyledBox(
                    children: <Widget>[
                      StyledBox(
                        styles: const <BoxStyle>[_row],
                        children: <Widget>[
                          StyledBox(
                            styles: const <BoxStyle>[_field],
                            children: <Widget>[
                              WorkText(
                                id: fieldId,
                                label: reactorText(OperateText.consoleCommand),
                                placeholder:
                                    reason ??
                                    reactorText(OperateText.consoleCommand),
                                value: now.$1,
                                code: true,
                                disabled: reason != null,
                                onChanged: command.write,
                                onSubmitted: (String _) => _send(),
                                onKey: _onKey,
                              ),
                            ],
                          ),
                          ActionButton(
                            HeaderAction(
                              reactorText(SharedText.consoleRun),
                              busy: now.$2,
                              reason: reason,
                              onPressed: now.$1.trim().isEmpty ? null : _send,
                            ),
                          ),
                        ],
                      ),
                      if (now.$3 case final String problem)
                        StyledBox.text(
                          problem,
                          semantics: const BoxSemantics(role: BoxRole.alert),
                          styles: <BoxStyle>[
                            _problem,
                            BoxStyle(color: c.problem),
                          ],
                        ),
                    ],
                  );
                },
              ),
        ),
      ],
    );
  }
}
