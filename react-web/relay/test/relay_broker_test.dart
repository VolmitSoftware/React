import 'package:react_web_relay/reactor_relay.dart';
import 'package:test/test.dart';

class _FakeSink implements RelaySink {
  final List<RelayFrame> sent = <RelayFrame>[];
  bool closed = false;
  String? closeMessage;

  @override
  void send(RelayFrame frame) {
    sent.add(frame);
  }

  @override
  void closeWithError(String message) {
    closed = true;
    closeMessage = message;
  }

  List<RelayFrame> get replies => <RelayFrame>[
    for (final RelayFrame frame in sent)
      if (frame.type != RelayFrameType.status) frame,
  ];

  List<bool?> get statuses => <bool?>[
    for (final RelayFrame frame in sent)
      if (frame.type == RelayFrameType.status) frame.online,
  ];
}

String _statusJson(String serverId, bool online) =>
    '{"type":"status","serverId":"$serverId","online":$online,'
    '"payload":{"online":$online,"requestTimeoutMillis":10000}}';

Map<String, dynamic> _routePayload({String method = 'GET', Object? body}) {
  return <String, dynamic>{
    'method': method,
    'path': '/api/v1/identity',
    'headers': <String, dynamic>{'Authorization': 'Bearer test'},
    'body': ?body,
  };
}

RelayFrame _route(String requestId, {String method = 'GET', Object? body}) {
  return RelayFrame(
    type: RelayFrameType.route,
    serverId: 'S1',
    requestId: requestId,
    payload: _routePayload(method: method, body: body),
  );
}

RelayFrame _response(String brokerRequestId, String marker) {
  return RelayFrame(
    type: RelayFrameType.data,
    serverId: 'S1',
    requestId: brokerRequestId,
    payload: <String, dynamic>{
      'status': 200,
      'body': <String, dynamic>{'marker': marker},
    },
  );
}

int _status(RelayFrame frame) => frame.payload!['status'] as int;

RelayFrame _metrics(
  String id,
  String token, {
  String path = '/api/v1/metrics',
}) => RelayFrame(
  type: RelayFrameType.route,
  serverId: 'S1',
  requestId: id,
  payload: <String, dynamic>{
    'method': 'GET',
    'path': path,
    'headers': <String, dynamic>{'Authorization': 'Bearer $token'},
  },
);

void main() {
  test(
    'coalesces only matching authorization and survives first waiter removal',
    () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink first = _FakeSink();
      final _FakeSink second = _FakeSink();
      final _FakeSink otherToken = _FakeSink();
      broker.registerServer('S1', agent);
      for (final _FakeSink app in <_FakeSink>[first, second, otherToken]) {
        broker.subscribeApp('S1', app);
      }
      broker.routeFromApp('S1', first, _metrics('first', 'token-a'));
      broker.routeFromApp('S1', second, _metrics('second', 'token-a'));
      broker.routeFromApp('S1', otherToken, _metrics('other', 'token-b'));
      expect(agent.sent, hasLength(2));
      expect(broker.pendingRequestCount, 3);
      broker.unregisterApp(first);
      broker.routeFromServer(
        'S1',
        agent,
        _response(agent.sent.first.requestId!, 'snapshot'),
      );
      expect(first.replies, isEmpty);
      expect(second.replies.single.requestId, 'second');
      expect(otherToken.replies, isEmpty);
      broker.unregisterServer('S1', agent);
      expect(_status(otherToken.replies.single), 503);
      expect(broker.pendingRequestCount, 0);
      broker.registerServer('S1', agent);
      broker.routeFromApp('S1', second, _metrics('next', 'token-a'));
      expect(agent.sent, hasLength(3));
      broker.unregisterApp(second);
    },
  );

  group('RelayBroker', () {
    test('rewrites broker request ID and restores the browser request ID', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);

      expect(broker.routeFromApp('S1', app, _route('client-1')), isTrue);
      expect(agent.sent, hasLength(1));
      final String brokerRequestId = agent.sent.single.requestId!;
      expect(brokerRequestId, isNot('client-1'));
      expect(broker.pendingRequestCount, 1);

      expect(
        broker.routeFromServer('S1', agent, _response(brokerRequestId, 'one')),
        isTrue,
      );

      expect(app.replies, hasLength(1));
      expect(app.replies.single.requestId, 'client-1');
      expect(app.replies.single.payload!['body'], <String, dynamic>{
        'marker': 'one',
      });
      expect(broker.pendingRequestCount, 0);
    });

    test('isolates two apps that use the same client request ID', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink appA = _FakeSink();
      final _FakeSink appB = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', appA);
      broker.subscribeApp('S1', appB);

      expect(broker.routeFromApp('S1', appA, _route('same-id')), isTrue);
      expect(broker.routeFromApp('S1', appB, _route('same-id')), isTrue);
      expect(agent.sent, hasLength(2));
      final String brokerIdA = agent.sent[0].requestId!;
      final String brokerIdB = agent.sent[1].requestId!;
      expect(brokerIdA, isNot(brokerIdB));
      expect(brokerIdA, isNot('same-id'));
      expect(brokerIdB, isNot('same-id'));

      broker.routeFromServer('S1', agent, _response(brokerIdB, 'B'));
      expect(appA.replies, isEmpty);
      expect(appB.replies, hasLength(1));
      expect(appB.replies.single.requestId, 'same-id');
      expect(appB.replies.single.payload!['body'], <String, dynamic>{
        'marker': 'B',
      });

      broker.routeFromServer('S1', agent, _response(brokerIdA, 'A'));
      expect(appA.replies, hasLength(1));
      expect(appA.replies.single.requestId, 'same-id');
      expect(appA.replies.single.payload!['body'], <String, dynamic>{
        'marker': 'A',
      });
      expect(appB.replies, hasLength(1));
    });

    test('drops unknown and already completed broker response IDs', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);

      expect(
        broker.routeFromServer('S1', agent, _response('unknown', 'bad')),
        isFalse,
      );
      expect(app.replies, isEmpty);

      broker.routeFromApp('S1', app, _route('client-1'));
      final String brokerRequestId = agent.sent.single.requestId!;
      expect(
        broker.routeFromServer(
          'S1',
          agent,
          _response(brokerRequestId, 'first'),
        ),
        isTrue,
      );
      expect(
        broker.routeFromServer(
          'S1',
          agent,
          _response(brokerRequestId, 'second'),
        ),
        isFalse,
      );
      expect(app.replies, hasLength(1));
    });

    test('rejects a response from a replaced agent connection', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink oldAgent = _FakeSink();
      final _FakeSink newAgent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', oldAgent);
      broker.subscribeApp('S1', app);
      broker.routeFromApp('S1', app, _route('client-1'));
      final String brokerRequestId = oldAgent.sent.single.requestId!;

      broker.registerServer('S1', newAgent);
      expect(oldAgent.closed, isTrue);
      expect(app.replies, hasLength(1));
      expect(_status(app.replies.single), 503);
      expect(
        broker.routeFromServer(
          'S1',
          oldAgent,
          _response(brokerRequestId, 'late'),
        ),
        isFalse,
      );
      expect(app.replies, hasLength(1));
    });

    test('removes every pending request when an app disconnects', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);
      broker.routeFromApp('S1', app, _route('one'));
      broker.routeFromApp('S1', app, _route('two'));
      expect(broker.pendingRequestCount, 2);

      broker.unregisterApp(app);

      expect(broker.pendingRequestCount, 0);
      expect(broker.appSessionCount, 0);
      for (final RelayFrame routed in agent.sent) {
        expect(
          broker.routeFromServer(
            'S1',
            agent,
            _response(routed.requestId!, 'late'),
          ),
          isFalse,
        );
      }
      expect(app.replies, isEmpty);
    });

    test('fails pending requests when the agent disconnects', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);
      broker.routeFromApp('S1', app, _route('client-1'));

      broker.unregisterServer('S1', agent);

      expect(broker.pendingRequestCount, 0);
      expect(app.replies, hasLength(1));
      expect(app.replies.single.requestId, 'client-1');
      expect(_status(app.replies.single), 503);
    });

    test('enforces the per-app pending request limit', () {
      const RelayLimits limits = RelayLimits(
        maxPendingRequestsPerApp: 1,
        maxPendingRequestsGlobal: 2,
      );
      final RelayBroker broker = RelayBroker(limits: limits);
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);

      expect(broker.routeFromApp('S1', app, _route('one')), isTrue);
      expect(broker.routeFromApp('S1', app, _route('two')), isFalse);

      expect(agent.sent, hasLength(1));
      expect(app.replies, hasLength(1));
      expect(app.replies.single.requestId, 'two');
      expect(_status(app.replies.single), 429);
      broker.unregisterApp(app);
    });

    test('enforces the global pending request limit across apps', () {
      const RelayLimits limits = RelayLimits(
        maxPendingRequestsPerApp: 1,
        maxPendingRequestsGlobal: 1,
      );
      final RelayBroker broker = RelayBroker(limits: limits);
      final _FakeSink agent = _FakeSink();
      final _FakeSink appA = _FakeSink();
      final _FakeSink appB = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', appA);
      broker.subscribeApp('S1', appB);

      expect(broker.routeFromApp('S1', appA, _route('one')), isTrue);
      expect(broker.routeFromApp('S1', appB, _route('two')), isFalse);

      expect(agent.sent, hasLength(1));
      expect(appA.replies, isEmpty);
      expect(appB.replies, hasLength(1));
      expect(_status(appB.replies.single), 503);
      broker.unregisterApp(appA);
      broker.unregisterApp(appB);
    });

    test('rejects duplicate pending IDs within one app connection', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);

      expect(broker.routeFromApp('S1', app, _route('same')), isTrue);
      expect(broker.routeFromApp('S1', app, _route('same')), isFalse);

      expect(agent.sent, hasLength(1));
      expect(app.replies, hasLength(1));
      expect(_status(app.replies.single), 409);
      broker.unregisterApp(app);
    });

    test(
      'expires pending requests and restores the browser request ID',
      () async {
        const RelayLimits limits = RelayLimits(
          requestTimeout: Duration(milliseconds: 20),
        );
        final RelayBroker broker = RelayBroker(limits: limits);
        final _FakeSink agent = _FakeSink();
        final _FakeSink app = _FakeSink();
        broker.registerServer('S1', agent);
        broker.subscribeApp('S1', app);
        broker.routeFromApp('S1', app, _route('client-timeout'));

        await Future<void>.delayed(const Duration(milliseconds: 60));

        expect(broker.pendingRequestCount, 0);
        expect(app.replies, hasLength(1));
        expect(app.replies.single.requestId, 'client-timeout');
        expect(_status(app.replies.single), 504);
      },
    );

    test('requires mutating bodies to be pre-encoded JSON strings', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);

      expect(
        broker.routeFromApp(
          'S1',
          app,
          _route('bad-body', method: 'PUT', body: <String, dynamic>{'x': 1}),
        ),
        isFalse,
      );

      expect(agent.sent, isEmpty);
      expect(_status(app.replies.single), 400);
      final Map<String, dynamic> responseBody =
          app.replies.single.payload!['body'] as Map<String, dynamic>;
      final Map<String, dynamic> error =
          responseBody['error'] as Map<String, dynamic>;
      expect(error['message'], contains('JSON-encoded string'));
    });

    test('preserves an encoded mutating request body exactly', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', app);
      const String body = '{"enabled":true}';

      expect(
        broker.routeFromApp(
          'S1',
          app,
          _route('put', method: 'PUT', body: body),
        ),
        isTrue,
      );

      expect(agent.sent.single.payload!['body'], body);
      broker.unregisterApp(app);
    });

    test('offline subscription and request return scoped errors', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink app = _FakeSink();
      broker.subscribeApp('S1', app);
      expect(app.replies, hasLength(1));
      expect(app.replies.first.type, RelayFrameType.error);

      expect(broker.routeFromApp('S1', app, _route('offline')), isFalse);

      expect(app.replies, hasLength(2));
      expect(app.replies.last.requestId, 'offline');
      expect(_status(app.replies.last), 503);
    });

    test('broadcasts offline then online status across an agent reconnect', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final _FakeSink appA = _FakeSink();
      final _FakeSink appB = _FakeSink();
      final _FakeSink otherServer = _FakeSink();
      broker.registerServer('S1', agent);
      broker.subscribeApp('S1', appA);
      broker.subscribeApp('S1', appB);
      broker.subscribeApp('S2', otherServer);

      broker.unregisterServer('S1', agent);
      broker.unregisterServer('S1', agent);
      broker.registerServer('S1', _FakeSink());

      expect(appA.statuses, <bool>[true, false, true]);
      expect(appB.statuses, <bool>[true, false, true]);
      expect(appA.sent[1].encode(), _statusJson('S1', false));
      expect(appA.sent[2].encode(), _statusJson('S1', true));
      expect(otherServer.statuses, <bool>[false]);
    });

    test('subscribe while offline sends status before the offline error', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink app = _FakeSink();
      broker.subscribeApp('S1', app);

      expect(app.sent, hasLength(2));
      expect(app.sent[0].encode(), _statusJson('S1', false));
      expect(app.sent[1].type, RelayFrameType.error);
      expect(app.sent[1].payload!['message'], 'server offline');
    });

    test('subscribe while online sends only an online status', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', _FakeSink());
      broker.subscribeApp('S1', app);

      expect(app.sent.single.encode(), _statusJson('S1', true));
    });

    test('a replaced registration sends one online status and no offline', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink oldAgent = _FakeSink();
      final _FakeSink newAgent = _FakeSink();
      final _FakeSink app = _FakeSink();
      broker.registerServer('S1', oldAgent);
      broker.subscribeApp('S1', app);

      broker.registerServer('S1', newAgent);
      broker.unregisterServer('S1', oldAgent);

      expect(app.statuses, <bool>[true, true]);
      expect(broker.isOnline('S1'), isTrue);
    });

    test('coalesces compact and full metrics polls separately', () {
      const String compactPath = '/api/v1/metrics?compact=1';
      final RelayBroker broker = RelayBroker();
      final _FakeSink agent = _FakeSink();
      final List<_FakeSink> full = <_FakeSink>[_FakeSink(), _FakeSink()];
      final List<_FakeSink> compact = <_FakeSink>[_FakeSink(), _FakeSink()];
      broker.registerServer('S1', agent);
      for (final _FakeSink app in <_FakeSink>[...full, ...compact]) {
        broker.subscribeApp('S1', app);
      }
      for (final _FakeSink app in full) {
        broker.routeFromApp('S1', app, _metrics('full', 'token-a'));
      }
      for (final _FakeSink app in compact) {
        broker.routeFromApp(
          'S1',
          app,
          _metrics('compact', 'token-a', path: compactPath),
        );
      }

      expect(agent.sent, hasLength(2));
      final RelayFrame compactRoute = agent.sent.singleWhere(
        (RelayFrame frame) => frame.payload!['path'] == compactPath,
      );
      final RelayFrame fullRoute = agent.sent.singleWhere(
        (RelayFrame frame) => frame.payload!['path'] == '/api/v1/metrics',
      );

      broker.routeFromServer(
        'S1',
        agent,
        _response(compactRoute.requestId!, 'compact-body'),
      );
      for (final _FakeSink app in compact) {
        expect(app.replies.single.requestId, 'compact');
        expect(app.replies.single.payload!['body'], <String, dynamic>{
          'marker': 'compact-body',
        });
      }
      for (final _FakeSink app in full) {
        expect(app.replies, isEmpty);
      }

      broker.routeFromServer(
        'S1',
        agent,
        _response(fullRoute.requestId!, 'full-body'),
      );
      for (final _FakeSink app in full) {
        expect(app.replies.single.payload!['body'], <String, dynamic>{
          'marker': 'full-body',
        });
      }
      expect(broker.pendingRequestCount, 0);
    });

    test('online and session counts reflect registrations', () {
      final RelayBroker broker = RelayBroker();
      final _FakeSink agentA = _FakeSink();
      final _FakeSink agentB = _FakeSink();
      final _FakeSink app = _FakeSink();
      expect(broker.onlineCount, 0);
      expect(broker.appSessionCount, 0);

      broker.registerServer('A', agentA);
      broker.registerServer('B', agentB);
      broker.subscribeApp('A', app);

      expect(broker.onlineCount, 2);
      expect(broker.appSessionCount, 1);
      broker.unregisterServer('A', agentA);
      broker.unregisterApp(app);
      expect(broker.onlineCount, 1);
      expect(broker.appSessionCount, 0);
    });
  });
}
