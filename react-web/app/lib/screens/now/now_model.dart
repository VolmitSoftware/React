import 'dart:async';

import 'package:arcane_ui/workbench.dart' show WorkTone;
import 'package:clock/clock.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/action_descriptor.dart';
import '../../model/ages.dart';
import '../../model/alert.dart';
import '../../model/incident_status.dart';
import '../../model/metric_catalog.dart';
import '../../model/range_history.dart';
import '../../model/server_snapshot.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../state/server_live.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart';
import '../../state/problem_desk.dart';
import '../../state/server_session.dart';
import '../../state/standing.dart';
import '../../ui/nothing.dart';
import 'now_report.dart';
import 'problem_actions.dart';
import 'vital.dart';

/// What is wrong with a server, and which of it the dock shows.
///
/// It tells when a problem changes, comes, ends or is picked. Values that only
/// tick are for a `Follow` on the server.
final class NowModel extends PlaceModel {
  NowModel(this.console, this.server);

  static const String dockId = 'now';
  static const String _tickTime = 'tick-time';
  static const DockView _dock = DockView(id: dockId, title: '', child: nothing);

  final ReactConsole console;
  final ServerSession server;
  late final ProblemDesk desk = console.problemsOf(server);
  late final Watchable live = console.live.watch(server.serverId);

  List<Problem> _open = const <Problem>[];
  List<Problem> _earlier = const <Problem>[];
  List<Problem>? _read;
  bool _shows = false;
  bool _known = false;
  bool _ready = false;
  bool _placed = false;

  /// Where each open problem stands. One that is there does not move for
  /// another that is found or dated later.
  final Map<String, int> _places = <String, int>{};
  int _place = 0;
  Timer? _patience;

  String? _pick;
  Problem? _picked;
  DateTime? _endedAt;

  /// The first problem is still to be picked, or the one of the address to be
  /// found.
  bool _waits = false;

  /// A person has put the pick aside, and a look at the address must not
  /// bring it back.
  bool _cleared = false;
  bool _linkEnded = false;
  String? _focus;
  Object? _asked;

  Polled<IncidentStatus>? get incidents => desk.incidents;

  /// Whether there is something to show. The limits, the incidents and the
  /// time that an alert has stood come one after the other, and the list
  /// waits for all of them, but not for long.
  bool get ready => _ready;

  /// Whether what stands under the list may show. It comes with the list,
  /// which pushes it down otherwise, unless there is no list to wait for.
  bool get placed => _placed;

  /// Critical first, then the oldest when the place came on screen.
  List<Problem> get problems => _open;
  List<Problem> get earlier => _earlier;

  ServerSnapshot? get snapshot =>
      console.live.server(server.serverId)?.snapshot;

  /// Whether the values are from now.
  bool get answers => switch (console.live.server(server.serverId)) {
    final FleetServerLive now => currentFleetSnapshot(now) != null,
    null => false,
  };

  /// What the dock shows, null for the score. It stays after it ended.
  Problem? get picked => _picked;

  /// When [picked] ended.
  DateTime? get endedAt => _picked?.endedAt ?? _endedAt;

  /// The link that led here names a problem that is gone.
  bool get linkEnded => _linkEnded;

  Problem? byId(String id) => problemIn(_open, id) ?? problemIn(_earlier, id);

  @override
  void open(NowPlace place) {
    final bool came = !_shows;
    if (came) {
      _shows = true;
      _asked = null;
      // Rows may only change their places while nobody looks.
      _places.clear();
      _open = _inPlace(_read ?? _open);
      for (final Watchable each in _heard) {
        each.addListener(_look);
      }
      for (final Watchable each in _drawn) {
        each.addListener(_want);
      }
      desk.hold();
    }
    final String? asked = place.problem;
    if (asked != null) {
      if (asked != _picked?.id) _forget(asked);
      _cleared = false;
      _linkEnded = false;
      _waits = true;
      if (came) {
        _focus = asked;
        console.frame.showDock(dockId);
      }
    } else if (!_cleared) {
      _forget(null);
      _linkEnded = false;
      _waits = true;
    }
    _look();
    _want();
  }

  @override
  void close() {
    if (!_shows) return;
    _shows = false;
    _cleared = false;
    _focus = null;
    _patience?.cancel();
    _patience = null;
    for (final Watchable each in _heard) {
      each.removeListener(_look);
    }
    for (final Watchable each in _drawn) {
      each.removeListener(_want);
    }
    desk.release();
    server.series?.want(const <String>{}, ChartRange.live);
  }

  List<Watchable> get _heard => <Watchable>[desk, live];

  /// What decides which charts are on screen.
  List<Watchable> get _drawn => <Watchable>[
    this,
    live,
    server.ranges,
    server.catalog,
    console.preferences,
    console.frame,
    console.layout,
  ];

  void _forget(String? next) {
    _pick = next;
    _picked = null;
    _endedAt = null;
  }

  void _look() {
    if (disposed) return;
    final bool answers = this.answers;
    final bool first = answers && !_known;
    _known = _known || answers;
    bool changed = first;
    if (!identical(_read, desk.open)) {
      _read = desk.open;
      _open = _inPlace(desk.open);
      _earlier = desk.earlier;
      changed = true;
    }
    if (!_ready && _known) {
      if (_settled && !console.alerts.asking) {
        _show();
        changed = true;
      } else if (_shows) {
        _patience ??= Timer(_longest, () {
          _show();
          _look();
          notifyListeners();
        });
      }
    }
    if (!_placed && (_ready || !answers && snapshot != null)) {
      _placed = true;
      changed = true;
    }
    if (_waits && (_pick == null ? _ready : _settled)) {
      _waits = false;
      final String? asked = _pick;
      if (asked == null) {
        _pick = _open.firstOrNull?.id;
      } else if (_find(asked) == null) {
        _forget(null);
        _linkEnded = true;
      }
      changed = true;
    }
    if (_pick case final String id) {
      final Problem? now = _find(id);
      if (now != null) {
        changed = changed || !identical(now, _picked);
        _picked = now;
        _endedAt = null;
      } else if (_picked != null && _endedAt == null && answers) {
        _endedAt = clock.now();
        changed = true;
      }
    }
    if (changed) notifyListeners();
  }

  static const Duration _longest = Duration(seconds: 2);

  void _show() {
    _patience?.cancel();
    _patience = null;
    _ready = true;
    _places.clear();
    _open = _inPlace(_read ?? _open);
  }

  /// [open] with every problem where it was, and what is new after the
  /// others that are as bad.
  List<Problem> _inPlace(List<Problem> open) {
    if (!_ready) return open;
    final Map<String, int> places = <String, int>{
      for (final Problem problem in open)
        problem.id:
            _places[problem.id] ?? _places[problem.incident?.id] ?? _place++,
    };
    _places
      ..clear()
      ..addAll(places);
    return <Problem>[...open]..sort((Problem a, Problem b) {
      final int rank = b.tone.index.compareTo(a.tone.index);
      return rank != 0 ? rank : places[a.id]!.compareTo(places[b.id]!);
    });
  }

  /// An alert may end before the incident that it stood for.
  Problem? _find(String id) {
    final String? incident = _picked?.incident?.id;
    return byId(id) ?? (incident == null ? null : byId(incident));
  }

  /// Both sources have said something.
  bool get _settled =>
      _known &&
      switch (incidents) {
        final Polled<IncidentStatus> all => all.hasValue || all.error != null,
        null => true,
      };

  /// Shows [id] in the dock, and names it in the address.
  void pick(String id) {
    _waits = false;
    _cleared = false;
    _linkEnded = false;
    if (id != _picked?.id) _forget(id);
    console.route.change(NowPlace(server.serverId, problem: id));
    console.frame.showDock(dockId);
    _look();
    notifyListeners();
  }

  /// Shows the score in the dock.
  void clear() {
    if (_pick == null && !_linkEnded) return;
    _waits = false;
    _cleared = true;
    _linkEnded = false;
    _forget(null);
    console.route.change(NowPlace(server.serverId));
    notifyListeners();
  }

  /// Puts the alert of [problem] aside. An incident belongs to the server and
  /// closes there.
  void acknowledge(Problem? problem) {
    if (problem?.alert case final FleetAlert alert
        when !problem!.acknowledged) {
      console.acknowledge(<FleetAlert>[alert]);
    }
  }

  /// The row that a link leads to, once.
  String? takeFocus() {
    final Problem? problem = _picked;
    if (_focus == null || problem == null) return null;
    _focus = null;
    return problem.id;
  }

  /// The sampler of the large chart. A server without a tick time, such as
  /// one that runs its worlds apart, shows its score.
  String get chartId {
    final ServerSnapshot? now = snapshot;
    final bool missing =
        server.catalog.notReported(_tickTime) ||
        now != null && now.sampler(_tickTime) == null;
    return missing ? 'incident-score' : _tickTime;
  }

  /// The ranges of the large chart.
  List<ChartRange> get offers => server.catalog.absent
      ? const <ChartRange>[ChartRange.live]
      : ChartRange.values;

  /// The dock shows the last hour, where the server keeps it.
  List<ChartRange> get dockOffers => <ChartRange>[
    server.catalog.absent ? ChartRange.live : ChartRange.hour,
  ];

  bool get dockShows => console.frame.dockShows(_dock);

  /// The sampler of the small chart in the dock, null without one. The same
  /// one does not show twice side by side.
  String? get dockChartId {
    final Problem? problem = _picked;
    final String? id = problem == null ? null : metricOf(problem);
    return console.frame.dockTab || id != chartId ? id : null;
  }

  void _want() {
    if (disposed || !_shows) return;
    final ChartRange range = server.ranges.within(offers);
    final Set<String> ids = <String>{
      chartId,
      if (console.preferences.advanced) ...metricRow(chartId).details,
    };
    final String? aside = dockShows ? dockChartId : null;
    final Object asked = (range, ids.join(' '), aside);
    if (asked == _asked) return;
    _asked = asked;
    server.series?.want(
      ids,
      range,
      also: <ChartRange, Set<String>>{
        if (aside != null) dockOffers.first: <String>{aside},
      },
    );
  }

  /// What the header says. Nothing between the first values and the first
  /// list of problems.
  (String, WorkTone) get lead {
    if (!_ready) {
      return (
        snapshot == null ? reactorText(SharedText.stateFirstValues) : '',
        WorkTone.neutral,
      );
    }
    // The oldest of the worst, wherever it stands.
    final Problem? worst = _read?.firstOrNull;
    final (String text, WorkTone tone) = worst == null
        ? (reactorText(SharedText.commonHealthy), WorkTone.success)
        : (
            reactorText(
              worst.tone == WorkTone.problem
                  ? WatchText.nowCriticalFor
                  : WatchText.nowWarningFor,
              <String, Object?>{'age': worst.since.text(clock.now())},
            ),
            worst.tone,
          );
    return (text, _live ? tone : WorkTone.neutral);
  }

  bool get _live => switch (console.live.server(server.serverId)) {
    final FleetServerLive now =>
      Link.of(now) == Link.live || Link.of(now) == Link.checking && answers,
    null => false,
  };

  List<ActionDescriptor> get _offers => server.supports<IActionClient>()
      ? server.actions.actions
      : const <ActionDescriptor>[];

  /// The steps for [problem]. The first one of an open problem has its place
  /// over the footer on a phone.
  List<ActionDescriptor> stepsOf(Problem problem) =>
      stepsFor(problem, <ActionDescriptor>[
        for (final ActionDescriptor action in _offers)
          if (action.id != kPlaybook || !console.frame.dockTab) action,
      ]);

  /// The playbook, where the dock does not have it.
  ActionDescriptor? get playbook {
    if (!_ready || _open.isEmpty) return null;
    final Problem? shown = _picked;
    final bool inDock =
        !console.frame.dockTab &&
        dockShows &&
        shown != null &&
        endedAt == null &&
        stepsOf(shown).any((ActionDescriptor each) => each.id == kPlaybook);
    if (inDock) return null;
    return _offers
        .where((ActionDescriptor each) => each.id == kPlaybook)
        .firstOrNull;
  }

  void run(ActionDescriptor action, [Problem? problem]) => console.runAction(
    server,
    action,
    values: valuesAt(action, problem?.place),
  );

  /// "8.4, limit 10" or "world, 120 -340".
  String valueOf(Problem problem) {
    if (problem.alert case final FleetAlert alert) {
      return reactorText(WatchText.nowLimited, <String, Object?>{
        'value': console.alerts.valueText(alert),
        'limit': limitText(alert.threshold),
      });
    }
    // The height is only in the dock, so that the rest of it fits.
    return switch (problem.place) {
      final IncidentLocation place => '${place.world}, ${place.x} ${place.z}',
      null => '',
    };
  }

  static String limitText(double limit) =>
      limit == limit.roundToDouble() ? '${limit.round()}' : '$limit';

  static String placeText(IncidentLocation place) =>
      '${place.world}, ${place.x} ${place.y} ${place.z}';

  /// "Resolved after 3 min", "Acknowledged", or empty for an open one.
  String outcomeOf(Problem problem) {
    final DateTime? ended =
        problem.endedAt ?? (identical(problem, _picked) ? _endedAt : null);
    if (ended != null) {
      return reactorText(WatchText.nowResolvedAfter, <String, Object?>{
        'age': ageText(problem.since.at, ended),
      });
    }
    return problem.acknowledged ? reactorText(WatchText.nowAcknowledged) : '';
  }

  void copyReport() {
    final DateTime now = clock.now();
    console
        .copy(
          nowReport(
            server: server.label,
            software: server.identity.software,
            state: lead.$1,
            at: now,
            problemsTitle: reactorText(WatchText.nowProblems),
            problems: <String>[
              for (final Problem problem in _open)
                <String>[
                  problem.title,
                  if (valueOf(problem) case final String value
                      when value.isNotEmpty)
                    value,
                  problem.since.text(now),
                ].join(', '),
            ],
            vitals: <(String, String)>[
              for (final Vital vital in Vital.values)
                (
                  vital.label,
                  vitalOf(vital, snapshot, console.alerts.limits).reading.text,
                ),
            ],
          ),
          name: reactorText(WatchText.nowReport),
        )
        .ignore();
  }

  @override
  List<Watchable> get watches => <Watchable>[
    live,
    console.ages,
    console.frame,
    console.layout,
    console.roles,
    if (server.supports<IActionClient>()) server.actions,
    ?incidents,
  ];

  @override
  Object? get headerState {
    final ActionDescriptor? action = playbook;
    return (
      lead,
      action?.name,
      action == null ? null : refusal(action),
      staleSince,
      console.frame.fit,
    );
  }

  /// Why [action] cannot run now.
  String? refusal(ActionDescriptor action) =>
      switch (grantFor(server, needOf(action))) {
        Allowed() => null,
        Refused(:final String reason) => reason,
      };

  /// When the incidents were read last, if they could not be read again.
  DateTime? get staleSince => switch (incidents) {
    final Polled<IncidentStatus> all when all.stale => all.readAt,
    _ => null,
  };

  @override
  Object? get dockState => (_ready, _picked?.id, _picked?.title, _linkEnded);
}
