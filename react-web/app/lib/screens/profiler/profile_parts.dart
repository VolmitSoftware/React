/// What the views of a profile have in common.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/call_tree.dart';
import '../../model/profiler.dart';
import '../../plot/share_bar.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'profile_source.dart';

/// A view with its bar over what scrolls.
const BoxStyle profileColumn = BoxStyle(
  display: BoxDisplay.flex,
  direction: FlexDirection.column,
  grow: 1,
  minWidth: Length.zero,
  minHeight: Length.zero,
);

/// "Plugin", or what the server calls one.
String ownerWord(ProfileSource source) =>
    reactorText(source.mods ? OperateText.ownersMod : OperateText.ownersPlugin);

/// The bar over a view: the plugin that it is narrowed to, and what the view
/// has of its own. Without any of them there is no bar.
class ProfileBar extends StatelessWidget {
  const ProfileBar(
    this.source, {
    this.filter,
    this.beside = const <Widget>[],
    this.tools = const <Widget>[],
    super.key,
  });

  final ProfileSource source;
  final Widget? filter;

  /// Takes the room behind the filter.
  final List<Widget> beside;
  final List<Widget> tools;

  static const BoxStyle _middle = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    grow: 1,
    minWidth: Length.zero,
    // Leaves room for the ring of a control at the edge.
    padding: Insets.symmetric(vertical: Length.px(3), horizontal: Length.px(4)),
  );

  @override
  Widget build(BuildContext context) => Follow<(String, String)?>(
    of: <ProfileSource>[source],
    pick: () => source.only,
    builder: (BuildContext context, (String, String)? only) {
      if (only == null && filter == null && tools.isEmpty) return nothing;
      return WorkBar.header(
        start: <Widget>[
          if (only != null)
            Button.outline(
              id: 'profile-only',
              label: reactorText(CodeText.profilerOnly, <String, Object?>{
                'plugin': only.$2,
              }),
              icon: ArcaneIcon.x(size: IconSize.xs),
              iconPosition: ButtonIconPosition.trailing,
              pressed: true,
              onPressed: source.onAll,
            ),
        ],
        middle: StyledBox(
          styles: const <BoxStyle>[_middle],
          children: <Widget>[?filter, ...beside],
        ),
        end: tools,
      );
    },
  );
}

/// The field that looks for methods in a view.
class MethodFilter extends StatelessWidget {
  const MethodFilter({
    required this.id,
    required this.value,
    required this.onChanged,
    this.matches,
    super.key,
  });

  final String id;
  final String value;
  final ValueChanged<String> onChanged;
  final int? matches;

  static const BoxStyle _box = BoxStyle(
    grow: 1,
    basis: Length.px(180),
    minWidth: Length.px(120),
  );
  static const BoxStyle _short = BoxStyle(maxWidth: Length.px(280));

  @override
  Widget build(BuildContext context) => Follow<bool>(
    of: <Watchable>[ReactConsole.of(context).frame],
    pick: () => ReactConsole.of(context).frame.fit == FrameFit.phone,
    builder: (BuildContext context, bool phone) => StyledBox(
      styles: <BoxStyle>[_box, if (!phone) _short],
      children: <Widget>[
        WorkSearch(
          id: id,
          label: reactorText(CodeText.profilerFilter),
          clearLabel: reactorText(SharedText.frameClear),
          value: value,
          matches: matches,
          onChanged: onChanged,
        ),
      ],
    ),
  );
}

/// Instead of the rows of a view, of which [text] in the field [id] leaves
/// none.
Widget noMethod(String text, String id, ValueChanged<String> search) =>
    text.trim().isEmpty
    ? WorkEmpty(title: reactorText(CodeText.profilerNoSamples))
    : NoneFound(
        text,
        title: reactorText(CodeText.profilerNoMethod, <String, Object?>{
          'text': text.trim(),
        }),
        searchId: id,
        clear: () => search(''),
      );

/// "ServerLevel.tick" with its package in quiet ink.
class MethodName extends StatelessWidget {
  const MethodName(this.method, {this.styles = const <BoxStyle>[], super.key});

  final String method;
  final List<BoxStyle> styles;

  static const BoxStyle _name = BoxStyle(
    whiteSpace: WhiteSpace.nowrap,
    shrink: 0,
    maxWidth: Length.full,
    overflowX: BoxOverflow.hidden,
    ellipsis: true,
    display: BoxDisplay.block,
  );
  static const BoxStyle _package = BoxStyle(
    fontSize: Length.rem(.75),
    shrink: 1,
  );
  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.baseline,
    columnGap: Length.px(8),
    minWidth: Length.zero,
    overflowX: BoxOverflow.hidden,
  );

  @override
  Widget build(BuildContext context) {
    final FrameName name = splitFrame(method);
    return StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[_line],
      children: <Widget>[
        StyledBox.text(name.short, styles: <BoxStyle>[_name, ...styles]),
        if (name.package.isNotEmpty)
          StyledBox.text(
            name.package,
            styles: <BoxStyle>[
              oneLine,
              _package,
              BoxStyle(color: WorkColors.of(context).muted),
            ],
          ),
      ],
    );
  }
}

/// A share in percent with its length beside it.
class ShareCell extends StatelessWidget {
  const ShareCell(this.percent, {super.key});

  final double percent;

  static const BoxStyle _text = BoxStyle(
    width: Length.px(46),
    shrink: 0,
    textAlign: TextAlign.end,
    tabularFigures: true,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[
      BoxStyle(
        display: BoxDisplay.flex,
        align: BoxAlign.center,
        columnGap: Length.px(8),
      ),
    ],
    children: <Widget>[
      StyledBox(
        tag: BoxTag.span,
        styles: const <BoxStyle>[_text],
        children: <Widget>[
          StyledBox.text(
            profilerPercentText(percent),
            reading: BoxReading.ofText,
          ),
        ],
      ),
      WorkMeter(percent / 100, width: 64),
    ],
  );

  /// The column that it stands in.
  static const double width = 122;
}

/// A plugin with the colour that it has in the bar of all of them.
class OwnerName extends StatelessWidget {
  const OwnerName(this.name, this.part, {super.key});

  final String name;
  final SharePart? part;

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minWidth: Length.zero,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[_line],
    children: <Widget>[
      if (part case final SharePart part) SeriesSwatch(part.color),
      StyledBox.text(name, styles: const <BoxStyle>[oneLine]),
    ],
  );
}
