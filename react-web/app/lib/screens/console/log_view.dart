import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../state/grants.dart';
import '../../ui/ui.dart';
import 'command_field.dart';
import 'console_model.dart';
import 'log_block.dart';
import 'log_lines.dart';
import 'log_model.dart';

/// The log and under it the row for a command. It follows the end of the log
/// while the person stands there.
class LogView extends StatefulWidget {
  const LogView(this.model, {super.key});

  final ConsoleModel model;

  /// The box that scrolls.
  static const String logId = 'log';
  static const String searchId = 'log-search';

  /// How far from the end still counts as there, in pixels.
  static const double near = 24;

  @override
  State<LogView> createState() => _LogViewState();
}

class _LogViewState extends State<LogView> {
  late final LogModel _log = widget.model.log;
  late int _jump = _log.jump;
  late int _toEnd = _log.toEnd;
  late final PageWindow _window;
  VoidCallback? _scrollEnds;
  late final VoidCallback _sizeEnds;
  bool _atEnd = true;
  bool _waits = false;

  /// Where the log stood when it was last looked at.
  double _y = 0;

  /// The number of the first line that came while the person was elsewhere.
  int _seen = 0;

  @override
  void initState() {
    _log.addListener(_onLog);
    _window = PageWindow.of(context);
    _sizeEnds = _window.onSize(LogView.logId, _settle);
  }

  @override
  void dispose() {
    _log.removeListener(_onLog);
    _scrollEnds?.call();
    _sizeEnds();
  }

  void _onLog() {
    if (mounted) setState(() {});
  }

  /// Once what was built is on screen.
  void _settleSoon() {
    if (_waits) return;
    _waits = true;
    _window.afterBuild(() {
      _waits = false;
      _settle();
    });
  }

  void _settle() {
    if (!mounted) return;
    final PageScroll? scroll = _window.scrollOf(LogView.logId);
    if (scroll == null) return;
    _scrollEnds ??= scroll.follow(_look);
    if (_log.toEnd != _toEnd) {
      _toEnd = _log.toEnd;
      if (!_atEnd) setState(() => _atEnd = true);
    }
    if (_log.jump != _jump) {
      _jump = _log.jump;
      _atEnd = false;
      _window.reveal(LogBlockView.hitId, nearest: true);
    } else if (_atEnd) {
      _goToEnd(scroll);
      return;
    }
    _look();
  }

  void _goToEnd(PageScroll scroll) {
    scroll.moveTo(y: scroll.maxY);
    _y = scroll.y;
    _seen = _log.lines.end;
  }

  void _look() {
    if (!mounted) return;
    final PageScroll? scroll = _window.scrollOf(LogView.logId);
    if (scroll == null) return;
    final bool atEnd = scroll.y >= scroll.maxY - LogView.near;
    final bool wentUp = scroll.y < _y;
    _y = scroll.y;
    if (_atEnd && !atEnd && !wentUp) {
      // The end moved away under the person, as when the letters load.
      _goToEnd(scroll);
      return;
    }
    if (atEnd) _seen = _log.lines.end;
    if (atEnd != _atEnd) setState(() => _atEnd = atEnd);
  }

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    basis: Length.zero,
    minWidth: Length.zero,
    minHeight: Length.zero,
  );
  static const BoxStyle _stage = BoxStyle(position: BoxPosition.relative);
  static const BoxStyle _scroll = BoxStyle(
    overflowY: BoxOverflow.auto,
    overflowX: BoxOverflow.hidden,
    padding: Insets.symmetric(vertical: Length.px(6)),
    fontSize: Length.rem(.75),
    leading: 1.5,
  );
  static const BoxStyle _over = BoxStyle(
    position: BoxPosition.absolute,
    bottom: Length.px(10),
    left: Length.zero,
    right: Length.zero,
    display: BoxDisplay.flex,
    justify: BoxAlign.center,
    catchesPointer: false,
  );
  static const BoxStyle _pressable = BoxStyle(
    display: BoxDisplay.flex,
    catchesPointer: true,
    corners: BoxCorners.all(Length.px(6)),
  );

  @override
  Widget build(BuildContext context) {
    _settleSoon();
    final WorkColors c = WorkColors.of(context);
    final Widget? instead = _instead();
    final int fresh = _atEnd ? 0 : _log.lines.since(_seen);
    return StyledBox(
      styles: const <BoxStyle>[_column],
      children: <Widget>[
        StyledBox(
          styles: const <BoxStyle>[_column, _stage],
          children: <Widget>[
            StyledBox(
              id: LogView.logId,
              tabIndex: 0,
              semantics: BoxSemantics(
                role: BoxRole.log,
                label: reactorText(OperateText.logTab),
              ),
              styles: <BoxStyle>[
                _column,
                _scroll,
                BoxStyle(background: c.editor),
              ],
              children: <Widget>[
                if (instead != null)
                  instead
                else
                  for (final LogBlock block in _log.lines.blocks)
                    LogBlockView.kept(
                      block,
                      query: _log.query,
                      hit: block.holds(_log.hit) ? _log.hit : null,
                    ),
              ],
            ),
            if (!_atEnd && instead == null)
              StyledBox(
                styles: const <BoxStyle>[_over],
                children: <Widget>[
                  StyledBox(
                    styles: <BoxStyle>[
                      _pressable,
                      BoxStyle(background: c.panel),
                    ],
                    children: <Widget>[
                      Button.outline(
                        label: fresh == 0
                            ? reactorText(OperateText.logToEnd)
                            : countedText(
                                fresh,
                                OperateText.logOneNew,
                                OperateText.logNew,
                              ),
                        icon: ArcaneIcon.arrowDown(size: IconSize.sm),
                        onPressed: _log.goToEnd,
                      ),
                    ],
                  ),
                ],
              ),
          ],
        ),
        CommandField(widget.model),
      ],
    );
  }

  /// What stands in the middle while there are no lines to show.
  Widget? _instead() {
    if (_log.grant is Refused) {
      return NotAllowed(reactorText(OperateText.logNeedsRight));
    }
    if (_log.lines.count == 0) {
      if (_log.error case final Object error when !_log.loading) {
        return FailedArea(
          title: reactorText(OperateText.logLoadFailed),
          error: error,
          retry: () async => _log.retry(),
        );
      }
      if (!_log.answered) {
        return WorkLoading(reactorText(OperateText.logsLoadingHistory));
      }
      return WorkEmpty(
        title: reactorText(
          _log.cleared ? OperateText.logNoneSinceClear : OperateText.logEmpty,
        ),
      );
    }
    if (_log.lines.shown.isNotEmpty) return null;
    return NoneFound(
      _log.query,
      title: _log.query.trim().isEmpty
          ? reactorText(
              _log.levels == LogShown.errors
                  ? OperateText.logNoErrors
                  : OperateText.logNoProblems,
            )
          : reactorText(OperateText.logNoHit, <String, Object?>{
              'text': _log.query.trim(),
            }),
      searchId: LogView.searchId,
      clear: _log.showAll,
    );
  }
}
