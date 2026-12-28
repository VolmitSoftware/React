import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/action_descriptor.dart';
import '../../state/actions_controller.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'console_model.dart';

/// What the server can be asked to do.
class ActionList extends StatefulWidget {
  const ActionList(this.model, {super.key});

  final ConsoleModel model;

  static String rowOf(String actionId) => 'action-$actionId';

  @override
  State<ActionList> createState() => _ActionListState();
}

class _ActionListState extends State<ActionList> {
  int _points = 0;

  /// Takes the focus to the action that the address named and that may not
  /// run here.
  void _point(int points) {
    if (points == _points) return;
    _points = points;
    final PageWindow window = PageWindow.of(context);
    window.afterBuild(() {
      final String? id = widget.model.pointed;
      if (mounted && id != null) window.focus(ActionList.rowOf(id));
    });
  }

  @override
  Widget build(BuildContext context) {
    final ConsoleModel model = widget.model;
    final ActionsController actions = model.server.actions;
    return LoadArea(
      source: actions,
      loading: reactorText(OperateText.actionsLoading),
      failed: reactorText(OperateText.actionsLoadFailed),
      isEmpty: () => actions.actions.isEmpty,
      empty: (BuildContext _) =>
          WorkEmpty(title: reactorText(OperateText.actionsNoneAvailable)),
      builder: (BuildContext context) => Follow<(int, int)>(
        of: <Watchable>[model, actions],
        pick: () => (actions.stamp, model.points),
        builder: (BuildContext context, (int, int) now) {
          _point(now.$2);
          return WorkList(
            label: reactorText(SharedText.actionsTitle),
            children: <Widget>[
              for (final ActionDescriptor action in model.actions)
                WorkMemo(
                  key: ValueKey<String>(action.id),
                  inputs: action,
                  builder: () => _ActionRow(model, action),
                ),
            ],
          );
        },
      ),
    );
  }
}

class _ActionRow extends StatelessWidget {
  const _ActionRow(this.model, this.action);

  final ConsoleModel model;
  final ActionDescriptor action;

  static const BoxStyle _names = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.baseline,
    columnGap: Length.px(8),
    minWidth: Length.zero,
  );

  /// Ends on the line where the other panels end.
  static const BoxStyle _last = BoxStyle(
    margin: Insets.only(end: Length.px(6)),
  );
  static const BoxStyle _small = BoxStyle(
    fontSize: Length.rem(.75),
    whiteSpace: WhiteSpace.nowrap,
    shrink: 0,
  );

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final String does = whatItDoes(action.description).trim();
    final String spoken = reactorText(SharedText.searchRun, <String, Object?>{
      'action': action.name,
      'server': model.server.label,
    });
    return WorkRow(
      id: ActionList.rowOf(action.id),
      name: action.name,
      content: action.destructive ? _destructive(context) : null,
      keepsTools: true,
      onTap: () => console.runAction(model.server, action, asks: true),
      tools: <Widget>[
        if (does.isNotEmpty) RowTip(does),
        StyledBox(
          styles: const <BoxStyle>[_last],
          children: <Widget>[
            GrantBuilder(
              server: model.server,
              need: needOf(action),
              builder: (BuildContext context, Grant grant) => Gated(
                grant: grant,
                label: spoken,
                builder: (bool enabled) => Button.outline(
                  label: reactorText(SharedText.consoleRun),
                  semanticLabel: spoken,
                  size: ButtonSize.sm,
                  disabled: !enabled,
                  onPressed: () => console.runAction(model.server, action),
                ),
              ),
            ),
          ],
        ),
      ],
    );
  }

  Widget _destructive(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[_names],
    children: <Widget>[
      StyledBox.text(
        action.name,
        title: action.name,
        styles: const <BoxStyle>[oneLine],
      ),
      StyledBox.text(
        reactorText(SharedText.actionsDestructive),
        styles: <BoxStyle>[
          _small,
          BoxStyle(color: WorkColors.of(context).muted),
        ],
      ),
    ],
  );
}
