/// What a place gives to the frame: a model that lives as long as its server
/// is saved, and a view that says what stands in the header, the middle and
/// the dock. The frame draws all three.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../routes/place.dart';
import '../state/grants.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';

abstract class PlaceModel extends Notifier {
  /// Runs each time the place comes on screen or its address changes.
  void open(covariant Place place);

  /// It left the screen. Polling stops, texts and picks stay.
  void close();

  /// What besides the model itself tells when header or dock change.
  List<Watchable> get watches => const <Watchable>[];

  /// A record of everything that the header shows.
  Object? get headerState;

  /// A record of what decides whether there is a dock and what its title is.
  Object? get dockState => null;
}

abstract class PlaceView<M extends PlaceModel> {
  const PlaceView();

  M create(ReactConsole console, ServerSession? server);
  HeaderView header(BuildContext context, M model);

  /// Built once per place and server. Its parts follow what they show.
  Widget body(BuildContext context, M model);

  /// Null while the place has none.
  DockView? dock(BuildContext context, M model) => null;

  /// The keys of this place, for the page and the dialog that lists them.
  List<WorkShortcut> shortcuts(M model) => const <WorkShortcut>[];
}

final class HeaderView {
  const HeaderView({
    required this.title,
    this.lead = const <Widget>[],
    this.counts = const <Widget>[],
    this.back,
    this.tabs = const <HeaderTab>[],
    this.tab,
    this.onTab,
    this.content,
    this.controls = const <Widget>[],
    this.menu,
    this.secondary,
    this.primary,
    this.saves = false,
    this.tools = const <HeaderAction>[],
    this.more = const <ArcaneMenuItem>[],
    this.readAt,
    this.stale,
    this.foldsBelow = WorkSize.narrow,
    this.tabsBelow = 0,
  });

  /// The name of the place. It is the heading for a screen reader, and shows
  /// where the side column does not.
  final String title;

  /// The one fact that the place is about, such as a `LeadText`.
  final List<Widget> lead;

  /// Such as `LeadCount`s, after the first of [lead]. They go behind the
  /// [controls] where these have a bar of their own.
  final List<Widget> counts;

  /// Where the arrow at the start leads. Only on a place that shows one
  /// saved thing.
  final Place? back;
  final List<HeaderTab> tabs;
  final String? tab;
  final ValueChanged<String>? onTab;

  /// What the middle holds, for the tab beside that of the dock on a phone.
  /// Only without [tabs]; the title stands in for it.
  final String? content;

  /// Selects and search fields. Below [foldsBelow] pixels of the middle they
  /// have a bar of their own.
  final List<Widget> controls;

  /// After the [controls].
  final HeaderMenu? menu;
  final HeaderAction? secondary;
  final HeaderAction? primary;

  /// Whether [primary] saves. On a phone it then stands over the footer.
  final bool saves;
  final List<HeaderAction> tools;

  /// Always behind "More actions".
  final List<ArcaneMenuItem> more;

  /// When the values that show came from the server, null while there are
  /// none. The frame marks them with it while the server does not answer.
  final DateTime? readAt;

  /// What shows could not be read again, although the server answers.
  final StaleMark? stale;
  final double foldsBelow;

  /// Below this many pixels of the middle the [tabs] have a bar of their own,
  /// as they have on every phone.
  final double tabsBelow;
}

/// A button that opens a menu. On a phone it is an entry of "More actions".
final class HeaderMenu {
  const HeaderMenu(this.label, this.items, {this.grant = const Allowed()});

  final String label;
  final List<ArcaneMenuItem> items;
  final Grant grant;
}

final class HeaderTab {
  const HeaderTab(
    this.id,
    this.label, {
    this.count = 0,
    this.countLabel,
    this.tone = WorkTone.neutral,
  });

  final String id;
  final String label;
  final int count;

  /// What the count is of, such as "3 unsaved changes".
  final String? countLabel;
  final WorkTone tone;
}

final class HeaderAction {
  const HeaderAction(
    this.label, {
    this.icon,
    this.onPressed,
    this.reason,
    this.busy = false,
    this.danger = false,
    this.pressed,
    this.keys,
    this.swaps,
    this.shrinks = false,
  });

  final String label;
  final IconData? icon;
  final VoidCallback? onPressed;

  /// Why it has no effect for now.
  final String? reason;

  /// It works on what was asked. [label] then says what it does.
  final bool busy;
  final bool danger;

  /// Whether a tool that switches something is on.
  final bool? pressed;

  /// The key that does the same, such as `Mod+S`.
  final String? keys;

  /// The label that comes in the place of [label]. The button has room for
  /// both, so that nothing beside it moves.
  final String? swaps;

  /// Leaves only its icon where the header has no room, for a label as long
  /// as a sentence.
  final bool shrinks;
}

final class DockView {
  const DockView({
    required this.id,
    required this.title,
    required this.child,
    this.byRow = false,
    this.onClose,
    this.tools = const <Widget>[],
  });

  /// Names the dock in the stored layout. One per place.
  final String id;
  final String title;
  final Widget child;

  /// It came with a pick and goes with it. Any other dock has a button in the
  /// header, and is open until a person closes it.
  final bool byRow;

  /// Gives up the pick of a dock that came with one.
  final VoidCallback? onClose;

  /// Before the button that closes it.
  final List<Widget> tools;
}

/// What shows is from before the last try to read it.
final class StaleMark {
  const StaleMark({
    required this.readAt,
    required this.error,
    required this.retry,
  });

  final DateTime readAt;
  final Object error;
  final VoidCallback retry;
}
