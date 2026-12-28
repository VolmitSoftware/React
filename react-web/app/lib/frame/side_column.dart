import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../routes/place.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../ui/follow.dart';
import '../ui/nothing.dart';
import 'go_to.dart';
import 'place_rows.dart';
import 'server_rows.dart';

/// From this many servers on the list can be searched.
const int _searchFrom = 9;

/// The servers, and under them the places of the one that shows.
class SideColumn extends StatefulWidget {
  const SideColumn({super.key});

  @override
  State<SideColumn> createState() => _SideColumnState();
}

class _SideColumnState extends State<SideColumn> {
  String _query = '';
  double _most = 0;
  VoidCallback? _stop;

  void _find(String query) => setState(() => _query = query);

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final PageWindow window = PageWindow.of(context);
    _stop?.call();
    _stop = window.onResize(() {
      final double most = _mostOf(window);
      if (most != _most) setState(() => _most = most);
    });
    _most = _mostOf(window);
  }

  @override
  void dispose() {
    _stop?.call();
    super.dispose();
  }

  /// About a third of the window, and cut through the middle of a row, so
  /// that it shows that there are more servers.
  static double _mostOf(PageWindow window) {
    final double row = window.hovers ? WorkSize.row : 44;
    final int rows = ((window.height * 0.35 - row) / row).floor().clamp(2, 99);
    return row + 8 + (rows + 0.5) * row;
  }

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return StyledBox(
      styles: const <BoxStyle>[_column],
      children: <Widget>[
        Follow<bool>(
          of: <Watchable>[console.fleet],
          pick: () => console.fleet.sessions.length >= _searchFrom,
          builder: (BuildContext context, bool many) => many
              ? WorkSearch(
                  id: 'side-search',
                  label: reactorText(SharedText.frameSearchServers),
                  clearLabel: reactorText(SharedText.frameClear),
                  value: _query,
                  onChanged: _find,
                )
              : nothing,
        ),
        Follow<String?>(
          of: <Watchable>[console.stage],
          pick: () => console.stage.server?.key,
          builder: (BuildContext context, String? _) {
            final ServerSession? server = console.stage.server;
            return StyledBox(
              styles: const <BoxStyle>[_islands],
              children: <Widget>[
                _Island(
                  // Two lists share the column, one may have all of it.
                  most: server == null
                      ? const Length.percent(100)
                      : Length.px(_most),
                  heading: WorkHeading(
                    reactorText(SharedText.pageFleetServers),
                    actions: <Widget>[_pairButton(console)],
                  ),
                  child: ServerRows(query: _query),
                ),
                if (server != null)
                  WorkFade(show: 'places', child: PlaceRows(server)),
              ],
            );
          },
        ),
      ],
    );
  }

  static Widget _pairButton(ReactConsole console) => IconButton(
    icon: ArcaneIcon.plus(size: IconSize.sm),
    size: ButtonSize.iconSm,
    tooltip: reactorText(SharedText.pairTitle),
    href: console.route.href(const PairPlace()),
    onNavigate: (Uri _) => openPlace(console, const PairPlace()),
  );

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(WorkSize.gap),
    grow: 1,
    minHeight: Length.zero,
    padding: Insets.all(Length.px(WorkSize.gap)),
  );
  static const BoxStyle _islands = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(WorkSize.gap),
    grow: 1,
    shrink: 1,
    basis: Length.zero,
    minHeight: Length.zero,
    overflowY: BoxOverflow.auto,
  );
}

/// A box with a heading over rows that scroll once they take more than
/// [most].
class _Island extends StatelessWidget {
  const _Island({
    required this.most,
    required this.heading,
    required this.child,
  });

  final Length most;
  final Widget heading;
  final Widget child;

  static const BoxStyle _box = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
    minHeight: Length.zero,
    corners: BoxCorners.all(Length.px(4)),
    padding: Insets.all(Length.px(4)),
    overflowY: BoxOverflow.hidden,
  );
  static const BoxStyle _rows = BoxStyle(
    minHeight: Length.zero,
    shrink: 1,
    overflowY: BoxOverflow.auto,
    overflowX: BoxOverflow.hidden,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: <BoxStyle>[
      _box,
      BoxStyle(maxHeight: most, background: WorkColors.of(context).panel),
    ],
    children: <Widget>[
      heading,
      StyledBox(
        id: 'side-servers',
        styles: const <BoxStyle>[_rows],
        children: <Widget>[child],
      ),
    ],
  );
}
