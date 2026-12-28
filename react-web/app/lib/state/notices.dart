/// What the strip under the toolbar says. It is worked out from the state;
/// no place adds a notice of its own.
library;

import 'package:arcane_ui/workbench.dart' show WorkTone;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/ages.dart';
import '../model/alert.dart';
import '../routes/place.dart';
import 'messages.dart' show shortName;

/// What a button of a notice does.
enum NoticeDeed {
  tryNow(SharedText.frameTryNow),
  open(SharedText.startOpen),
  pairAgain(SharedText.fleetPairAgain),
  show(SharedText.frameShow),
  save(SharedText.settingsSave),
  saveCopy(SharedText.noticeSaveCopy),
  startEmpty(SharedText.noticeStartEmpty);

  const NoticeDeed(this._text);

  final SharedText _text;

  String get label => reactorText(_text);
}

final class Notice {
  const Notice({
    required this.id,
    required this.tone,
    required this.text,
    this.deeds = const <NoticeDeed>[],
    this.servers = const <String>[],
    this.place,
    this.closes = NoticeEnd.never,
    this.keys = const <String>[],
  });

  /// The same while the notice is about the same thing.
  final String id;
  final WorkTone tone;
  final String text;
  final List<NoticeDeed> deeds;

  /// The servers it is about.
  final List<String> servers;

  /// Where "Open" and "Show" lead.
  final Place? place;
  final NoticeEnd closes;

  /// What is noted down when a person closes it or goes where it leads.
  final List<String> keys;
}

enum NoticeEnd {
  /// It goes with its cause.
  never,

  /// Closing it acknowledges the alerts.
  acknowledges,

  /// Closed until the page opens again.
  visit,

  /// Closed for good.
  kept,
}

/// One server as the notices see it.
final class NoticeServer {
  const NoticeServer({
    required this.id,
    required this.name,
    this.silentSince,
    this.lastSeen,
    this.ended,
    this.otherServer = false,
    this.live = false,
    this.expiresAt,
    this.unsaved = 0,
    this.unsavedPlace,
    this.drafts = 0,
    this.draftsPlace,
    this.proxy,
  });

  final String id;
  final String name;

  /// The proxy that lists it on its own Now.
  final String? proxy;
  final DateTime? silentSince;

  /// When its last values came. Null when this visit has none.
  final DateTime? lastSeen;

  /// Names the pairing that ended, null while it holds.
  final String? ended;
  final bool otherServer;
  final bool live;
  final DateTime? expiresAt;

  /// Edits that the open place does not show.
  final int unsaved;
  final Place? unsavedPlace;

  /// Texts of API packs that the open place does not show. They are saved
  /// where they are written and nowhere else.
  final int drafts;
  final Place? draftsPlace;
}

final class NoticeFacts {
  const NoticeFacts({
    required this.now,
    required this.place,
    this.servers = const <NoticeServer>[],
    this.critical = const <NoticeAlert>[],
    this.listUnreadable = false,
    this.keeps = true,
    this.closed = const <String>{},
    this.shows = false,
  });

  final DateTime now;
  final Place place;
  final List<NoticeServer> servers;

  /// Open critical alerts, the oldest first.
  final List<NoticeAlert> critical;
  final bool listUnreadable;
  final bool keeps;

  /// The keys of the notices that a person has closed.
  final Set<String> closed;

  /// Whether there is a strip already.
  final bool shows;
}

final class NoticeAlert {
  const NoticeAlert(this.alert, {required this.value, required this.limit});

  final FleetAlert alert;
  final String value;
  final String limit;

  /// The same for as long as the alert is open.
  static String keyOf(FleetAlert alert) =>
      'critical ${alert.serverId} ${alert.metricId}';
}

bool _isNowOf(Place place, String server) =>
    place is NowPlace && place.serverId == server;

/// How long a server is silent before anybody hears of it.
const Duration kSilenceBeforeNotice = Duration(seconds: 5);

/// A pairing that ends sooner than this is news.
const Duration _soon = Duration(days: 3);

String _text(SharedText text, [Map<String, Object?>? values]) =>
    reactorText(text, values ?? const <String, Object?>{});

/// The notices for [facts], in the order in which they need a person. What the
/// open place says itself is not among them, unless a strip that shows would
/// go for it: with each change of the place everything under it would jump.
List<Notice> noticesFor(NoticeFacts facts) {
  final List<Notice> news = _noticesFor(facts, repeats: false);
  return news.isEmpty && facts.shows ? _noticesFor(facts, repeats: true) : news;
}

List<Notice> _noticesFor(NoticeFacts facts, {required bool repeats}) {
  final Place place = facts.place;
  final String? shown = switch (place) {
    ServerPlace(:final String serverId) => serverId,
    _ => null,
  };
  bool listed(NoticeServer server) =>
      !repeats &&
      switch (place) {
        ServersPlace(:final String? tag) => tag == null,
        NowPlace(:final String serverId) => server.proxy == serverId,
        _ => false,
      };
  final Set<String> listedIds = <String>{
    for (final NoticeServer server in facts.servers)
      if (listed(server)) server.id,
  };
  bool silent(NoticeServer server) =>
      server.ended == null &&
      !server.otherServer &&
      server.silentSince != null &&
      facts.now.difference(server.silentSince!) >= kSilenceBeforeNotice;
  final List<NoticeServer> elsewhere = <NoticeServer>[
    for (final NoticeServer server in facts.servers)
      if ((repeats || server.id != shown) && !listedIds.contains(server.id))
        server,
  ];
  final List<NoticeServer> unpaired = <NoticeServer>[
    for (final NoticeServer server in elsewhere)
      if (repeats || place != PairPlace(server: server.id)) server,
  ];
  final List<Notice> all = <Notice>[
    for (final NoticeServer server in facts.servers)
      if (server.id == shown &&
          (repeats || server.lastSeen != null) &&
          silent(server))
        _silentHere(server),
    ?_critical(facts, listedIds, repeats: repeats),
    ?_ended(unpaired),
    ?_other(unpaired),
    ?_silent(<NoticeServer>[
      for (final NoticeServer server in elsewhere)
        if (server.id != shown && silent(server)) server,
    ]),
    for (final NoticeServer server in facts.servers)
      if (_endsSoon(server, facts.now)) _expiring(server, facts),
    if (facts.listUnreadable)
      Notice(
        id: 'unreadable',
        tone: WorkTone.warning,
        text: _text(SharedText.noticeUnreadable),
        deeds: const <NoticeDeed>[NoticeDeed.saveCopy, NoticeDeed.startEmpty],
      ),
    if (!facts.keeps)
      Notice(
        id: 'keeps',
        tone: WorkTone.warning,
        text: _text(SharedText.noticeKeepsNothing),
        closes: NoticeEnd.visit,
        keys: const <String>['keeps'],
      ),
    for (final NoticeServer server in facts.servers)
      if (server.unsaved > 0) _unsaved(server),
    for (final NoticeServer server in facts.servers)
      if (server.drafts > 0) _drafts(server),
  ];
  return <Notice>[
    for (final Notice notice in all)
      if (notice.keys.isEmpty || !notice.keys.every(facts.closed.contains))
        notice,
  ];
}

String _silence(NoticeServer server) => server.lastSeen == null
    ? _text(SharedText.noticeSilent, <String, Object?>{'server': server.name})
    : _text(SharedText.noticeAway, <String, Object?>{
        'server': server.name,
        'time': clockText(server.lastSeen!),
      });

Notice _silentHere(NoticeServer server) => Notice(
  id: 'silent here',
  tone: WorkTone.problem,
  text: _silence(server),
  deeds: const <NoticeDeed>[NoticeDeed.tryNow],
  servers: <String>[server.id],
);

Notice? _critical(
  NoticeFacts facts,
  Set<String> listed, {
  required bool repeats,
}) {
  final Place place = facts.place;
  if (!repeats && place is AlertsPlace) return null;
  final List<NoticeAlert> news = <NoticeAlert>[
    for (final NoticeAlert each in facts.critical)
      if (!facts.closed.contains(NoticeAlert.keyOf(each.alert)) &&
          !listed.contains(each.alert.serverId) &&
          (repeats || !_isNowOf(place, each.alert.serverId)))
        each,
  ];
  if (news.isEmpty) return null;
  final Set<String> servers = <String>{
    for (final NoticeAlert each in news) each.alert.serverId,
  };
  final FleetAlert first = news.first.alert;
  return Notice(
    id: 'critical',
    tone: WorkTone.problem,
    text: news.length == 1
        ? _text(SharedText.noticeCritical, <String, Object?>{
            'server': shortName(first.serverName),
            'title': first.title,
            'value': news.first.value,
            'limit': news.first.limit,
          })
        : servers.length == 1
        ? _text(SharedText.noticeCriticalOn, <String, Object?>{
            'count': news.length,
            'server': shortName(first.serverName),
          })
        : _text(SharedText.noticeManyCritical, <String, Object?>{
            'count': news.length,
            'servers': servers.length,
          }),
    deeds: const <NoticeDeed>[NoticeDeed.open],
    servers: servers.toList(),
    place: servers.length == 1
        ? NowPlace(first.serverId, problem: first.metricId)
        : const AlertsPlace(),
    closes: NoticeEnd.acknowledges,
    keys: <String>[
      for (final NoticeAlert each in news) NoticeAlert.keyOf(each.alert),
    ],
  );
}

Notice? _ended(List<NoticeServer> servers) {
  final List<NoticeServer> ended = <NoticeServer>[
    for (final NoticeServer server in servers)
      if (server.ended != null) server,
  ];
  if (ended.isEmpty) return null;
  final bool one = ended.length == 1;
  return Notice(
    id: 'ended',
    tone: WorkTone.warning,
    text: one
        ? _text(SharedText.noticeEnded, <String, Object?>{
            'server': ended.first.name,
          })
        : _text(SharedText.noticeManyEnded, <String, Object?>{
            'count': ended.length,
          }),
    deeds: <NoticeDeed>[one ? NoticeDeed.pairAgain : NoticeDeed.show],
    servers: <String>[for (final NoticeServer server in ended) server.id],
    place: one ? PairPlace(server: ended.first.id) : const ServersPlace(),
    closes: NoticeEnd.kept,
    keys: <String>[for (final NoticeServer server in ended) server.ended!],
  );
}

Notice? _other(List<NoticeServer> servers) {
  final NoticeServer? other = servers
      .where((NoticeServer server) => server.otherServer)
      .firstOrNull;
  return other == null
      ? null
      : Notice(
          id: 'other ${other.id}',
          tone: WorkTone.warning,
          text: _text(SharedText.noticeOther, <String, Object?>{
            'server': other.name,
          }),
          deeds: const <NoticeDeed>[NoticeDeed.pairAgain],
          servers: <String>[other.id],
          place: PairPlace(server: other.id),
          closes: NoticeEnd.visit,
          keys: <String>['other ${other.id}'],
        );
}

Notice? _silent(List<NoticeServer> servers) {
  if (servers.isEmpty) return null;
  final List<String> ids = <String>[
    for (final NoticeServer server in servers) server.id,
  ];
  return Notice(
    id: 'silent',
    tone: WorkTone.warning,
    text: servers.length == 1
        ? _silence(servers.single)
        : _text(SharedText.noticeManyAway, <String, Object?>{
            'count': servers.length,
          }),
    deeds: const <NoticeDeed>[NoticeDeed.show],
    servers: ids,
    place: servers.length == 1 ? NowPlace(ids.single) : const ServersPlace(),
    closes: NoticeEnd.visit,
    // Another set of servers is another notice.
    keys: <String>['silent ${ids.join(' ')}'],
  );
}

bool _endsSoon(NoticeServer server, DateTime now) =>
    server.ended == null &&
    !server.live &&
    server.expiresAt != null &&
    server.expiresAt!.isAfter(now) &&
    server.expiresAt!.difference(now) <= _soon;

Notice _expiring(NoticeServer server, NoticeFacts facts) => Notice(
  id: 'expires ${server.id}',
  tone: WorkTone.warning,
  text: _text(SharedText.noticeEndsSoon, <String, Object?>{
    'server': server.name,
    'time': ageText(facts.now, server.expiresAt!),
  }),
  deeds: <NoticeDeed>[if (!_isNowOf(facts.place, server.id)) NoticeDeed.open],
  servers: <String>[server.id],
  place: NowPlace(server.id),
  closes: NoticeEnd.visit,
  keys: <String>['expires ${server.id}'],
);

Notice _unsaved(NoticeServer server) => Notice(
  id: 'unsaved ${server.id}',
  tone: WorkTone.accent,
  text: server.unsaved == 1
      ? _text(SharedText.noticeOneUnsaved, <String, Object?>{
          'server': server.name,
        })
      : _text(SharedText.noticeUnsaved, <String, Object?>{
          'count': server.unsaved,
          'server': server.name,
        }),
  deeds: const <NoticeDeed>[NoticeDeed.save, NoticeDeed.open],
  servers: <String>[server.id],
  place: server.unsavedPlace,
);

Notice _drafts(NoticeServer server) => Notice(
  id: 'drafts ${server.id}',
  tone: WorkTone.accent,
  text: server.drafts == 1
      ? _text(SharedText.noticeOneDraft, <String, Object?>{
          'server': server.name,
        })
      : _text(SharedText.noticeDrafts, <String, Object?>{
          'count': server.drafts,
          'server': server.name,
        }),
  deeds: const <NoticeDeed>[NoticeDeed.open],
  servers: <String>[server.id],
  place: server.draftsPlace,
);

/// When the notices for [facts] may change by time alone. Null for never.
Duration? nextNoticeChange(NoticeFacts facts) {
  Duration? next;
  for (final NoticeServer server in facts.servers) {
    if (server.silentSince case final DateTime since) {
      final Duration left = kSilenceBeforeNotice - facts.now.difference(since);
      if (left > Duration.zero && (next == null || left < next)) next = left;
    }
  }
  return next;
}
