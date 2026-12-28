import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/ages.dart';
import '../../model/pairing_link.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import '../servers/server_parts.dart';
import 'pair_model.dart';
import 'pair_words.dart';

/// The one form that pairs a server.
class PairForm extends StatelessWidget {
  const PairForm(this.model, {super.key});

  final PairModel model;

  static const String linkField = 'pair-link';
  static const String pairButton = 'pair-submit';
  static const String cancelButton = 'pair-cancel';

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(14),
    width: Length.full,
    maxWidth: Length.px(settingsWidth),
    padding: Insets.symmetric(vertical: Length.px(12)),
  );

  bool _onKey(KeyPress press) {
    if (press.key != BoxKey.escape || model.link == null) return false;
    model.cancel();
    return true;
  }

  static void _focus(PageWindow window, String id) =>
      window.afterBuild(() => window.focus(id));

  /// A whole link brings the card, where Enter pairs.
  void _write(PageWindow window, String text) {
    model.write(text);
    if (model.link != null) _focus(window, pairButton);
  }

  /// The button rests while it works, so the keyboard waits on the other one.
  Future<void> _pair(PageWindow window) async {
    if (model.running) return;
    final Future<void> done = model.pair();
    _focus(window, cancelButton);
    await done;
    if (model.link != null && !model.running) _focus(window, pairButton);
  }

  @override
  Widget build(BuildContext context) => Follow<int>(
    of: <Watchable>[model],
    pick: () => model.version,
    builder: (BuildContext context, int _) {
      final PairingLink? link = model.link;
      return StyledBox(
        onKey: _onKey,
        styles: const <BoxStyle>[_column],
        children: link == null
            ? _paste(PageWindow.of(context))
            : _card(context, link),
      );
    },
  );

  List<Widget> _paste(PageWindow window) => <Widget>[
    if (model.problem case final PairProblem problem) _Problem(problem),
    WorkProperties(
      key: const ValueKey<String>('paste'),
      children: <Widget>[
        WorkProperty(
          label: reactorText(ServersText.pairRun),
          control: CommandText(model.command),
          tools: <Widget>[
            CopyButton(model.command),
            RowTip(reactorText(ServersText.pairRunTip)),
          ],
        ),
        WorkProperty(
          label: reactorText(ServersText.pairLink),
          controlId: linkField,
          problem: model.fault,
          control: WorkText(
            id: linkField,
            value: model.text,
            placeholder: 'https://…/pair#RCT3.…',
            code: true,
            autofocus: model.wantsLink,
            onChanged: (String text) => _write(window, text),
            onSubmitted: (String _) => model.submit(),
          ),
        ),
      ],
    ),
    const _Setup(),
  ];

  List<Widget> _card(BuildContext context, PairingLink link) {
    final PageWindow window = PageWindow.of(context);
    return <Widget>[
      StyledBox(
        key: const ValueKey<String>('card'),
        children: <Widget>[
          _allows(link),
          WorkProperties(
            children: <Widget>[
              WorkProperty(
                label: reactorText(ServersText.pairRemember),
                control: FieldLine(
                  tip: reactorText(ServersText.pairRememberTip),
                  tipId: 'pair-remember-tip',
                  hugs: true,
                  child: OnOff(
                    label: reactorText(ServersText.pairRemember),
                    describedBy: 'pair-remember-tip',
                    value: model.remember,
                    onChanged: model.running
                        ? null
                        : (bool on) => model.remember = on,
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
      _Details(model, link, onSubmitted: () => _pair(window).ignore()),
      if (model.problem case final PairProblem problem) _Problem(problem),
      StyledBox(
        styles: const <BoxStyle>[_buttons],
        children: <Widget>[
          Button.outline(
            id: cancelButton,
            label: reactorText(SharedText.commonCancel),
            onPressed: model.cancel,
          ),
          ActionButton(
            id: pairButton,
            HeaderAction(
              model.running
                  ? reactorText(ServersText.pairRunning, <String, Object?>{
                      'server': link.serverName,
                    })
                  : reactorText(ServersText.pairPair),
              busy: model.running,
              onPressed: () => _pair(window).ignore(),
            ),
            main: true,
          ),
        ],
      ),
    ];
  }

  static Widget _allows(PairingLink link) => StyledBox(
    styles: const <BoxStyle>[_facts],
    children: <Widget>[
      DockPart.plain(
        rows: <Widget>[
          FactRow.of(
            reactorText(ServersText.pairAllows),
            child: FactLines(scopeWords(link.scopes)),
          ),
          FactRow(
            reactorText(ServersText.pairValidity),
            reactorText(ServersText.pairWorksUntil, <String, Object?>{
              'time': clockText(link.expiresAt),
            }),
          ),
        ],
      ),
    ],
  );

  static const BoxStyle _facts = BoxStyle(
    padding: Insets.symmetric(horizontal: Length.px(rowInset)),
  );
  static const BoxStyle _buttons = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    justify: BoxAlign.end,
    columnGap: Length.px(8),
    rowGap: Length.px(8),
    padding: Insets.symmetric(horizontal: Length.px(WorkSize.inset)),
  );
}

/// The parts of the link that only an expert compares, and what the server is
/// to call this browser.
class _Details extends StatelessWidget {
  const _Details(this.model, this.link, {required this.onSubmitted});

  final PairModel model;
  final PairingLink link;
  final void Function() onSubmitted;

  @override
  Widget build(BuildContext context) => WorkGroup(
    label: reactorText(ServersText.detailsTitle),
    open: model.detailsOpen,
    onToggle: (bool open) => model.detailsOpen = open,
    builder: () => WorkProperties(
      children: <Widget>[
        _copied(
          ServersText.detailsFingerprint,
          link.fingerprint,
          tip: reactorText(ServersText.pairFingerprintTip),
        ),
        if (link.directUrl case final String direct)
          _copied(ServersText.serversDirect, direct),
        if (link.relayUrl case final String relay)
          _copied(ServersText.serversRelay, relay),
        WorkProperty(
          label: reactorText(ServersText.pairBrowser),
          controlId: 'pair-browser',
          control: WorkText(
            id: 'pair-browser',
            value: model.browser,
            disabled: model.running,
            onChanged: (String text) => model.browser = text,
            onSubmitted: (String _) => onSubmitted(),
          ),
          tools: <Widget>[RowTip(reactorText(ServersText.pairBrowserTip))],
        ),
        if (link.label case final String label)
          WorkProperty(
            label: reactorText(ServersText.pairLinkName),
            control: TextRun(label),
            tools: <Widget>[
              CopyButton(label, name: reactorText(ServersText.pairLinkName)),
            ],
          ),
      ],
    ),
  );

  static WorkProperty _copied(ServersText label, String text, {String? tip}) =>
      WorkProperty(
        label: reactorText(label),
        control: CommandText(text),
        tools: <Widget>[
          CopyButton(text, name: reactorText(label)),
          if (tip != null) RowTip(tip),
        ],
      );
}

/// What went wrong and what to do now.
class _Problem extends StatelessWidget {
  const _Problem(this.problem);

  final PairProblem problem;

  static const BoxStyle _box = BoxStyle(
    display: BoxDisplay.flex,
    columnGap: Length.px(8),
    padding: Insets.symmetric(horizontal: Length.px(WorkSize.inset)),
  );
  static const BoxStyle _words = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(4),
    minWidth: Length.zero,
    grow: 1,
  );
  static const BoxStyle _title = BoxStyle(margin: Insets.zero, weight: 600);
  static const BoxStyle _next = BoxStyle(
    margin: Insets.zero,
    leading: 1.45,
    wordBreaking: WordBreaking.breakWord,
  );
  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(4),
  );
  static const BoxStyle _mark = BoxStyle(
    display: BoxDisplay.flex,
    shrink: 0,
    padding: Insets.only(top: Length.px(1)),
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      semantics: const BoxSemantics(role: BoxRole.alert),
      styles: const <BoxStyle>[_box],
      children: <Widget>[
        StyledBox(
          styles: const <BoxStyle>[_mark],
          semantics: BoxSemantics.decoration,
          children: <Widget>[
            Icon.catalogue(
              ArcaneIcon.circleAlert,
              size: IconSize.sm,
              tint: c.problem,
            ),
          ],
        ),
        StyledBox(
          styles: const <BoxStyle>[_words],
          children: <Widget>[
            StyledBox.text(
              problem.title,
              tag: BoxTag.p,
              styles: <BoxStyle>[
                _title,
                BoxStyle(color: c.problem),
              ],
            ),
            StyledBox.text(
              problem.next,
              tag: BoxTag.p,
              styles: const <BoxStyle>[_next],
            ),
            if (problem.line case final String line)
              StyledBox(
                styles: const <BoxStyle>[_line],
                children: <Widget>[CommandText(line), CopyButton(line)],
              ),
            if (problem.setupGuide) const _SetupLink(),
          ],
        ),
      ],
    );
  }
}

/// Where the ways to a server are explained.
class _Setup extends StatelessWidget {
  const _Setup();

  static const BoxStyle _row = BoxStyle(
    padding: Insets.symmetric(horizontal: Length.px(WorkSize.inset)),
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_row],
    children: const <Widget>[_SetupLink()],
  );
}

class _SetupLink extends StatelessWidget {
  const _SetupLink();

  static const BoxStyle _link = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(4),
    cursor: BoxCursor.pointer,
    decoration: TextDecoration.underline,
    on: <BoxOn>[
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.a,
    href: connectionSetup,
    newTab: true,
    styles: <BoxStyle>[
      _link,
      BoxStyle(color: WorkColors.of(context).inkOf(WorkTone.accent)),
    ],
    children: <Widget>[
      TextRun(reactorText(ServersText.pairSetupGuide)),
      Icon.catalogue(ArcaneIcon.externalLink, size: IconSize.xs),
    ],
  );
}
