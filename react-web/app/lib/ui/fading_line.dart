import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

/// Lets a line that scrolls fade out where there is more of it.
class FadingLine extends StatefulWidget {
  const FadingLine({required this.id, required this.child, super.key});

  /// The box in [child] that scrolls.
  final String id;
  final Widget child;

  @override
  State<FadingLine> createState() => _FadingLineState();
}

class _FadingLineState extends State<FadingLine> {
  late final PageWindow _window = PageWindow.of(context);
  VoidCallback? _sizeEnds;
  VoidCallback? _scrollEnds;
  bool _left = false;
  bool _right = false;

  @override
  void initState() {
    _sizeEnds = _window.onSize(widget.id, _look);
  }

  @override
  void didUpdateWidget(FadingLine oldWidget) => _window.afterBuild(_look);

  @override
  void dispose() {
    _sizeEnds?.call();
    _scrollEnds?.call();
  }

  void _look() {
    if (!mounted) return;
    final PageScroll? line = _window.scrollOf(widget.id);
    if (line == null) return;
    _scrollEnds ??= line.follow(_look);
    // A line that begins at the right counts below zero.
    final double left = WorkReading.isRightToLeft(context)
        ? line.maxX + line.x
        : line.x;
    final bool moreLeft = left > 1;
    final bool moreRight = line.maxX - left > 1;
    if (moreLeft == _left && moreRight == _right) return;
    setState(() {
      _left = moreLeft;
      _right = moreRight;
    });
  }

  static const Color _seen = Color(0xff000000);
  static const Color _gone = Color(0x00000000);

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: <BoxStyle>[
      _line,
      if (_left || _right)
        BoxStyle(
          mask: <BoxFill>[
            LinearFill(90, <ColorStop>[
              ColorStop(_left ? _gone : _seen, Length.zero),
              const ColorStop(_seen, Length.px(36)),
              const ColorStop(
                _seen,
                Length.sum(<Length>[Length.percent(100), Length.px(-36)]),
              ),
              ColorStop(_right ? _gone : _seen, const Length.percent(100)),
            ]),
          ],
        ),
    ],
    children: <Widget>[widget.child],
  );

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    alignSelf: BoxAlign.stretch,
    minWidth: Length.zero,
  );
}
