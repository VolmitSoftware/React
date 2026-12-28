import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/layout_store.dart';
import '../state/notifier.dart';
import '../ui/follow.dart';
import 'dock_panel.dart';
import 'frame_state.dart';
import 'notice_strip.dart';
import 'page_footer.dart';
import 'page_keys.dart';
import 'place_content.dart';
import 'place_focus.dart';
import 'place_header.dart';
import 'place_names.dart';
import 'place_view.dart';
import 'side_column.dart';
import 'stage.dart';
import 'toolbar.dart';

/// The bars, columns and content of the page. A change of a value never
/// builds the frame again, only what is open and how wide it is.
class PageFrame extends StatefulWidget {
  const PageFrame({super.key});

  static const double _sideMost = 560;
  static const double _dockLeast = 280;

  @override
  State<PageFrame> createState() => _PageFrameState();
}

typedef _Open = ({
  FrameFit fit,
  bool servers,
  bool side,
  bool sideDrawer,
  PlaceModel? model,
  Object? dockState,
  bool dock,
  bool dockDrawer,
});

class _PageFrameState extends State<PageFrame> {
  final List<VoidCallback> _stops = <VoidCallback>[];

  @override
  void dispose() {
    for (final VoidCallback stop in _stops) {
      stop();
    }
  }

  void _followWindow(ReactConsole console) {
    if (_stops.isNotEmpty) return;
    final PageWindow window = PageWindow.of(context);
    void fit() => console.frame.fit = FrameFit.of(window.width);
    final PlaceFocus focus = PlaceFocus(
      console,
      window,
      tabs: () => switch (console.stage.shown) {
        final ShownPlace shown =>
          shown.view.header(context, shown.model).tabs.length,
        ShownProblem() => 0,
      },
    );
    _stops
      ..add(focus.dispose)
      ..add(window.onResize(fit))
      ..add(
        window.onKey(
          (KeyPress press) =>
              WorkShortcuts(pageShortcuts(context, console)).handle(press),
        ),
      );
    fit();
  }

  _Open _look(ReactConsole console) {
    final FrameState frame = console.frame;
    final Shown shown = console.stage.shown;
    final ShownPlace? place = shown is ShownPlace ? shown : null;
    final DockView? dock = dockOf(context, console);
    return (
      fit: frame.fit,
      servers: console.fleet.sessions.isNotEmpty,
      side: frame.sideShows,
      sideDrawer: frame.sideDrawer,
      model: dock == null ? null : place!.model,
      dockState: place?.model.dockState,
      dock: dock != null && frame.dockShows(dock),
      dockDrawer: frame.dockDrawer,
    );
  }

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    _followWindow(console);
    return StyledBox(
      children: <Widget>[
        const _SkipLink(),
        const _PlaceStatus(),
        Follow<PlaceModel?>(
          of: <Watchable>[console.stage],
          pick: () => switch (console.stage.shown) {
            final ShownPlace shown => shown.model,
            ShownProblem() => null,
          },
          builder: (BuildContext context, PlaceModel? model) {
            final Widget? column = switch (console.stage.shown) {
              final ShownPlace shown => DockColumn(
                key: ValueKey<PlaceModel>(shown.model),
                shown,
              ),
              ShownProblem() => null,
            };
            return Follow<_Open>(
              of: <Watchable>[
                console.frame,
                console.layout,
                console.fleet,
                ?model,
                ...?model?.watches,
              ],
              pick: () => _look(console),
              builder: (BuildContext context, _Open open) =>
                  _frame(context, console, open, column),
            );
          },
        ),
      ],
    );
  }

  Widget _frame(
    BuildContext context,
    ReactConsole console,
    _Open open,
    Widget? column,
  ) {
    final LayoutStore layout = console.layout;
    final FrameState frame = console.frame;
    final DockView? dock = dockOf(context, console);
    return WorkFrame(
      toolbar: const Toolbar(),
      notice: const NoticeStrip(),
      side: !open.servers
          ? null
          : WorkPane(
              label: reactorText(SharedText.pageFleetServers),
              width: layout.sideWidth,
              max: PageFrame._sideMost,
              coversBelow: FrameFit.phoneBelow,
              open: layout.sideOpen,
              drawer: open.sideDrawer,
              opener: sideToggle,
              onDrawer: (bool shows) => frame.sideDrawer = shows,
              onResized: (double width) => layout.sideWidth = width,
              child: const SideColumn(),
            ),
      dock: dock == null
          ? null
          : WorkPane(
              label: dock.title,
              width: layout.dockWidth(dock.id),
              min: PageFrame._dockLeast,
              max: PageFrame._sideMost,
              asTab: true,
              tabBelow: FrameFit.phoneBelow,
              coversBelow: FrameFit.narrowBelow,
              open: open.fit != FrameFit.wide || open.dock,
              drawer: open.dockDrawer,
              opener: frame.openedRow,
              onDrawer: (bool _) {
                // A window that grows closes the drawer too, and leaves the
                // pick alone.
                if (frame.dockDrawer) frame.hideDock(dock);
              },
              onResized: (double width) => layout.setDockWidth(dock.id, width),
              child: column!,
            ),
      content: const PlaceContent(),
      footer: const PageFooter(),
    );
  }
}

/// The first stop of the Tab key. It is out of sight until it has the focus.
class _SkipLink extends StatelessWidget {
  const _SkipLink();

  static const BoxStyle _place = BoxStyle(
    position: BoxPosition.fixed,
    top: Length.px(6),
    start: Length.px(6),
    layer: 60,
    cursor: BoxCursor.pointer,
    shift: Shift(y: Length.px(-60)),
    on: <BoxOn>[BoxOn(BoxWhen.focused, BoxStyle(shift: Shift()))],
  );

  @override
  Widget build(BuildContext context) {
    final PageWindow window = PageWindow.of(context);
    final WorkColors c = WorkColors.of(context);
    return StyledBox.text(
      reactorText(SharedText.shellSkipToContent),
      tag: BoxTag.button,
      onTap: () => window.focus(placeTitle),
      styles: <BoxStyle>[
        _place,
        BoxStyle(
          padding: const Insets.symmetric(
            vertical: Length.px(8),
            horizontal: Length.px(12),
          ),
          corners: const BoxCorners.all(Length.px(4)),
          background: c.accent,
          color: c.onAccent,
          weight: 600,
        ),
      ],
    );
  }
}

/// Tells a screen reader where a link or a key has led.
class _PlaceStatus extends StatefulWidget {
  const _PlaceStatus();

  @override
  State<_PlaceStatus> createState() => _PlaceStatusState();
}

class _PlaceStatusState extends State<_PlaceStatus> {
  String? _first;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<String>(
      of: <Watchable>[console.stage],
      pick: () => placeOf(
        placeName(console.stage.shown.place, server: console.stage.server),
        console.stage.server,
      ),
      builder: (BuildContext context, String now) {
        // Where the page starts is said by its title.
        _first ??= now;
        return StyledBox(
          semantics: const BoxSemantics(role: BoxRole.status),
          styles: const <BoxStyle>[BoxStyle.spokenOnly],
          children: <Widget>[if (now != _first) TextRun(now)],
        );
      },
    );
  }
}
