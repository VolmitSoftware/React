import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

/// From the edge of a place or a dock to its rows. With the room inside of a
/// row their text begins under the title.
const double rowInset = 4;

/// From the same edge to what stands in no row, on the line of their text.
const double textInset = WorkSize.inset;

/// The widest that settings get, so that a value stays near its name.
const double settingsWidth = 720;

/// Scrolls the content of a place or a dock, which begins at the start side.
class PlaceScroll extends StatelessWidget {
  const PlaceScroll({
    required this.child,
    this.id,
    this.width,
    this.flush = false,
    this.centred = false,
    super.key,
  });

  final Widget child;
  final String? id;

  /// The widest that the content gets.
  final double? width;

  /// For settings alone, whose stripes reach the edge.
  final bool flush;

  /// In the middle of a page that has nothing else.
  final bool centred;

  @override
  Widget build(BuildContext context) => WorkScroll(
    id: id,
    padding: flush ? 0 : rowInset,
    maxWidth: centred ? width : null,
    child: centred
        ? StyledBox(
            styles: const <BoxStyle>[_middle],
            children: <Widget>[child],
          )
        : width == null
        ? child
        : StyledBox(
            styles: <BoxStyle>[
              BoxStyle(width: Length.full, maxWidth: Length.px(width!)),
            ],
            children: <Widget>[child],
          ),
  );

  static const BoxStyle _middle = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    justify: BoxAlign.center,
    grow: 1,
    padding: Insets.only(bottom: Length.percent(12)),
    // The keys of a phone cover the lower half.
    on: <BoxOn>[
      BoxOn(BoxWhen.atMost(WorkSize.narrow), BoxStyle(justify: BoxAlign.start)),
    ],
  );
}

/// For settings among rows: their stripes reach the edge, so that their names
/// stand on the line of the rows.
const BoxStyle toTheEdge = BoxStyle(
  margin: Insets.symmetric(horizontal: Length.px(-rowInset)),
);

/// The settings and facts of a dock.
class DockProperties extends StatelessWidget {
  const DockProperties({required this.children, super.key});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[toTheEdge],
    children: <Widget>[WorkProperties(children: children)],
  );
}
