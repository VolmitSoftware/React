import 'package:arcane_ui/arcane_ui.dart';

/// A box whose content depends on its width, and is built again only when
/// what [pick] makes of the width changes.
class Measured<T> extends StatefulWidget {
  const Measured({
    required this.id,
    required this.pick,
    required this.builder,
    this.styles = const <BoxStyle>[],
    super.key,
  });

  final String id;

  /// Gets null while the box is not on the page yet.
  final T Function(double? width) pick;
  final Widget Function(BuildContext context, T value) builder;
  final List<BoxStyle> styles;

  @override
  State<Measured<T>> createState() => _MeasuredState<T>();
}

class _MeasuredState<T> extends State<Measured<T>> {
  late VoidCallback _stop;
  double? _width;
  late T _value;

  @override
  void initState() {
    _value = widget.pick(null);
    _follow();
  }

  @override
  void didUpdateWidget(Measured<T> oldWidget) {
    _value = widget.pick(_width);
    if (widget.id == oldWidget.id) return;
    _stop();
    _follow();
  }

  @override
  void dispose() => _stop();

  void _follow() => _stop = PageWindow.of(context).onSize(widget.id, _measure);

  void _measure() {
    if (!mounted) return;
    final double? width = PageWindow.of(context).areaOf(widget.id)?.width;
    // A box that is hidden for now has no width, and keeps what it shows.
    if (width == null || width == 0 || width == _width) return;
    _width = width;
    final T next = widget.pick(width);
    if (next != _value) setState(() => _value = next);
  }

  @override
  Widget build(BuildContext context) => StyledBox(
    id: widget.id,
    styles: widget.styles,
    children: <Widget>[widget.builder(context, _value)],
  );
}
