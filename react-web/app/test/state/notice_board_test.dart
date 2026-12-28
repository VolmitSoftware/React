import 'package:arcane_ui/workbench.dart' show WorkTone;
import 'package:react_web/routes/place.dart';
import 'package:react_web/state/notices.dart';
import 'package:test/test.dart';

import '../support/snapshots.dart';

final DateTime _now = DateTime(2026, 11, 20, 14, 30);
final DateTime _seen = DateTime(2026, 11, 20, 14, 5);

NoticeServer _silent(
  String id, {
  Duration since = kSilenceBeforeNotice,
  String? proxy,
}) => NoticeServer(
  id: id,
  proxy: proxy,
  name: id.toUpperCase(),
  silentSince: _now.subtract(since),
  lastSeen: _seen,
);

NoticeAlert _alert(String server, {String metric = 'ticks-per-second'}) =>
    NoticeAlert(
      testAlert(server: server, metric: metric),
      value: '8.4',
      limit: '10',
    );

List<Notice> _of({
  Place place = const SettingsPlace(),
  List<NoticeServer> servers = const <NoticeServer>[],
  List<NoticeAlert> critical = const <NoticeAlert>[],
  bool listUnreadable = false,
  bool keeps = true,
  Set<String> closed = const <String>{},
  bool shows = false,
}) => noticesFor(
  NoticeFacts(
    now: _now,
    place: place,
    servers: servers,
    critical: critical,
    listUnreadable: listUnreadable,
    keeps: keeps,
    closed: closed,
    shows: shows,
  ),
);

void main() {
  group('A server that is silent', () {
    test('should be news after five seconds, and not before', () {
      expect(
        _of(
          servers: <NoticeServer>[
            _silent('a', since: const Duration(milliseconds: 4999)),
          ],
        ),
        isEmpty,
      );
      final Notice notice = _of(servers: <NoticeServer>[_silent('a')]).single;
      expect(notice.text, 'A has not answered since 14:05.');
      expect(notice.tone, WorkTone.warning);
      expect(notice.deeds, <NoticeDeed>[NoticeDeed.show]);
    });

    test('should be asked for again where it is on screen', () {
      final Notice notice = _of(
        place: const MapPlace('a'),
        servers: <NoticeServer>[_silent('a')],
      ).single;
      expect(notice.tone, WorkTone.problem);
      expect(notice.deeds, <NoticeDeed>[NoticeDeed.tryNow]);
      expect(notice.closes, NoticeEnd.never);
    });

    test('should leave it to the place that it has no values at all', () {
      expect(
        _of(
          place: const NowPlace('a'),
          servers: <NoticeServer>[
            NoticeServer(
              id: 'a',
              name: 'A',
              silentSince: _now.subtract(const Duration(minutes: 1)),
            ),
          ],
        ),
        isEmpty,
      );
    });

    test('should be one notice for several, until others join them', () {
      final List<NoticeServer> two = <NoticeServer>[_silent('a'), _silent('b')];
      final Notice notice = _of(servers: two).single;
      expect(notice.text, '2 servers do not answer.');
      expect(notice.place, const ServersPlace());
      expect(_of(servers: two, closed: notice.keys.toSet()), isEmpty);
      expect(
        _of(
          servers: <NoticeServer>[...two, _silent('c')],
          closed: notice.keys.toSet(),
        ),
        hasLength(1),
      );
    });

    test('should be looked at again when the five seconds are over', () {
      expect(
        nextNoticeChange(
          NoticeFacts(
            now: _now,
            place: const ServersPlace(),
            servers: <NoticeServer>[
              _silent('a', since: const Duration(seconds: 2)),
              _silent('b', since: const Duration(seconds: 9)),
            ],
          ),
        ),
        const Duration(seconds: 3),
      );
    });
  });

  group('A critical alert', () {
    test('should say the value and the limit, and lead to it', () {
      final Notice notice = _of(critical: <NoticeAlert>[_alert('a')]).single;
      expect(notice.text, 'A: Low TPS, 8.4, limit 10.');
      expect(notice.place, const NowPlace('a', problem: 'ticks-per-second'));
      expect(notice.closes, NoticeEnd.acknowledges);
    });

    test('should be counted once there are more', () {
      expect(
        _of(
          critical: <NoticeAlert>[
            _alert('a'),
            _alert('a', metric: 'tick-time'),
          ],
        ).single.text,
        '2 critical alerts on A.',
      );
      final Notice many = _of(critical: <NoticeAlert>[_alert('a'), _alert('b')])
          .single;
      expect(many.text, '2 critical alerts on 2 servers.');
      expect(many.place, const AlertsPlace());
    });

    test('should not repeat what the open place says', () {
      expect(
        _of(place: const NowPlace('a'), critical: <NoticeAlert>[_alert('a')]),
        isEmpty,
      );
      expect(
        _of(place: const AlertsPlace(), critical: <NoticeAlert>[_alert('a')]),
        isEmpty,
      );
      expect(
        _of(place: const NowPlace('b'), critical: <NoticeAlert>[_alert('a')]),
        hasLength(1),
      );
    });
  });

  group('A pairing', () {
    const NoticeServer over = NoticeServer(id: 'a', name: 'A', ended: 'a 1');

    test('should be news when it ended, unless its server shows', () {
      final Notice notice = _of(servers: <NoticeServer>[over]).single;
      expect(notice.text, 'The pairing with A ended.');
      expect(notice.place, const PairPlace(server: 'a'));
      expect(notice.closes, NoticeEnd.kept);
      expect(
        _of(place: const NowPlace('a'), servers: <NoticeServer>[over]),
        isEmpty,
      );
    });

    test('should stay closed until the server is paired again and ends', () {
      expect(
        _of(servers: <NoticeServer>[over], closed: <String>{'a 1'}),
        isEmpty,
      );
      expect(
        _of(
          servers: const <NoticeServer>[
            NoticeServer(id: 'a', name: 'A', ended: 'a 2'),
          ],
          closed: <String>{'a 1'},
        ),
        hasLength(1),
      );
    });

    test('should warn three days before the end while it is not used', () {
      NoticeServer ends(Duration after, {bool live = false}) => NoticeServer(
        id: 'a',
        name: 'A',
        live: live,
        expiresAt: _now.add(after),
      );
      expect(
        _of(servers: <NoticeServer>[ends(const Duration(days: 2))]).single.text,
        'The pairing with A ends in 2 d unless used.',
      );
      expect(
        _of(servers: <NoticeServer>[ends(const Duration(days: 4))]),
        isEmpty,
      );
      expect(
        _of(servers: <NoticeServer>[ends(const Duration(days: 2), live: true)]),
        isEmpty,
      );
    });

    test('should say that another server answers', () {
      final Notice notice = _of(
        servers: const <NoticeServer>[
          NoticeServer(id: 'a', name: 'A', otherServer: true),
        ],
      ).single;
      expect(notice.text, 'Another server answered instead of A.');
      expect(notice.deeds, <NoticeDeed>[NoticeDeed.pairAgain]);
    });
  });

  group('What the open place says itself', () {
    const NoticeServer over = NoticeServer(id: 'a', name: 'A', ended: 'a 1');
    const NoticeServer other = NoticeServer(
      id: 'b',
      name: 'B',
      otherServer: true,
    );
    List<String> ids(Place place, {String? proxy}) => <String>[
      for (final Notice each in _of(
        place: place,
        servers: <NoticeServer>[
          over,
          other,
          _silent('c', proxy: proxy),
          const NoticeServer(id: 'd', name: 'D', unsaved: 1),
        ],
        critical: <NoticeAlert>[_alert('d')],
      ))
        each.id,
    ];

    test('should not be repeated over the list of all servers', () {
      expect(ids(const ServersPlace()), <String>['unsaved d']);
      expect(ids(const ServersPlace(compare: 'tick-time')), hasLength(1));
    });

    test('should be said where a tag hides some of them', () {
      expect(ids(const ServersPlace(tag: 'eu')), hasLength(5));
    });

    test('should not ask for a new pairing where it is made', () {
      expect(ids(const PairPlace(server: 'a')), isNot(contains('ended')));
      expect(ids(const PairPlace(server: 'a')), contains('other b'));
      expect(ids(const PairPlace(server: 'b')), isNot(contains('other b')));
      expect(ids(const PairPlace()), hasLength(5));
    });

    test('should not be repeated on Now of a proxy that lists them', () {
      expect(ids(const NowPlace('p'), proxy: 'p'), isNot(contains('silent')));
      expect(ids(const MapPlace('p'), proxy: 'p'), contains('silent'));
      final List<Notice> critical = _of(
        place: const NowPlace('p'),
        servers: const <NoticeServer>[
          NoticeServer(id: 'a', name: 'A', proxy: 'p'),
          NoticeServer(id: 'b', name: 'B'),
        ],
        critical: <NoticeAlert>[_alert('a'), _alert('b')],
      );
      expect(critical.single.text, startsWith('B: Low TPS'));
    });

    test('should lead to no place that is open already', () {
      final NoticeServer ends = NoticeServer(
        id: 'a',
        name: 'A',
        expiresAt: _now.add(const Duration(days: 1)),
      );
      List<NoticeDeed> deeds(Place place) =>
          _of(place: place, servers: <NoticeServer>[ends]).single.deeds;
      expect(deeds(const NowPlace('a')), isEmpty);
      expect(deeds(const NowPlace('b')), <NoticeDeed>[NoticeDeed.open]);
    });

    test('should stay in a strip that would go with the place', () {
      List<String> stays(Place place) => <String>[
        for (final Notice each in _of(
          place: place,
          servers: <NoticeServer>[
            over,
            _silent('c'),
            const NoticeServer(id: 'd', name: 'D'),
          ],
          critical: <NoticeAlert>[_alert('d')],
          shows: true,
        ))
          each.id,
      ];
      expect(stays(const ServersPlace()), <String>[
        'critical',
        'ended',
        'silent',
      ]);
      expect(stays(const NowPlace('d')), <String>['ended', 'silent']);
      expect(
        _of(
          place: const NowPlace('d'),
          critical: <NoticeAlert>[_alert('d')],
          shows: true,
        ).single.id,
        'critical',
      );
      expect(_of(place: const ServersPlace(), shows: true), isEmpty);
    });
  });

  test('should say what this browser cannot do', () {
    final List<Notice> notices = _of(listUnreadable: true, keeps: false);
    expect(
      <String>[for (final Notice each in notices) each.id],
      <String>['unreadable', 'keeps'],
    );
    expect(notices.first.closes, NoticeEnd.never);
    expect(notices.first.deeds, <NoticeDeed>[
      NoticeDeed.saveCopy,
      NoticeDeed.startEmpty,
    ]);
    expect(notices.last.closes, NoticeEnd.visit);
  });

  test('should name edits that no open place shows', () {
    Notice unsaved(int count) => _of(
      servers: <NoticeServer>[
        NoticeServer(
          id: 'a',
          name: 'A',
          unsaved: count,
          unsavedPlace: const TuningPlace('a'),
        ),
      ],
    ).single;
    expect(unsaved(1).text, '1 change on A is not saved.');
    expect(unsaved(3).text, '3 changes on A are not saved.');
    expect(unsaved(3).tone, WorkTone.accent);
    expect(unsaved(3).deeds, <NoticeDeed>[NoticeDeed.save, NoticeDeed.open]);
    expect(unsaved(3).place, const TuningPlace('a'));
  });

  test('should not offer to save the text of a pack from elsewhere', () {
    final Notice notice = _of(
      servers: const <NoticeServer>[
        NoticeServer(
          id: 'a',
          name: 'A',
          drafts: 1,
          draftsPlace: PacksPlace('a', pack: 'towns'),
        ),
      ],
    ).single;
    expect(notice.text, 'An API pack on A is not saved.');
    expect(notice.deeds, <NoticeDeed>[NoticeDeed.open]);
    expect(notice.place, const PacksPlace('a', pack: 'towns'));
  });

  test('should put first what needs a person first', () {
    final List<Notice> notices = _of(
      place: const MapPlace('a'),
      servers: <NoticeServer>[
        _silent('a'),
        _silent('b'),
        const NoticeServer(id: 'c', name: 'C', ended: 'c 1'),
        const NoticeServer(id: 'd', name: 'D', otherServer: true),
        NoticeServer(
          id: 'e',
          name: 'E',
          expiresAt: _now.add(const Duration(days: 1)),
          unsaved: 2,
          unsavedPlace: const TuningPlace('e'),
        ),
      ],
      critical: <NoticeAlert>[_alert('f')],
      listUnreadable: true,
      keeps: false,
    );
    expect(
      <String>[for (final Notice each in notices) each.id],
      <String>[
        'silent here',
        'critical',
        'ended',
        'other d',
        'silent',
        'expires e',
        'unreadable',
        'keeps',
        'unsaved e',
      ],
    );
    final List<int> ranks = <int>[
      for (final Notice each in notices)
        <WorkTone>[
          WorkTone.problem,
          WorkTone.warning,
          WorkTone.accent,
        ].indexOf(each.tone),
    ];
    expect(ranks, List<int>.of(ranks)..sort());
  });
}
