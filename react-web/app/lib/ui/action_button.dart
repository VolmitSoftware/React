import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../frame/place_view.dart';
import 'part_theme.dart';

/// A button for a [HeaderAction]: with its reason while it cannot be used,
/// and with a progress mark while it works.
///
/// It is one box in every state, so it keeps the focus while it has no effect.
class ActionButton extends StatelessWidget {
  const ActionButton(
    this.action, {
    this.main = false,
    this.iconOnly = false,
    this.inBar = false,
    this.inRow = false,
    this.about,
    this.id,
    super.key,
  });

  final HeaderAction action;

  /// The one action that the place is for.
  final bool main;
  final bool iconOnly;

  /// Lower than the target of a finger, or it would touch both edges of the
  /// bar.
  final bool inBar;

  /// Low enough to leave the lines of its row in sight.
  final bool inRow;

  /// What it works on, for a screen reader, where more than one button has
  /// the same label.
  final String? about;
  final String? id;

  static const String _group = 'action';

  static const BoxStyle _target = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    shrink: 0,
    cursor: BoxCursor.pointer,
    corners: BoxCorners.all(Length.px(4)),
    textPicking: TextPicking.none,
    on: <BoxOn>[
      BoxOn(BoxWhen.disabled, BoxStyle(cursor: BoxCursor.notAllowed)),
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );
  static const BoxStyle _filled = BoxStyle(
    on: <BoxOn>[BoxOn(BoxWhen.coarsePointer, BoxStyle(height: Length.px(44)))],
  );
  static const BoxStyle _mark = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    justify: BoxAlign.center,
    width: Length.px(14),
    shrink: 0,
  );
  static const BoxStyle _words = BoxStyle(
    display: BoxDisplay.inlineFlex,
    direction: FlexDirection.column,
  );
  static const BoxStyle _unseen = BoxStyle(
    height: Length.zero,
    overflowY: BoxOverflow.hidden,
  );

  String? get _reason => action.busy ? null : action.reason;
  VoidCallback? get _press =>
      action.busy || action.reason != null ? null : action.onPressed;

  String get _name => switch (about) {
    final String about when about.isNotEmpty => '${action.label}, $about',
    _ => action.label,
  };

  ButtonVariant get _variant => action.danger
      ? ButtonVariant.destructive
      : main
      ? ButtonVariant.primary
      : action.pressed ?? false
      ? ButtonVariant.secondary
      : ButtonVariant.outline;

  @override
  Widget build(BuildContext context) => switch (action.icon) {
    final IconData icon when iconOnly => _tool(icon),
    final IconData? icon => _button(context, icon),
  };

  Widget _tool(IconData icon) => WorkToolButton(
    WorkTool(
      action.label,
      semanticLabel: _name,
      id: id,
      icon: icon,
      pressed: action.pressed,
      disabledBecause: _reason,
      shortcut: switch (action.keys) {
        final String keys => WorkShortcut(keys, action.label),
        null => null,
      },
      onPressed: _press,
    ),
  );

  Widget _button(BuildContext context, IconData? icon) {
    final String? hint =
        _reason ??
        switch (action.keys) {
          final String keys when PageWindow.of(context).hovers => WorkShortcut(
            keys,
            action.label,
          ).text(context),
          _ => null,
        };
    return ArcaneHoverCard(
      textContent: hint ?? '',
      maxWidth: 250,
      showArrow: false,
      closeOnPress: true,
      isOpen: hint == null ? false : null,
      trigger: StyledBox(
        id: id,
        tag: BoxTag.button,
        groups: const <String>[_group],
        semantics: BoxSemantics(
          label: switch (_reason) {
            final String reason => '$_name, $reason',
            null => _name,
          },
          pressed: action.pressed,
          disabled: _press == null,
          busy: action.busy,
        ),
        onTap: _press,
        styles: const <BoxStyle>[_target],
        children: <Widget>[
          StyledBox(
            tag: BoxTag.span,
            styles: <BoxStyle>[
              _Face.of(
                action.danger
                    ? PartTheme.of(context.theme, PartLook.danger)
                    : context.theme,
                _variant,
                small: inRow,
              ),
              if (!inBar && !inRow) _filled,
            ],
            children: <Widget>[
              if (action.busy || icon != null)
                StyledBox(
                  tag: BoxTag.span,
                  semantics: BoxSemantics.decoration,
                  styles: const <BoxStyle>[_mark],
                  children: <Widget>[
                    action.busy
                        ? const ArcaneSpinner(size: 12)
                        : Icon.catalogue(icon!, size: IconSize.sm),
                  ],
                ),
              StyledBox(
                tag: BoxTag.span,
                styles: const <BoxStyle>[_words],
                children: <Widget>[
                  StyledBox.text(action.label),
                  if (action.swaps case final String other)
                    StyledBox.text(
                      other,
                      semantics: BoxSemantics.decoration,
                      styles: const <BoxStyle>[_unseen],
                    ),
                ],
              ),
            ],
          ),
        ],
      ),
    );
  }
}

/// The buttons of the theme as a style.
abstract final class _Face {
  static final Map<(ArcaneTheme, ButtonVariant, bool), BoxStyle> _known =
      <(ArcaneTheme, ButtonVariant, bool), BoxStyle>{};

  static BoxStyle of(
    ArcaneTheme theme,
    ButtonVariant variant, {
    required bool small,
  }) => _known[(theme, variant, small)] ??= _draw(
    theme.buttonFace(variant, small ? ButtonSize.sm : ButtonSize.medium)!,
  );

  static BoxStyle _draw(ButtonFace face) => BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    justify: BoxAlign.center,
    columnGap: Length.px(face.gap),
    height: Length.px(face.height),
    padding: Insets.symmetric(horizontal: Length.px(face.paddingX)),
    corners: BoxCorners.all(Length.px(face.radius)),
    background: Color(face.fill),
    color: Color(face.ink),
    border: BoxLines.all(BoxLine(face.borderWidth, Color(face.border))),
    fontSize: Length.rem(face.size / 16),
    weight: face.weight,
    leading: face.lineHeight / face.size,
    whiteSpace: WhiteSpace.nowrap,
    on: <BoxOn>[
      BoxOn(
        const BoxWhen.around(ActionButton._group, BoxState.hovered),
        BoxStyle(
          background: Color(face.hoverFill),
          color: Color(face.hoverInk),
          border: BoxLines.all(
            BoxLine(face.borderWidth, Color(face.hoverBorder)),
          ),
        ),
      ),
      BoxOn(
        const BoxWhen.around(ActionButton._group, BoxState.pressed),
        BoxStyle(background: Color(face.heldFill), color: Color(face.heldInk)),
      ),
      BoxOn(
        const BoxWhen.around(ActionButton._group, BoxState.disabled),
        BoxStyle(
          background: Color(face.fill),
          color: Color(face.ink),
          border: BoxLines.all(BoxLine(face.borderWidth, Color(face.border))),
          opacity: .5,
        ),
      ),
      const BoxOn(
        BoxWhen.coarsePointer,
        BoxStyle(height: Length.px(36), fontSize: Length.rem(1)),
      ),
      const BoxOn(
        BoxWhen.forcedColors,
        BoxStyle(border: BoxLines.all(BoxLine(1, Color(0xff000000)))),
      ),
    ],
  );
}
