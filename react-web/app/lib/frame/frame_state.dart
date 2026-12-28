import '../state/layout_store.dart';
import '../state/notifier.dart';
import 'place_view.dart';

/// How much room the window gives to the parts of the frame.
enum FrameFit {
  /// One column. The servers are a drawer, the dock is a tab of the content.
  phone,

  /// The dock is a drawer.
  narrow,
  wide;

  static const double phoneBelow = 760;
  static const double narrowBelow = 1080;

  static FrameFit of(double width) => width <= 0 || width > narrowBelow
      ? wide
      : width > phoneBelow
      ? narrow
      : phone;
}

/// What of the frame is open in this visit. What a person keeps for the next
/// one is in [LayoutStore].
final class FrameState extends Notifier {
  FrameState(this._layout);

  final LayoutStore _layout;
  FrameFit _fit = FrameFit.wide;
  bool _side = false;
  bool _dock = false;
  bool _dockTab = false;
  bool _search = false;
  bool _shortcuts = false;
  bool _measured = false;

  /// The dock that the first address asks for, before the page is measured.
  String? _early;

  /// The server whose details stood beside the list of servers when it was
  /// last on screen. They are there again when it comes back.
  String? listDetails;

  /// The id of the row that a person has opened last on this place. The focus
  /// comes back to it.
  String? openedRow;

  FrameFit get fit => _fit;

  /// The page tells it with each change of the window.
  set fit(FrameFit fit) {
    _set(_fit != fit, () {
      _fit = fit;
      _side = false;
      _dock = false;
      _dockTab = false;
    });
    final String? early = _early;
    _measured = true;
    _early = null;
    if (early != null) showDock(early);
  }

  /// The side column over the content, in a window too narrow for it.
  bool get sideDrawer => _side;

  set sideDrawer(bool open) => _set(_side != open, () => _side = open);

  /// The dock over the content.
  bool get dockDrawer => _dock;

  set dockDrawer(bool open) => _set(_dock != open, () => _dock = open);

  /// Whether the dock is the chosen tab of the content, on a phone.
  bool get dockTab => _dockTab;

  set dockTab(bool chosen) => _set(_dockTab != chosen, () => _dockTab = chosen);

  bool get searchOpen => _search;

  set searchOpen(bool open) => _set(_search != open, () => _search = open);

  bool get shortcutsOpen => _shortcuts;

  set shortcutsOpen(bool open) =>
      _set(_shortcuts != open, () => _shortcuts = open);

  /// Whether the servers are on screen.
  bool get sideShows => _fit == FrameFit.phone ? _side : _layout.sideOpen;

  void toggleSide() {
    if (_fit == FrameFit.phone) {
      sideDrawer = !_side;
    } else {
      _layout.sideOpen = !_layout.sideOpen;
    }
  }

  /// Whether [dock] is on screen.
  bool dockShows(DockView dock) => switch (_fit) {
    FrameFit.phone => _dockTab,
    FrameFit.narrow => _dock,
    FrameFit.wide => dock.byRow || _layout.dockOpen(dock.id, otherwise: true),
  };

  /// Brings the dock [id] on screen, after a pick in the content whose details
  /// it has.
  void showDock(String id) {
    if (!_measured) _early = id;
    switch (_fit) {
      case FrameFit.phone:
        dockTab = true;
      case FrameFit.narrow:
        dockDrawer = true;
      case FrameFit.wide:
        if (!_layout.dockOpen(id, otherwise: true)) {
          _layout.setDockOpen(id, true);
        }
    }
  }

  void hideDock(DockView dock) {
    _set(_dock || _dockTab, () {
      _dock = false;
      _dockTab = false;
    });
    if (dock.byRow) {
      dock.onClose?.call();
    } else if (_fit == FrameFit.wide) {
      _layout.setDockOpen(dock.id, false);
    }
  }

  /// Another place came on screen.
  void arrive() => _set(_side || _dock || _dockTab, () {
    _side = false;
    _dock = false;
    _dockTab = false;
  });

  void _set(bool changes, void Function() change) {
    if (!changes) return;
    change();
    notifyListeners();
  }
}
