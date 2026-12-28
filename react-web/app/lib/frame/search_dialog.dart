import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/limits.dart';
import '../model/reading.dart';
import '../model/sampler_sample.dart';
import '../state/loads.dart';
import '../state/messages.dart' show shortName;
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../ui/follow.dart';
import '../ui/none_found.dart';
import '../ui/nothing.dart';
import '../ui/value_text.dart';
import 'go_to.dart';
import 'live_marks.dart';
import 'search_hits.dart';
import 'search_index.dart';

/// Finds places, servers, values, features, actions and settings.
class SearchDialog extends StatelessWidget {
  const SearchDialog({super.key});

  static const double _width = 680;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    void close() => console.frame.searchOpen = false;
    return Follow<bool>(
      of: <Watchable>[console.frame],
      pick: () => console.frame.searchOpen,
      builder: (BuildContext context, bool open) => _Untitled(
        isOpen: open,
        onClose: close,
        name: reactorText(SharedText.frameSearch),
        maxWidth: _width,
        child: open ? _Search(onClose: close) : nothing,
      ),
    );
  }
}

/// Its name is only spoken, because the field in it shows the same.
class _Untitled extends ArcaneDialog {
  const _Untitled({
    required super.isOpen,
    required super.onClose,
    required this.name,
    required super.maxWidth,
    required super.child,
  }) : super(showCloseButton: false);

  final String name;

  @override
  String get defaultLabel => name;
}

class _Search extends StatefulWidget {
  const _Search({required this.onClose});

  final VoidCallback onClose;

  @override
  State<_Search> createState() => _SearchState();
}

class _SearchState extends State<_Search> {
  static const String _field = 'search-field';
  static const String _list = 'search-list';

  String _query = '';
  final Set<SearchGroup> _whole = <SearchGroup>{};

  void _type(String query) => setState(() {
    _query = query;
    _whole.clear();
  });

  static void _open(ReactConsole console, SearchHit hit) {
    console.frame.searchOpen = false;
    if (hit.place case final place?) {
      console.used.open('${place.address}');
      openPlace(console, place);
    } else {
      hit.run!();
    }
  }

  static int _stampOf(Watchable list) => switch (list) {
    final Loads loads => loads.stamp,
    _ => 0,
  };

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final ServerSession? server = console.stage.server;
    final List<Watchable> lists = searchSources(console);
    // Lists that arrive while a person types join in. The values of a frame
    // are read by the rows themselves.
    return Follow<String>(
      of: <Watchable>[console.fleet, ...lists],
      pick: () => <Object?>[
        console.fleet.sessions.length,
        server?.identity.proxy,
        server?.identity.modded,
        ...lists.map(_stampOf),
      ].join(' '),
      builder: (BuildContext context, String _) {
        final List<SearchPart> parts = _find(console, server);
        final int found = parts.fold(
          0,
          (int sum, SearchPart part) => sum + part.total,
        );
        return StyledBox(
          styles: const <BoxStyle>[_column],
          children: <Widget>[
            StyledBox(
              styles: const <BoxStyle>[_top],
              children: <Widget>[
                StyledBox(
                  styles: const <BoxStyle>[_typed],
                  children: <Widget>[_searchField(console, parts)],
                ),
                IconButton(
                  icon: ArcaneIcon.x(size: IconSize.sm),
                  tooltip: reactorText(SharedText.frameClose),
                  size: ButtonSize.iconSm,
                  onPressed: widget.onClose,
                ),
              ],
            ),
            StyledBox(
              id: _list,
              groups: const <String>[_list],
              styles: const <BoxStyle>[_results],
              children: <Widget>[
                parts.isEmpty
                    ? NoneFound(
                        _query,
                        searchId: _field,
                        clear: () => _type(''),
                      )
                    : WorkList(
                        label: reactorText(SharedText.frameSearch),
                        children: <Widget>[
                          for (final SearchPart part in parts)
                            ..._part(
                              console,
                              server,
                              part,
                              first: parts.first.hits.first,
                            ),
                        ],
                      ),
              ],
            ),
            _Foot(_query.trim().isEmpty ? null : found),
          ],
        );
      },
    );
  }

  Widget _searchField(ReactConsole console, List<SearchPart> parts) =>
      WorkSearch(
        id: _field,
        autofocus: true,
        label: reactorText(SharedText.frameSearch),
        clearLabel: reactorText(SharedText.frameClear),
        value: _query,
        onChanged: _type,
        onSubmitted: parts.isEmpty
            ? null
            : () => _open(console, parts.first.hits.first),
        onKey: (KeyPress press) {
          if (press.key != BoxKey.arrowDown) return false;
          PageWindow.of(context).moveFocus(const <String>[_list], 1);
          return true;
        },
      );

  /// Without words: what was opened last, and the places. Those of every
  /// server come with the first word.
  List<SearchPart> _find(ReactConsole console, ServerSession? server) {
    final List<SearchHit> hits = searchHits(console);
    if (searchWords(_query).isNotEmpty) {
      return search(
        <SearchHit>[
          for (final SearchHit hit in hits)
            if (hit.group != SearchGroup.recent) hit,
          if (server != null && !server.identity.proxy)
            ?mapHit(_query, server.serverId),
        ],
        _query,
        whole: _whole,
      );
    }
    return <SearchPart>[
      for (final SearchGroup group in const <SearchGroup>[
        SearchGroup.recent,
        SearchGroup.here,
        SearchGroup.places,
      ])
        if (<SearchHit>[
              for (final SearchHit hit in hits)
                if (hit.group == group &&
                    (group != SearchGroup.places || hit.on == null))
                  hit,
            ]
            case final List<SearchHit> some when some.isNotEmpty)
          SearchPart(group, some, some.length),
    ];
  }

  Iterable<Widget> _part(
    ReactConsole console,
    ServerSession? server,
    SearchPart part, {
    required SearchHit first,
  }) sync* {
    yield WorkHeading(
      part.group.title(
        server: server?.label,
        modded: server?.identity.modded ?? false,
      ),
      key: ValueKey<SearchGroup>(part.group),
      tag: BoxTag.h2,
    );
    for (final SearchHit hit in part.hits) {
      yield _HitRow(
        hit,
        key: ValueKey<String>(hit.id),
        server: server,
        opensOnEnter: identical(hit, first),
        onOpen: () => _open(console, hit),
      );
    }
    if (part.total > part.hits.length) {
      yield WorkRow(
        key: ValueKey<String>('all ${part.group.name}'),
        name: reactorText(SharedText.searchShowAll, <String, Object?>{
          'count': part.total,
        }),
        onTap: () => setState(() => _whole.add(part.group)),
      );
    }
  }

  static const BoxStyle _top = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(4),
  );
  static const BoxStyle _typed = BoxStyle(grow: 1, minWidth: Length.zero);
  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(8),
    minWidth: Length.zero,
  );

  /// The same height for every answer, so that nothing jumps while a person
  /// types.
  static const BoxStyle _results = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    height: Length.min(<Length>[Length.px(440), Length.dvh(56)]),
    overflowY: BoxOverflow.auto,
    overflowX: BoxOverflow.hidden,
    holdsScrollY: true,
  );
}

class _HitRow extends StatelessWidget {
  const _HitRow(
    this.hit, {
    required this.server,
    required this.opensOnEnter,
    required this.onOpen,
    super.key,
  });

  final SearchHit hit;
  final ServerSession? server;
  final bool opensOnEnter;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final Widget row = WorkRow(
      id: 'hit-${hit.id}',
      name: hit.name,
      leading: switch ((hit.server, hit.icon)) {
        (final String id, _) => switch (console.fleet.sessionFor(id)) {
          final ServerSession server => LiveMark(server),
          null => null,
        },
        (null, final IconData icon) => Icon.catalogue(icon, size: IconSize.sm),
        _ => null,
      },
      href: switch (hit.place) {
        final place? => console.route.href(place),
        null => null,
      },
      onTap: onOpen,
      marks: <Widget>[
        if (hit.end.isNotEmpty)
          StyledBox.text(
            hit.end,
            styles: <BoxStyle>[
              _end,
              BoxStyle(color: WorkColors.of(context).muted),
            ],
          ),
        if (hit.on case final HitServer on when on.id != server?.serverId)
          StyledBox.text(
            shortName(on.name),
            title: on.name,
            styles: <BoxStyle>[
              _end,
              BoxStyle(color: WorkColors.of(context).muted),
            ],
          ),
        if (hit.metric case final String metric)
          if (console.fleet.sessionFor(hit.on!.id)
              case final ServerSession server)
            _LiveValue(server, metric),
      ],
    );
    return opensOnEnter
        ? StyledBox(
            styles: <BoxStyle>[
              _next,
              BoxStyle(background: WorkColors.of(context).selected),
            ],
            children: <Widget>[row],
          )
        : row;
  }

  /// Once the focus is on a row, Enter opens that one instead.
  static const BoxStyle _next = BoxStyle(
    corners: BoxCorners.all(Length.px(4)),
    shrink: 0,
    on: <BoxOn>[
      BoxOn(
        BoxWhen.around(_SearchState._list, BoxState.focusWithin),
        BoxStyle(background: Color(0x00000000)),
      ),
    ],
  );
  static const BoxStyle _end = BoxStyle(
    fontSize: Length.rem(.75),
    shrink: 0,
    whiteSpace: WhiteSpace.nowrap,
  );
}

class _LiveValue extends StatelessWidget {
  const _LiveValue(this.server, this.metric);

  final ServerSession server;
  final String metric;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(String, WorkTone)>(
      of: <Watchable>[console.live.watch(server.serverId)],
      pick: () {
        final SamplerSample? sample = console.live
            .server(server.serverId)
            ?.snapshot
            ?.sampler(metric);
        return (
          readingOf(sample).text,
          sample == null
              ? WorkTone.neutral
              : toneOf(metric, sample.value, console.alerts.limits),
        );
      },
      builder: (BuildContext context, (String, WorkTone) now) => ValueText(
        readingOf(
          console.live.server(server.serverId)?.snapshot?.sampler(metric),
        ),
        tone: now.$2,
      ),
    );
  }
}

/// How many there are, and the key that opens the first one.
class _Foot extends StatelessWidget {
  const _Foot(this.count);

  /// Null before anything is typed.
  final int? count;

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    justify: BoxAlign.spaceBetween,
    minHeight: Length.px(20),
    fontSize: Length.rem(.75),
  );
  static const BoxStyle _keys = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(6),
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: <BoxStyle>[
      _line,
      BoxStyle(color: WorkColors.of(context).muted),
    ],
    children: <Widget>[
      StyledBox(
        semantics: const BoxSemantics(role: BoxRole.status),
        children: <Widget>[
          if (count case final int count)
            TextRun(
              count == 1
                  ? reactorText(SharedText.countOneResult)
                  : reactorText(SharedText.countResults, <String, Object?>{
                      'count': count,
                    }),
            ),
        ],
      ),
      if (PageWindow.of(context).hovers)
        StyledBox(
          semantics: BoxSemantics.decoration,
          styles: const <BoxStyle>[_keys],
          children: <Widget>[
            WorkKeys(
              WorkShortcut(
                'Enter',
                reactorText(SharedText.startOpen),
              ).words(context),
            ),
            StyledBox.text(reactorText(SharedText.startOpen)),
          ],
        ),
    ],
  );
}
