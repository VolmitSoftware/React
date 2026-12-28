import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/notifier.dart';
import '../ui/follow.dart';
import '../ui/place_scroll.dart';
import '../ui/nothing.dart';
import 'frame_state.dart';
import 'place_focus.dart';
import 'place_view.dart';
import 'stage.dart';

/// What the dock of the place holds. It fades when its title changes to that
/// of another object.
class PlaceDock extends StatelessWidget {
  const PlaceDock(this.shown, {super.key});

  final ShownPlace shown;

  @override
  Widget build(BuildContext context) {
    final PlaceModel model = shown.model;
    return Follow<Object?>(
      of: <Watchable>[model, ...model.watches],
      pick: () => model.dockState,
      builder: (BuildContext context, Object? state) {
        final DockView? dock = shown.view.dock(context, model);
        return dock == null
            ? nothing
            : WorkFade(show: (model, state), child: dock.child);
      },
    );
  }
}

/// The column with the dock: its title, its tools and what it holds.
class DockColumn extends StatelessWidget {
  const DockColumn(this.shown, {super.key});

  final ShownPlace shown;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final PlaceModel model = shown.model;
    final Widget held = PlaceDock(shown);
    return Follow<(Object?, bool)>(
      of: <Watchable>[model, ...model.watches, console.frame],
      pick: () => (model.dockState, console.frame.fit == FrameFit.wide),
      builder: (BuildContext context, (Object?, bool wide) now) {
        final DockView? dock = shown.view.dock(context, model);
        if (dock == null) return nothing;
        return StyledBox(
          styles: const <BoxStyle>[_column],
          children: <Widget>[
            WorkBar.header(
              middle: StyledBox(
                id: dockTitle,
                tag: BoxTag.h2,
                tabIndex: -1,
                title: dock.title,
                styles: const <BoxStyle>[_title],
                children: <Widget>[TextRun(dock.title)],
              ),
              end: <Widget>[
                ...dock.tools,
                // A drawer covers the button in the header that does the same.
                if (dock.byRow || !now.$2)
                  IconButton(
                    icon: ArcaneIcon.x(size: IconSize.sm),
                    tooltip: reactorText(SharedText.frameHideDetails),
                    onPressed: () => console.frame.hideDock(dock),
                  ),
              ],
            ),
            PlaceScroll(child: held),
          ],
        );
      },
    );
  }

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    minWidth: Length.zero,
    minHeight: Length.zero,
  );
  static const BoxStyle _title = BoxStyle(
    display: BoxDisplay.block,
    margin: Insets.zero,
    minWidth: Length.zero,
    fontSize: Length.rem(.8125),
    weight: 600,
    whiteSpace: WhiteSpace.nowrap,
    overflowX: BoxOverflow.hidden,
    ellipsis: true,
    padding: Insets.symmetric(horizontal: Length.px(4)),
  );
}
