import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/server_session.dart';
import '../state/grants.dart';
import '../ui/action_button.dart';
import '../ui/fading_line.dart';
import '../ui/gate.dart';
import '../ui/measured.dart';
import '../ui/reading.dart';
import '../ui/stale_tag.dart';
import 'place_view.dart';

/// The heading of the place. The keyboard goes there from the start of the
/// page and after a key that changes the place.
const String placeTitle = 'place-title';

/// The bar with the title, the tabs and the buttons.
const String placeHead = 'place-head';

/// Names the tabs of the place and their panel.
const String placeTabs = 'place-tabs';

/// Stands for the dock among the tabs, on a phone.
const String dockTab = '\u0000dock';

/// The bar over a place: what it is about, its tabs, and what can be done.
class PlaceHeader extends StatelessWidget {
  const PlaceHeader(
    this.view, {
    required this.server,
    required this.phone,
    this.stale,
    this.dock,
    this.showsDock = false,
    this.onDock,
    this.details,
    super.key,
  });

  final HeaderView view;
  final ServerSession? server;
  final bool phone;
  final StaleMark? stale;

  /// The title of the dock where it is one of the tabs.
  final String? dock;
  final bool showsDock;
  final ValueChanged<bool>? onDock;

  /// Shows and hides the dock where it is a column or a drawer.
  final HeaderAction? details;

  static const double _least = 160;

  @override
  Widget build(BuildContext context) => Measured<(bool, bool)>(
    id: placeHead,
    pick: (double? width) => (
      phone || width != null && width < view.foldsBelow,
      phone || width != null && width < view.tabsBelow,
    ),
    builder: (BuildContext context, (bool, bool) now) =>
        _bars(context, folds: now.$1, tabsApart: now.$2),
  );

  Widget _bars(
    BuildContext context, {
    required bool folds,
    required bool tabsApart,
  }) => StyledBox(
    children: <Widget>[
      WorkBar.header(
        start: <Widget>[if (view.back != null) _back(context)],
        middle: StyledBox(
          styles: const <BoxStyle>[_middle],
          children: <Widget>[
            _title(),
            // Before the lead, whose words and counts change all the time.
            if (!tabsApart && view.tabs.isNotEmpty) ...<Widget>[
              _tabs(),
              _lead(context, folds, titled: false),
            ] else
              _lead(context, folds, titled: phone || view.lead.isEmpty),
            if (stale case final StaleMark stale) StaleTag(stale),
          ],
        ),
        middleMin: _least,
        end: <Widget>[
          if (!folds) ..._controls,
          if (!phone)
            if (view.secondary case final HeaderAction action)
              ActionButton(action, inBar: true),
          if (!(phone && view.saves))
            if (view.primary case final HeaderAction action)
              ActionButton(
                action,
                main: true,
                inBar: true,
                iconOnly: folds && action.shrinks,
              ),
          for (final HeaderAction tool
              in folds ? view.tools.take(1) : view.tools)
            ActionButton(tool, iconOnly: true),
          if (_more(folds) case final List<ArcaneMenuItem> items
              when items.isNotEmpty)
            WorkToolButton(
              WorkTool(
                reactorText(SharedText.commonMoreActions),
                icon: ArcaneIcon.ellipsis,
                menu: items,
              ),
            ),
          if (details case final HeaderAction details)
            ActionButton(details, iconOnly: true),
        ],
      ),
      if (tabsApart && (view.tabs.isNotEmpty || phone && dock != null))
        _band(context, <Widget>[_tabs()], tabs: true),
      // They are about the content, not about the dock that covers it.
      if (folds &&
          !showsDock &&
          (view.counts.isNotEmpty || _controls.isNotEmpty))
        _band(context, <Widget>[..._controls, ...view.counts]),
    ],
  );

  List<Widget> get _controls => <Widget>[
    ...view.controls,
    if (!phone)
      if (view.menu case final HeaderMenu menu) _menu(menu),
  ];

  static Widget _menu(HeaderMenu menu) => Gated(
    grant: menu.grant,
    label: menu.label,
    builder: (bool enabled) {
      final Widget button = Button.outline(
        label: menu.label,
        icon: ArcaneIcon.chevronDown(size: IconSize.sm),
        iconPosition: ButtonIconPosition.trailing,
        disabled: !enabled,
      );
      return enabled
          ? ArcaneDropdownMenu(trigger: button, items: menu.items)
          : button;
    },
  );

  Widget _back(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return IconButton(
      icon: ArcaneIcon.arrowLeft(size: IconSize.sm),
      tooltip: reactorText(SharedText.frameBack),
      href: console.route.href(view.back!),
      onNavigate: (Uri _) => console.route.back(view.back!),
    );
  }

  /// The tabs or the first words of the lead name the place where they stand
  /// in its line.
  Widget _lead(BuildContext context, bool folds, {required bool titled}) =>
      StyledBox(
        styles: <BoxStyle>[_leadLine, if (phone) _leadLast],
        children: <Widget>[
          if (titled)
            StyledBox.text(
              view.title,
              semantics: const BoxSemantics(hidden: true),
              styles: <BoxStyle>[_name],
            ),
          ...view.lead.take(1),
          if (!folds) ...view.counts,
          ...view.lead.skip(1),
        ],
      );

  /// Apart from the name on screen, which moves when the tabs come. The focus
  /// stays on this one.
  Widget _title() => StyledBox(
    id: placeTitle,
    tag: BoxTag.h1,
    tabIndex: -1,
    styles: const <BoxStyle>[BoxStyle.spokenOnly],
    children: <Widget>[
      if (server == null)
        TextRun(view.title)
      else ...<Widget>[
        StyledBox.text(view.title),
        StyledBox.text(
          ', ${server!.label}',
          styles: const <BoxStyle>[BoxStyle.spokenOnly],
        ),
      ],
    ],
  );

  Widget _tabs() => FadingLine(
    id: placeTabs,
    child: WorkTabs<String>(
      id: placeTabs,
      label: view.title,
      selected: showsDock ? dockTab : view.tab ?? _whole,
      onSelected: (String id) {
        onDock?.call(id == dockTab);
        if (id != dockTab && id != _whole) view.onTab?.call(id);
      },
      tabs: <WorkTab<String>>[
        for (final HeaderTab tab in view.tabs)
          WorkTab<String>(
            tab.id,
            tab.label,
            mark: tab.count == 0
                ? null
                : WorkCount(tab.count, tone: tab.tone, label: tab.countLabel),
          ),
        if (dock case final String dock) ...<WorkTab<String>>[
          if (view.tabs.isEmpty)
            WorkTab<String>(_whole, view.content ?? view.title),
          WorkTab<String>(dockTab, dock),
        ],
      ],
    ),
  );

  static const String _whole = '';

  List<ArcaneMenuItem> _more(bool folds) => <ArcaneMenuItem>[
    if (phone)
      if (view.secondary case final HeaderAction action) _item(action),
    if (folds) ...view.tools.skip(1).map(_item),
    if (phone)
      if (view.menu case final HeaderMenu menu) _submenu(menu),
    ...view.more,
  ];

  static ArcaneMenuItem _submenu(HeaderMenu menu) => switch (menu.grant) {
    Allowed() => MenuItemSubmenu(
      label: menu.label,
      children: menu.items,
      backLabel: reactorText(SharedText.frameBack),
    ),
    Refused(:final String reason) => MenuItemAction(
      label: menu.label,
      description: reason,
      disabled: true,
    ),
  };

  static ArcaneMenuItem _item(HeaderAction action) {
    final bool rests = action.busy || action.onPressed == null;
    return switch (action.pressed) {
      final bool pressed when action.reason == null => MenuItemCheckbox(
        label: action.label,
        checked: pressed,
        disabled: rests,
        onChanged: (bool _) => action.onPressed?.call(),
      ),
      _ => MenuItemAction(
        label: action.label,
        icon: action.icon?.call(size: IconSize.sm),
        description: action.reason,
        disabled: rests || action.reason != null,
        destructive: action.danger,
        onSelect: action.onPressed,
      ),
    };
  }

  static Widget _band(
    BuildContext context,
    List<Widget> children, {
    bool tabs = false,
  }) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      styles: <BoxStyle>[
        tabs ? _tabBand : _toolBand,
        BoxStyle(
          background: c.panel,
          border: BoxLines.only(bottom: BoxLine(1, c.divider)),
        ),
      ],
      children: children,
    );
  }

  static const BoxStyle _middle = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    grow: 1,
    minWidth: Length.zero,
    // As high as with a button, so the tabs under it stay where they are.
    on: <BoxOn>[
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );
  static const BoxStyle _leadLine = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(10),
    grow: 1,
    shrink: 1,
    basis: Length.zero,
    minWidth: Length.px(_least),
    padding: Insets.symmetric(horizontal: Length.px(4)),
    overflowX: BoxOverflow.hidden,
  );

  /// Gives way to the time of old values, which has no other place on a phone.
  static const BoxStyle _leadLast = BoxStyle(minWidth: Length.zero);
  static final BoxStyle _name = const BoxStyle(
    margin: Insets.zero,
    fontSize: Length.rem(.875),
    weight: 600,
    shrink: 0,
    maxWidth: Length.full,
  ).under(oneLine);
  static const BoxStyle _tabBand = BoxStyle(
    display: BoxDisplay.flex,
    padding: Insets.symmetric(horizontal: Length.px(4)),
  );
  static const BoxStyle _toolBand = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    align: BoxAlign.center,
    columnGap: Length.px(6),
    rowGap: Length.px(6),
    padding: Insets.symmetric(vertical: Length.px(5), horizontal: Length.px(8)),
  );
}
