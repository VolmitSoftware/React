library;

import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:math';
import 'dart:typed_data';

import 'package:react_web/model/heatmap.dart';
import 'package:react_web/model/identity_info.dart';
import 'package:react_web/model/player_navigation.dart';
import 'package:react_web/model/range_history.dart';
import 'package:react_web/model/relay_frame.dart';
import 'package:react_web/model/server_credential.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/model/snapshot.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/service/relay_connection_interface.dart';
import 'package:react_web/service/relay_react_client.dart';
import 'package:react_web/service/server_proof.dart';
import 'package:test/test.dart';

import '../support/gzip_io.dart';
import '../support/test_server_key.dart';

late TestServerKey _key;

/// A relay to a server signed by [_key]: `GET /api/v1/ping` with a
/// challenge answers with the server's proof unless [prove] is off.
class _FakeRelayConnection implements IRelayConnection {
  String? lastMethod;
  String? lastPath;
  Map<String, String>? lastHeaders;
  Object? lastBody;
  final List<String> paths = <String>[];
  final List<Map<String, String>> headersSent = <Map<String, String>>[];
  bool prove;

  final Map<String, RelayResponse> _responses;
  final RelayResponse? Function(String path)? respond;

  _FakeRelayConnection(this._responses, {this.prove = true, this.respond});

  @override
  Future<RelayResponse> request({
    required String method,
    required String path,
    required Map<String, String> headers,
    Object? body,
  }) async {
    paths.add(path);
    headersSent.add(Map<String, String>.from(headers));
    final String? challenge = headers[challengeHeader];
    if (path == '/api/v1/ping' &&
        challenge != null &&
        !_responses.containsKey(path)) {
      return RelayResponse(
        status: 200,
        body: <String, Object?>{
          'data': <String, Object?>{
            'protocolVersion': 3,
            'serverFingerprint': _key.fingerprint,
            'serverName': 'Lobby',
            'relayAvailable': true,
          },
        },
        headers: prove ? await _key.proof(challenge) : const <String, String>{},
      );
    }
    lastMethod = method;
    lastPath = path;
    lastHeaders = Map<String, String>.from(headers);
    lastBody = body;
    final RelayResponse? response = _responses[path] ?? respond?.call(path);
    if (response == null) {
      return RelayResponse(
        status: 404,
        body: <String, Object?>{
          'error': <String, Object?>{'message': 'not found'},
        },
      );
    }
    return response;
  }

  @override
  Future<void> close() async {}
}

RelayResponse _snapshotChunk(Uint8List archive, String path) {
  final Uri uri = Uri.parse(path);
  final int offset = int.parse(uri.queryParameters['offset']!);
  final int limit = int.parse(uri.queryParameters['limit']!);
  return RelayResponse(
    status: 200,
    body: <String, Object?>{
      'data': <String, Object?>{
        'filename': 'react-profile-Lobby.json.gz',
        'offset': offset,
        'total': archive.length,
        'bytes': base64.encode(
          Uint8List.sublistView(
            archive,
            offset,
            min(offset + limit, archive.length),
          ),
        ),
      },
    },
  );
}

void main() {
  late ServerCredential cred;

  setUpAll(() async {
    _key = await TestServerKey.create();
    cred = ServerCredential(
      id: 'srv-1',
      label: 'Test',
      host: 'localhost',
      port: 9696,
      bearer: 'test-bearer-token',
      serverKey: _key.serverKey,
      fingerprint: _key.fingerprint,
    );
  });

  group('RelayReactClient proof', () {
    test(
      'the bearer goes through the relay only after the server proved itself',
      () async {
        final _FakeRelayConnection conn = _FakeRelayConnection(
          <String, RelayResponse>{
            '/api/v1/whoami': RelayResponse(
              status: 200,
              body: <String, Object?>{
                'data': <String, Object?>{
                  'role': 'admin',
                  'scopes': <String>['read'],
                },
              },
            ),
          },
        );
        await RelayReactClient(conn, cred, inflate: inflateGzip).whoami();
        expect(conn.paths, <String>['/api/v1/ping', '/api/v1/whoami']);
        expect(conn.headersSent.first.keys, isNot(contains('Authorization')));
        expect(
          conn.headersSent.last['Authorization'],
          'Bearer test-bearer-token',
        );
      },
    );

    test(
      'a relay that cannot prove the server never sees the bearer',
      () async {
        final _FakeRelayConnection conn = _FakeRelayConnection(
          <String, RelayResponse>{},
          prove: false,
        );
        await expectLater(
          RelayReactClient(conn, cred, inflate: inflateGzip).whoami(),
          throwsA(isA<ReactWrongServer>()),
        );
        expect(conn.paths, <String>['/api/v1/ping']);
        expect(
          conn.headersSent.any(
            (Map<String, String> h) => h.containsKey('Authorization'),
          ),
          isFalse,
        );
      },
    );

    test('proves once, and again after the relay lost the server', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/whoami': RelayResponse(
            status: 503,
            body: <String, Object?>{
              'error': <String, Object?>{'code': 'server_offline'},
            },
          ),
        },
      );
      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );
      await expectLater(client.whoami(), throwsA(isA<ReactUnavailable>()));
      await expectLater(client.whoami(), throwsA(isA<ReactUnavailable>()));
      expect(conn.paths, <String>[
        '/api/v1/ping',
        '/api/v1/whoami',
        '/api/v1/ping',
        '/api/v1/whoami',
      ]);
    });
  });

  test(
    'a timed-out mutation reports an unknown outcome without retrying',
    () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/snapshots/profile-1': const RelayResponse(
            status: 504,
            body: <String, Object?>{
              'error': <String, Object?>{'code': 'relay_timeout'},
            },
          ),
        },
      );
      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );
      await expectLater(
        client.deleteSnapshot('profile-1'),
        throwsA(isA<ReactMutationOutcomeUnknown>()),
      );
      expect(conn.paths, <String>[
        '/api/v1/ping',
        '/api/v1/snapshots/profile-1',
      ]);
    },
  );

  test('an oversized response is scoped to that request', () async {
    final _FakeRelayConnection conn = _FakeRelayConnection(
      <String, RelayResponse>{
        '/api/v1/snapshots/large': const RelayResponse(
          status: 502,
          body: <String, Object?>{
            'error': <String, Object?>{'code': 'relay_response_too_large'},
          },
        ),
        '/api/v1/whoami': const RelayResponse(
          status: 200,
          body: <String, Object?>{
            'data': <String, Object?>{
              'role': 'admin',
              'scopes': <String>['read'],
            },
          },
        ),
      },
    );
    final RelayReactClient client = RelayReactClient(
      conn,
      cred,
      inflate: inflateGzip,
    );
    await expectLater(
      client.snapshot('large'),
      throwsA(isA<ReactRelayResponseTooLarge>()),
    );
    await client.whoami();
    expect(conn.paths, <String>[
      '/api/v1/ping',
      '/api/v1/snapshots/large/export/chunk?offset=0&limit=262144',
      '/api/v1/snapshots/large',
      '/api/v1/whoami',
    ]);
  });

  group('snapshot downloads', () {
    final SnapshotMeta meta = SnapshotMeta.fromJson(<String, Object?>{
      'id': 'large',
      'kind': 'profile',
      'label': 'Large profile',
    });

    test(
      'exports and opens a gzip document larger than a relay frame',
      () async {
        final Random random = Random(7);
        final String payload = base64.encode(
          List<int>.generate(1200000, (int _) => random.nextInt(256)),
        );
        final Uint8List archive = Uint8List.fromList(
          gzip.encode(
            utf8.encode(
              jsonEncode(<String, Object?>{
                'meta': meta.toJson(),
                'data': {'payload': payload},
              }),
            ),
          ),
        );
        expect(archive.length, greaterThan(1024 * 1024));
        final _FakeRelayConnection conn = _FakeRelayConnection(
          const <String, RelayResponse>{},
          respond: (String path) => path.contains('/export/chunk')
              ? _snapshotChunk(archive, path)
              : null,
        );
        final RelayReactClient client = RelayReactClient(
          conn,
          cred,
          inflate: inflateGzip,
        );
        final SnapshotExport download = await client.exportSnapshot(meta);
        expect(download.filename, 'react-profile-Lobby.json.gz');
        expect(download.gzipped, isTrue);
        expect(download.bytes, archive);
        final SnapshotDetail detail = await client.snapshot(meta.id);
        expect(detail.meta.label, meta.label);
        expect(detail.data['payload'], payload);
        expect(
          conn.paths
              .where((String path) => path.contains('/export/chunk'))
              .length,
          greaterThan(8),
        );
        expect(conn.paths, isNot(contains('/api/v1/snapshots/large')));
      },
    );

    test(
      'reduces the chunk size and retries a timed-out range in place',
      () async {
        final Uint8List archive = Uint8List(150000);
        final List<String> chunkRequests = <String>[];
        bool timedOut = false;
        final _FakeRelayConnection conn = _FakeRelayConnection(
          const <String, RelayResponse>{},
          respond: (String path) {
            chunkRequests.add(path);
            final Uri uri = Uri.parse(path);
            if (uri.queryParameters['limit'] == '262144') {
              return const RelayResponse(
                status: 502,
                body: <String, Object?>{
                  'error': {'code': 'relay_response_too_large'},
                },
              );
            }
            if (uri.queryParameters['offset'] == '131072' && !timedOut) {
              timedOut = true;
              return const RelayResponse(
                status: 504,
                body: <String, Object?>{
                  'error': {'code': 'relay_timeout'},
                },
              );
            }
            return _snapshotChunk(archive, path);
          },
        );
        final RelayReactClient client = RelayReactClient(
          conn,
          cred,
          inflate: inflateGzip,
          sleep: (_) async {},
        );
        expect((await client.exportSnapshot(meta)).bytes, archive);
        expect(
          chunkRequests.map((String path) => Uri.parse(path).query),
          <String>[
            'offset=0&limit=262144',
            'offset=0&limit=131072',
            'offset=131072&limit=131072',
            'offset=131072&limit=131072',
          ],
        );
      },
    );

    test(
      'uses the legacy representation when the chunk route is missing',
      () async {
        final Map<String, Object?> payload = <String, Object?>{
          'meta': meta.toJson(),
          'data': <String, Object?>{'samples': 12},
        };
        final _FakeRelayConnection conn = _FakeRelayConnection(
          <String, RelayResponse>{
            '/api/v1/snapshots/large': RelayResponse(
              status: 200,
              body: <String, Object?>{'data': payload},
            ),
          },
        );
        final RelayReactClient client = RelayReactClient(
          conn,
          cred,
          inflate: inflateGzip,
        );
        final SnapshotExport download = await client.exportSnapshot(meta);
        expect(download.gzipped, isFalse);
        expect(jsonDecode(utf8.decode(download.bytes)), payload);
        expect((await client.snapshot(meta.id)).data['samples'], 12);
      },
    );

    test('rejects a chunk that would leave a gap in the export', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/snapshots/large/export/chunk?offset=0&limit=262144':
              const RelayResponse(
                status: 200,
                body: <String, Object?>{
                  'data': {
                    'filename': 'profile.json.gz',
                    'offset': 1,
                    'total': 2,
                    'bytes': 'AA==',
                  },
                },
              ),
        },
      );
      await expectLater(
        RelayReactClient(conn, cred, inflate: inflateGzip).exportSnapshot(meta),
        throwsFormatException,
      );
      expect(conn.paths, hasLength(2));
    });
  });

  group('RelayReactClient.metricRange()', () {
    test('asks the relay for one stored range', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/metrics/range?range=1h': RelayResponse(
            status: 200,
            body: <String, Object?>{
              'data': <String, Object?>{
                'range': '1h',
                'stepMs': 10000,
                'fromMs': 0,
                'toMs': 3600000,
                'series': <Map<String, Object?>>[
                  <String, Object?>{
                    'id': 'tick-time',
                    'values': List<double>.filled(360, 4),
                  },
                ],
              },
            },
          ),
        },
      );

      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );
      final RangeHistory range = await client.metricRange(ChartRange.hour);

      expect(conn.lastPath, equals('/api/v1/metrics/range?range=1h'));
      expect(range.view(const <String>['tick-time']).times, hasLength(360));
    });
  });

  group('RelayReactClient for a server behind a proxy', () {
    test('proves the proxy and asks under the server path', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/network/servers/lobby/api/v1/identity': RelayResponse(
            status: 200,
            body: <String, Object?>{
              'data': <String, Object?>{
                'serverName': 'Lobby',
                'folia': false,
                'serverId': '10.0.0.2:25566',
              },
            },
          ),
        },
      );
      final ServerCredential proxy = cred.copyWith(relayUrl: 'wss://relay');
      final ServerCredential member = ServerCredential.networkMemberOf(
        proxy,
        'lobby',
        '/api/v1/network/servers/lobby',
      );

      final IdentityInfo info = await RelayReactClient(
        conn,
        member,
        inflate: inflateGzip,
      ).identity();

      expect(info.serverName, equals('Lobby'));
      expect(conn.paths.first, equals('/api/v1/ping'));
      expect(
        conn.lastPath,
        equals('/api/v1/network/servers/lobby/api/v1/identity'),
      );
    });
  });

  group('RelayReactClient.identity()', () {
    test(
      'returns IdentityInfo from 200 and sends GET with Authorization header',
      () async {
        final _FakeRelayConnection conn = _FakeRelayConnection(
          <String, RelayResponse>{
            '/api/v1/identity': RelayResponse(
              status: 200,
              body: <String, Object?>{
                'data': <String, Object?>{
                  'serverName': 'T',
                  'folia': true,
                  'serverId': 'aa:bb',
                },
              },
            ),
          },
        );

        final RelayReactClient client = RelayReactClient(
          conn,
          cred,
          inflate: inflateGzip,
        );
        final IdentityInfo info = await client.identity();

        expect(info.serverName, equals('T'));
        expect(info.folia, isTrue);
        expect(info.serverId, equals('aa:bb'));

        expect(conn.lastMethod, equals('GET'));
        expect(conn.lastPath, equals('/api/v1/identity'));
        expect(
          conn.lastHeaders?['Authorization'],
          equals('Bearer test-bearer-token'),
        );
      },
    );
  });

  group('RelayReactClient.metrics()', () {
    test('returns ServerSnapshot from a timestamped scalar response', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/metrics?compact=1': RelayResponse(
            status: 200,
            body: <String, Object?>{
              'data': <String, Object?>{
                'sequence': 5,
                'capturedAtMs': 1750000000000,
                'samplers': <Map<String, Object?>>[
                  <String, Object?>{
                    'id': 'cpu',
                    'name': 'CPU',
                    'value': 1.0,
                    'suffix': '%',
                    'display': '1',
                    'available': true,
                  },
                ],
              },
            },
          ),
        },
      );

      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );
      final ServerSnapshot snapshot = await client.metrics();

      expect(snapshot.byId.containsKey('cpu'), isTrue);
      expect(snapshot.byId['cpu']!.value, equals(1.0));
      expect(snapshot.seq, equals(5));
    });
  });

  group('RelayReactClient.heatmap()', () {
    test('uses the coordinate viewport query and decodes aggregates', () async {
      const String path =
          '/api/v1/heatmaps/entity-pressure?world=minecraft%3Aworld_nether&centerChunkX=-31&centerChunkZ=17&radius=64';
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          path: RelayResponse(
            status: 200,
            body: <String, Object?>{
              'data': <String, Object?>{
                'id': 'entity-pressure',
                'label': 'Entity Pressure',
                'world': 'minecraft:world_nether',
                'centerChunkX': -31,
                'centerChunkZ': 17,
                'radius': 64,
                'originChunkX': -96,
                'originChunkZ': -48,
                'width': 17,
                'height': 17,
                'cellSizeChunks': 8,
                'capturedAtMs': 1750000000000,
                'spawnChunkX': 0,
                'spawnChunkZ': 0,
                'worldBorder': null,
                'min': 0.0,
                'max': 9.0,
                'cells': <Map<String, Object?>>[
                  <String, Object?>{
                    'x': -32,
                    'z': 16,
                    'sizeChunks': 8,
                    'score': 9.0,
                    'averageScore': 6.5,
                    'samples': 20,
                  },
                ],
              },
            },
          ),
        },
      );

      final HeatmapGrid grid =
          await RelayReactClient(conn, cred, inflate: inflateGzip).heatmap(
            'entity-pressure',
            world: 'minecraft:world_nether',
            centerChunkX: -31,
            centerChunkZ: 17,
            radius: 64,
          );

      expect(conn.lastPath, equals(path));
      expect(grid.columns, equals(17));
      expect(grid.cells.single.averageScore, equals(6.5));
    });
  });

  group('RelayReactClient.executeConsole()', () {
    test('encodes command JSON before sending it through the relay', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/console/execute': RelayResponse(
            status: 202,
            body: <String, Object?>{
              'data': <String, Object?>{'dispatched': true},
            },
          ),
        },
      );

      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );

      expect(await client.executeConsole('say relay'), isTrue);
      expect(conn.lastMethod, equals('POST'));
      expect(conn.lastPath, equals('/api/v1/console/execute'));
      expect(conn.lastBody, equals('{"command":"say relay"}'));
      expect(
        int.tryParse(conn.lastHeaders?['X-React-Counter'] ?? ''),
        isNotNull,
      );
    });
  });

  group('RelayReactClient player navigation', () {
    test('lists and teleports an explicit player through relay RPC', () async {
      final _FakeRelayConnection connection = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/players': RelayResponse(
            status: 200,
            body: <String, Object?>{
              'data': <Map<String, Object?>>[
                <String, Object?>{'id': 'player-id', 'name': 'Alice'},
              ],
            },
          ),
          '/api/v1/players/player-id/teleport': RelayResponse(
            status: 202,
            body: <String, Object?>{
              'data': <String, Object?>{
                'playerId': 'player-id',
                'playerName': 'Alice',
                'status': 'queued',
                'worldKey': 'minecraft:overworld',
                'blockX': -24,
                'blockZ': 40,
              },
            },
          ),
        },
      );
      final RelayReactClient client = RelayReactClient(
        connection,
        cred,
        inflate: inflateGzip,
      );
      final List<OnlinePlayerInfo> players = await client.players();
      final PlayerTeleportResult result = await client.teleportPlayer(
        players.single.id,
        worldKey: 'minecraft:overworld',
        blockX: -24,
        blockZ: 40,
      );

      expect(result.status, equals('queued'));
      expect(connection.lastMethod, equals('POST'));
      expect(
        connection.lastBody,
        equals(
          '{"worldKey":"minecraft:overworld","blockX":-24,"blockZ":40,"confirm":true}',
        ),
      );
      expect(
        int.tryParse(connection.lastHeaders?['X-React-Counter'] ?? ''),
        isNotNull,
      );
    });
  });

  group('RelayReactClient error handling', () {
    test('401 throws ReactAuthException', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/identity': RelayResponse(
            status: 401,
            body: <String, Object?>{
              'error': <String, Object?>{'message': 'Unauthorized'},
            },
          ),
        },
      );

      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );

      await expectLater(client.identity(), throwsA(isA<ReactAuthException>()));
    });

    test('503 throws ReactUnavailable', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/identity': RelayResponse(
            status: 503,
            body: <String, Object?>{
              'error': <String, Object?>{'message': 'Service unavailable'},
            },
          ),
        },
      );

      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );

      await expectLater(client.identity(), throwsA(isA<ReactUnavailable>()));
    });

    test('200 with missing data field throws ReactUnavailable', () async {
      final _FakeRelayConnection conn = _FakeRelayConnection(
        <String, RelayResponse>{
          '/api/v1/identity': RelayResponse(
            status: 200,
            body: <String, Object?>{'other': 'stuff'},
          ),
        },
      );

      final RelayReactClient client = RelayReactClient(
        conn,
        cred,
        inflate: inflateGzip,
      );

      await expectLater(client.identity(), throwsA(isA<ReactUnavailable>()));
    });
  });
}
