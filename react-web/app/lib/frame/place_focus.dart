import 'dart:async';
import 'dart:math' as math;

import 'package:arcane_ui/arcane_ui.dart' show PageWindow;
import 'package:arcane_ui/workbench.dart' show WorkFrame;

import '../console.dart';
import '../state/notifier.dart';
import 'frame_state.dart';
import 'place_content.dart' show saveBar;
import 'place_header.dart';
import 'place_view.dart';
import 'stage.dart';

/// The title of the dock where it is a column or a drawer.
const String dockTitle = 'dock-title';

/// Keeps the keyboard in the page when what it was on goes away with a place
/// or behind a dock.
final class PlaceFocus {
  PlaceFocus(this._console, this._window, {required this._tabs})
    : _key = _keyOf(_console.stage.shown),
      _address = _console.route.place.address,
      _tab = _console.frame.dockTab,
      _drawer = _console.frame.dockDrawer {
    _console.stage.addListener(_onStage);
    _console.frame.addListener(_onFrame);
    _console.messages.onAction = _stay;
    _hear();
  }

  final ReactConsole _console;
  final PageWindow _window;

  /// How many tabs the place has besides the one of its dock.
  final int Function() _tabs;
  Object _key;
  Uri _address;
  bool _tab;
  bool _drawer;

  /// The row that led away from each address, for the way back.
  final Map<Uri, String> _rows = <Uri, String>{};

  /// What tells that the header changes.
  List<Watchable> _heard = const <Watchable>[];

  FrameState get _frame => _console.frame;

  void _hear() {
    for (final Watchable each in _heard) {
      each.removeListener(_onHeader);
    }
    _heard = switch (_console.stage.shown) {
      ShownPlace(:final PlaceModel model) => <Watchable>[
        model,
        ...model.watches,
      ],
      ShownProblem() => const <Watchable>[],
    };
    for (final Watchable each in _heard) {
      each.addListener(_onHeader);
    }
  }

  /// A button goes with what it was for, as Save does with the last edit.
  void _onHeader() {
    if (_window.holdsFocus(placeHead) || _window.holdsFocus(saveBar)) {
      _stay();
    }
  }

  void _stay() => _afterwards(() {
    if (!_window.hasFocus) _window.focus(placeTitle);
  });

  void dispose() {
    _console.messages.onAction = null;
    for (final Watchable each in _heard) {
      each.removeListener(_onHeader);
    }
    _console.stage.removeListener(_onStage);
    _frame.removeListener(_onFrame);
  }

  static Object _keyOf(Shown shown) => switch (shown) {
    ShownPlace(:final Object model) => model,
    ShownProblem(:final Object place, :final PlaceProblem problem) => (
      place,
      problem,
    ),
  };

  void _onStage() {
    final Object key = _keyOf(_console.stage.shown);
    final Uri before = _address;
    _address = _console.route.place.address;
    if (key == _key) {
      if (before != _address) _afterwards(_catch);
      return;
    }
    _key = key;
    _hear();
    // The old place is still there. A field in it takes what was typed when it
    // loses the focus, but not when it is taken away.
    if (_window.holdsFocus(WorkFrame.workId) ||
        _window.holdsFocus(WorkFrame.dockId)) {
      _window.focus(placeTitle);
    }
    final bool opened = _console.route.opened;
    if (opened) {
      if (_frame.openedRow case final String row) _rows[before] = row;
    }
    _frame.openedRow = null;
    final String? row = opened ? null : _rows[_address];
    _afterwards(() {
      if (_window.hasFocus && !_window.holdsFocus(placeTitle)) return;
      _focusRow(row);
    });
  }

  /// The focus was in details that went away with a pick.
  void _catch() {
    if (_window.hasFocus) return;
    if (_frame.dockTab) {
      _window.focus(_dockTab);
    } else {
      _focusRow(_frame.openedRow);
    }
  }

  /// Runs [then] once the page shows the change. What follows the same
  /// notifier asks for its builds later than this.
  void _afterwards(void Function() then) =>
      scheduleMicrotask(() => _window.afterBuild(then));

  void _onFrame() {
    final bool tab = _frame.dockTab;
    final bool drawer = _frame.dockDrawer;
    if (tab != _tab) {
      _tab = tab;
      _afterwards(() {
        // A row that hides under the dock still has it for a moment.
        if (_window.hasFocus &&
            (_window.holdsFocus(placeTabs) ||
                !_window.holdsFocus(WorkFrame.workId))) {
          return;
        }
        tab ? _window.focus(_dockTab) : _focusRow(_frame.openedRow);
      });
    }
    if (drawer != _drawer) {
      _drawer = drawer;
      // Not on its first button, whose hint would take the first Escape.
      if (drawer) {
        _afterwards(() => scheduleMicrotask(() => _window.focus(dockTitle)));
      }
    }
  }

  /// It is the last tab, after one for the content where that has none.
  String get _dockTab => '$placeTabs-${math.max(1, _tabs())}';

  void _focusRow(String? row) {
    if (row != null) _window.focus(row);
    if (row == null || !_window.holdsFocus(row)) _window.focus(placeTitle);
  }
}
