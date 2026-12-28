import 'dart:async';

import 'package:clock/clock.dart';

import '../model/alert.dart';
import '../model/health.dart';
import '../model/units.dart';
import '../routes/place.dart';
import '../routes/route_state.dart';
import 'alert_desk.dart';
import 'connection_manager.dart';
import 'fleet_manager.dart';
import 'server_live.dart';
import 'layout_store.dart';
import 'live_board.dart';
import 'messages.dart' show shortName;
import 'notices.dart';
import 'notifier.dart';
import 'pending_board.dart';
import 'server_session.dart';

/// Keeps the notices in step with the state.
class NoticeBoard extends Notifier {
  NoticeBoard({
    required this._fleet,
    required this._live,
    required this._alerts,
    required this._pending,
    required this._route,
    required this._layout,
    required this._keeps,
  }) {
    for (final Watchable each in _watched) {
      each.addListener(_look);
    }
    _look();
  }

  final FleetManager _fleet;
  final LiveBoard _live;
  final AlertDesk _alerts;
  final PendingBoard _pending;
  final RouteState _route;
  final LayoutStore _layout;
  final bool Function() _keeps;

  final Set<String> _closed = <String>{};
  Timer? _next;
  List<Notice> _notices = const <Notice>[];
  String _shown = '';

  List<Notice> get notices => _notices;

  List<Watchable> get _watched => <Watchable>[
    _fleet,
    _live.all,
    _alerts,
    _pending,
    _route,
    _layout,
  ];

  /// Takes [notice] off the strip. The alerts of one that acknowledges are
  /// not touched here.
  void close(Notice notice) {
    switch (notice.closes) {
      case NoticeEnd.kept:
        notice.keys.forEach(_layout.close);
      case NoticeEnd.visit:
        _closed.addAll(notice.keys);
        _look();
      case NoticeEnd.never || NoticeEnd.acknowledges:
    }
  }

  /// Whoever went where [notice] leads knows of it for this visit.
  void followed(Notice notice) {
    if (notice.keys.isEmpty) return;
    _closed.addAll(notice.keys);
    _look();
  }

  static String _endedKey(ServerSession session) =>
      'ended ${session.serverId} ${session.tokenId}';

  void _look() {
    if (disposed) return;
    final NoticeFacts facts = _facts();
    _next?.cancel();
    final Duration? wait = nextNoticeChange(facts);
    _next = wait == null ? null : Timer(wait, _look);
    final List<Notice> notices = noticesFor(facts);
    final String shown = <String>[
      for (final Notice notice in notices)
        '${notice.id}|${notice.text}|${notice.place?.address}',
    ].join('\n');
    if (shown == _shown) return;
    _shown = shown;
    _notices = notices;
    notifyListeners();
  }

  NoticeFacts _facts() {
    final Place place = _route.place;
    final Set<String> kept = <String>{
      for (final ServerSession session in _fleet.sessions) _endedKey(session),
    };
    _layout.keepClosed(kept.contains);
    final List<FleetAlert> critical = <FleetAlert>[
      for (final FleetAlert alert in _alerts.open)
        if (alert.severity == AlertSeverity.critical) alert,
    ];
    // An alert that comes back is news again.
    final Set<String> open = critical.map(NoticeAlert.keyOf).toSet();
    _closed.removeWhere(
      (String key) => key.startsWith('critical ') && !open.contains(key),
    );
    return NoticeFacts(
      now: clock.now(),
      place: place,
      servers: <NoticeServer>[
        for (final ServerSession session in _fleet.sessions)
          _server(session, place),
      ],
      critical: <NoticeAlert>[
        for (final FleetAlert alert in critical)
          NoticeAlert(
            alert,
            value: _alerts.valueText(alert),
            limit: _limitText(alert),
          ),
      ],
      listUnreadable: _fleet.unreadable != null,
      keeps: _keeps(),
      closed: <String>{..._closed, ...kept.where(_layout.closed)},
      shows: _notices.isNotEmpty,
    );
  }

  String _limitText(FleetAlert alert) {
    final HealthMetric? metric = HealthMetric.ofSampler(alert.metricId);
    return compactNumber(
      metric?.criticalLine(_alerts.limits) ?? alert.threshold,
    );
  }

  NoticeServer _server(ServerSession session, Place place) {
    final String id = session.serverId;
    final FleetServerLive? server = _live.server(id);
    final bool ended = _fleet.pairingEnded(id);
    final bool tuning = place is TuningPlace && place.serverId == id;
    final bool pack =
        place is PacksPlace &&
        place.serverId == id &&
        place.pack != null &&
        session.drafts.has(place.pack!);
    final int edits = tuning ? 0 : session.edits.count;
    final int drafts = session.drafts.count - (pack ? 1 : 0);
    return NoticeServer(
      id: id,
      name: shortName(session.label),
      silentSince: _live.silentSince(id),
      lastSeen: server?.lastSeen,
      ended: ended ? _endedKey(session) : null,
      otherServer: session.access == ConnAccess.wrongServer,
      live: server?.state == ConnState.live,
      expiresAt: session.credential.expiresAt,
      proxy: session.credential.networkOf,
      unsaved: edits,
      unsavedPlace: edits > 0 ? session.edits.place : null,
      drafts: drafts,
      draftsPlace: drafts > 0 ? session.drafts.place : null,
    );
  }

  @override
  void dispose() {
    if (disposed) return;
    _next?.cancel();
    for (final Watchable each in _watched) {
      each.removeListener(_look);
    }
    super.dispose();
  }
}
