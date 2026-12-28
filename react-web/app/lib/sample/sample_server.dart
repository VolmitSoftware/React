import 'dart:convert';
import 'dart:typed_data';

import 'package:clock/clock.dart';
import 'package:http/http.dart' as http;

import 'sample_log.dart';
import 'sample_map.dart';
import 'sample_metrics.dart';
import 'sample_profile.dart';
import 'sample_refusal.dart';

/// Packs bytes as gzip.
typedef SamplePacker = Future<List<int>> Function(Uint8List bytes);

typedef _Reply = SampleJson? Function(
  String method,
  List<String> route,
  Map<String, String> query,
  SampleJson body,
  int nowMs,
);

/// One server that answers from recorded data, the way a real one does: its
/// readings move, writes stay for the visit, actions finish, the log goes on.
/// The page opened from disk and the tests both talk to it.
final class SampleServer {
  SampleServer(this._recorded, {required this._pack}) {
    final int now = clock.now().millisecondsSinceEpoch;
    _shift = now - _builtAt;
    answers = _moved(_recorded['answers'])! as SampleJson;
    final int? trouble = _recorded['troubleSinceMs'] as int?;
    _metrics = SampleMetrics(
      samplers: _list('metrics'),
      calm: <String, double>{
        for (final MapEntry<String, Object?> level
            in (_recorded['calm'] as SampleJson? ?? const <String, Object?>{})
                .entries)
          level.key: (level.value! as num).toDouble(),
      },
      troubleSinceMs: trouble == null ? null : trouble + _shift,
    );
    _log = SampleLog(<String>[
      for (final Object? line
          in answers['logs'] as List<Object?>? ?? const <Object?>[])
        line! as String,
    ], now);
    _profile = SampleProfile(answers);
  }

  final SampleJson _recorded;
  final SamplePacker _pack;
  late final SampleMetrics _metrics;
  late final SampleLog _log;
  late final SampleProfile _profile;
  late final int _shift;

  /// The answers by their path. A write changes them.
  late final SampleJson answers;

  final Map<String, int> _revisions = <String, int>{
    for (final String kind in const <String>[
      'features',
      'tweaks',
      'config',
      'worlds',
      'packs',
      'actions',
    ])
      kind: 1,
  };
  final Map<String, (int, String)> _runs = <String, (int, String)>{};
  int _sequence = 0;
  int _taken = 0;

  static const int _windowMs = 40 * 86400000;

  int get _builtAt => _recorded['builtAt']! as int;

  /// Copies [json] with its moments as far from now as they were from the
  /// recording. The moment of the recording itself means now and stays.
  Object? _moved(Object? json) => switch (json) {
    final int value
        when value != _builtAt && (value - _builtAt).abs() < _windowMs =>
      value + _shift,
    final Map<String, Object?> map => <String, Object?>{
      for (final MapEntry<String, Object?> entry in map.entries)
        entry.key: _moved(entry.value),
    },
    final List<Object?> list => <Object?>[
      for (final Object? item in list) _moved(item),
    ],
    _ => json,
  };

  Object? _current(Object? json, int nowMs) => switch (json) {
    final int value when value == _builtAt => nowMs,
    final Map<String, Object?> map => <String, Object?>{
      for (final MapEntry<String, Object?> entry in map.entries)
        entry.key: _current(entry.value, nowMs),
    },
    final List<Object?> list => <Object?>[
      for (final Object? item in list) _current(item, nowMs),
    ],
    _ => json,
  };

  List<SampleJson> _list(String path) => <SampleJson>[
    for (final Object? item
        in answers[path] as List<Object?>? ?? const <Object?>[])
      item! as SampleJson,
  ];

  SampleJson _named(String path, String id, {String key = 'id'}) => _list(path)
      .firstWhere(
        (SampleJson item) => item[key] == id,
        orElse: () => throw SampleRefusal.unknown(id),
      );

  void _need(String scope) {
    final SampleJson? pairing = answers['whoami'] as SampleJson?;
    final Object? scopes = pairing?['scopes'];
    if (scopes is! List<Object?> || !scopes.contains(scope)) {
      throw SampleRefusal(403, 'forbidden', 'Missing scope: $scope');
    }
  }

  /// Answers [request] on [path], the part of its address after `/api/v1/`.
  Future<http.Response> answer(http.Request request, String path) async {
    try {
      final Object? ended = _recorded['ended'];
      final String bearer = 'Bearer ${_recorded['token']}';
      if (path != 'ping' &&
          (ended != null || request.headers['Authorization'] != bearer)) {
        throw SampleRefusal(
          401,
          ended as String? ?? 'token_revoked',
          'The pairing has ended',
        );
      }
      if (request.method == 'DELETE' && path == 'token') {
        _recorded['ended'] = 'token_revoked';
        return http.Response('', 204);
      }
      final List<String> route = <String>[
        for (final String part in path.split('/')) Uri.decodeComponent(part),
      ];
      if (route case <String>['snapshots', final String id, 'export']) {
        return http.Response.bytes(
          await _pack(utf8.encode(jsonEncode(_snapshot(id)))),
          200,
          headers: const <String, String>{'content-type': 'application/gzip'},
        );
      }
      final int now = clock.now().millisecondsSinceEpoch;
      final Object? body = request.method == 'GET' || request.body.isEmpty
          ? null
          : jsonDecode(request.body);
      for (final _Reply reply in <_Reply>[_read, _write, _operate]) {
        final SampleJson? answer = reply(
          request.method,
          route,
          request.url.queryParameters,
          body is SampleJson ? body : const <String, Object?>{},
          now,
        );
        if (answer != null) return _json(200, _current(answer, now));
      }
      throw SampleRefusal.unknown(path);
    } on SampleRefusal catch (refusal) {
      return _json(refusal.status, <String, Object?>{
        'error': <String, Object?>{
          'message': refusal.message,
          'code': refusal.code,
        },
      });
    }
  }

  static http.Response _json(int status, Object? body) => http.Response.bytes(
    utf8.encode(jsonEncode(body)),
    status,
    headers: const <String, String>{
      'content-type': 'application/json; charset=utf-8',
    },
  );

  static SampleJson _data(Object? value) => <String, Object?>{'data': value};

  SampleJson? _read(
    String method,
    List<String> route,
    Map<String, String> query,
    SampleJson body,
    int nowMs,
  ) {
    if (method != 'GET') return null;
    final DateTime now = DateTime.fromMillisecondsSinceEpoch(nowMs);
    switch (route) {
      case <String>['whoami']:
        final SampleJson who = answers['whoami']! as SampleJson;
        return _data(<String, Object?>{
          ...who,
          // Each use of a pairing gives it its whole life again.
          'expiresAt': now
              .add(Duration(seconds: who['lifetimeSeconds']! as int))
              .toUtc()
              .toIso8601String(),
        });
      case <String>['metrics']:
        return _data(<String, Object?>{
          'sequence': ++_sequence,
          'capturedAtMs': nowMs,
          'samplers': _metrics.frame(now),
          'revisions': Map<String, int>.of(_revisions),
        });
      case <String>['metrics', 'catalog']:
        return _data(_metrics.catalog(now));
      case <String>['metrics', 'range']:
        final List<Object?> kept =
            query['ids']?.split(',') ??
            _recorded['rangeIds'] as List<Object?>? ??
            const <Object?>[];
        final SampleJson? range = _metrics.range(
          query['range'] ?? '',
          kept.cast<String>(),
          now,
        );
        if (range == null) {
          throw const SampleRefusal(400, 'bad_request', 'Unknown range');
        }
        return _data(range);
      case <String>['metrics', 'history']:
        final SampleJson? page = _metrics.history(query, now, _sequence);
        if (page == null) throw const SampleRefusal.unknown('metric');
        return _data(page);
      case <String>['logs']:
        _need('console:read');
        return _log.page(query, nowMs);
      case <String>['players']:
        _need('admin');
        return _data(answers['players']);
      case <String>['heatmaps', final String id]:
        return _data(_heatmap(id, query, nowMs));
      case <String>['profiler']:
        return _data(_profile.status(nowMs));
      case <String>['profiler', final String view]:
        return _data(_profile.view(view, query, nowMs));
      case <String>['snapshots']:
        return _data(<String, Object?>{
          'snapshots': <Object?>[
            for (final SampleJson snapshot in _list('snapshots').reversed)
              if (snapshot['meta'] case final SampleJson meta
                  when query['kind'] == null || meta['kind'] == query['kind'])
                meta,
          ],
        });
      case <String>['snapshots', final String id]:
        return _data(_snapshot(id));
      case <String>[
        ('features' || 'tweaks') && final String kind,
        final String id,
      ]:
        return _data(_named(kind, id));
      case <String>['actions', 'tickets', final String id]:
        return _run(id);
      default:
        final String path = route.join('/');
        return answers.containsKey(path) ? _data(answers[path]) : null;
    }
  }

  SampleJson? _write(
    String method,
    List<String> route,
    Map<String, String> query,
    SampleJson body,
    int nowMs,
  ) {
    Object? changed(String kind, Object? result) {
      _revisions[kind] = _revisions[kind]! + 1;
      return result;
    }

    switch ((method, route)) {
      case (
        'PUT',
        <String>[
          ('features' || 'tweaks') && final String kind,
          final String id,
          ...final List<String> rest,
        ],
      ):
        _need('op:execute');
        final SampleJson control = _named(kind, id);
        if (rest.isEmpty) {
          control['enabled'] = body['enabled'];
        } else {
          _setValues(control['knobs'], body);
        }
        return _data(changed(kind, control));
      case ('PUT', <String>['worlds', final String name]):
        _need('op:execute');
        return _data(
          changed('worlds', _named('worlds', name, key: 'name')..addAll(body)),
        );
      case ('PUT', <String>['config']):
        _need('admin');
        _setValues(answers['config'], body);
        return _data(changed('config', answers['config']));
      case ('POST', <String>['config', 'preset', final String preset]):
        _need('admin');
        final SampleJson? presets = _recorded['presets'] as SampleJson?;
        final Object? values = presets?[preset];
        if (values is! SampleJson) throw SampleRefusal.unknown(preset);
        _setValues(answers['config'], values);
        return _data(changed('config', answers['config']));
      case ('POST', <String>['plugin-api-packs', 'validate']):
        _need('admin');
        return _data(_checked(body['content'] as String? ?? ''));
      case (_, <String>['plugin-api-packs', final String id]):
        _need('admin');
        return _data(changed('packs', _changePack(method, id, body)));
      default:
        return null;
    }
  }

  SampleJson? _operate(
    String method,
    List<String> route,
    Map<String, String> query,
    SampleJson body,
    int nowMs,
  ) {
    switch ((method, route)) {
      case ('POST', <String>['actions', final String id, 'execute']):
        _need('op:execute');
        final SampleJson action = _named('actions', id);
        if (action['destructive'] == true) _need('admin');
        final String ticket = 'sample-${_runs.length + 1}';
        _runs[ticket] = (0, action['name'] as String? ?? id);
        _revisions['actions'] = _revisions['actions']! + 1;
        _log.add('INFO]: [React] Queued action $id as $ticket', nowMs);
        return _data(<String, Object?>{'ticketId': ticket, 'status': 'queued'});
      case ('POST', <String>['console', 'execute']):
        _need('console:execute');
        _log.add('INFO]: React Web issued: /${body['command']}', nowMs);
        return _data(const <String, Object?>{'dispatched': true});
      case ('POST', <String>['players', final String id, 'teleport']):
        _need('admin');
        return _data(<String, Object?>{
          ...body,
          'playerId': id,
          'playerName': _named('players', id)['name'],
          'status': 'queued',
        });
      case ('POST', <String>['profiler']):
        _need('op:execute');
        return _data(_profile.apply(body, nowMs));
      case ('POST', <String>['snapshots']):
        _need('op:execute');
        return _data(_take(body, nowMs));
      case ('DELETE', <String>['snapshots', final String id]):
        _need('op:execute');
        final SampleJson gone = _snapshot(id);
        (answers['snapshots']! as List<Object?>).remove(gone);
        return _data(gone['meta']);
      default:
        return null;
    }
  }

  /// A run is queued when it is asked for, runs at the next look and is done
  /// at the one after.
  SampleJson _run(String id) {
    final (int, String)? run = _runs[id];
    if (run == null) throw SampleRefusal.unknown(id);
    final (int looks, String name) = run;
    _runs[id] = (looks + 1, name);
    return <String, Object?>{
      'id': id,
      'state': looks == 0 ? 'running' : 'done',
      'message': looks == 0 ? '' : '$name finished',
    };
  }

  static void _setValues(Object? within, SampleJson values) {
    if (within is List<Object?>) {
      for (final Object? item in within) {
        _setValues(item, values);
      }
    } else if (within is SampleJson) {
      if (values.containsKey(within['key'])) {
        within['value'] = values[within['key']];
      }
      within.values.whereType<List<Object?>>().forEach(
        (List<Object?> items) => _setValues(items, values),
      );
    }
  }

  SampleJson _heatmap(String id, Map<String, String> query, int nowMs) =>
      sampleMap(
        _named('maps', id),
        atMs: nowMs,
        world: query['world'],
        centerX: int.tryParse(query['centerChunkX'] ?? ''),
        centerZ: int.tryParse(query['centerChunkZ'] ?? ''),
        radius: int.tryParse(query['radius'] ?? ''),
      );

  SampleJson _snapshot(String id) => _list('snapshots').firstWhere(
    (SampleJson snapshot) => (snapshot['meta']! as SampleJson)['id'] == id,
    orElse: () => throw SampleRefusal.unknown(id),
  );

  Object? _take(SampleJson body, int nowMs) {
    final String kind = body['kind'] as String? ?? '';
    final SampleJson data;
    final String summary;
    if (kind == 'profile') {
      data = _profile.freeze(nowMs, idle: body['idle'] == true);
      final SampleJson owners = data['owners']! as SampleJson;
      final List<Object?> ranked = owners['owners']! as List<Object?>;
      summary = '${owners['samples']} samples · ${ranked.length} owners';
    } else {
      final SampleJson wanted = body['heatmap']! as SampleJson;
      data = _heatmap(wanted['id']! as String, <String, String>{
        for (final MapEntry<String, Object?> entry in wanted.entries)
          if (entry.value != null) entry.key: '${entry.value}',
      }, nowMs);
      summary = '${data['label']} · ${data['world']} · r${data['radius']}';
    }
    final String label = (body['label'] as String? ?? '').trim();
    final String number = '${++_taken}';
    final SampleJson meta = <String, Object?>{
      'id': 'snap-sample-$number',
      'kind': kind,
      'label': label.isNotEmpty
          ? label
          : '${kind == 'profile' ? 'Profile' : 'Heatmap'} $number',
      'createdAt': nowMs,
      'server': (answers['identity']! as SampleJson)['serverName'],
      'bytes': jsonEncode(data).length ~/ 9,
      'summary': summary,
    };
    (answers['snapshots']! as List<Object?>).add(<String, Object?>{
      'meta': meta,
      'data': data,
    });
    return meta;
  }

  static final RegExp _packId = RegExp(
    r'^id\s*=\s*"([a-z0-9][a-z0-9._-]+)"',
    multiLine: true,
  );

  static SampleJson _checked(String content) {
    final String id = _packId.firstMatch(content)?.group(1) ?? '';
    final int metrics = RegExp(
      r'^\[\[metrics\]\]$',
      multiLine: true,
    ).allMatches(content).length;
    final bool valid =
        content.contains('schema = "react.plugin-api/v1"') &&
        id.isNotEmpty &&
        metrics > 0;
    return <String, Object?>{
      'valid': valid,
      'id': id,
      'metricCount': metrics,
      'message': valid ? 'Pack is valid' : 'Missing schema, id or [[metrics]]',
    };
  }

  Object? _changePack(String method, String id, SampleJson body) {
    final SampleJson catalog = answers['plugin-api-packs']! as SampleJson;
    final List<Object?> packs = catalog['packs']! as List<Object?>;
    final int index = packs.indexWhere(
      (Object? pack) => (pack! as SampleJson)['id'] == id,
    );
    if (method == 'DELETE') {
      if (index < 0) throw SampleRefusal.unknown(id);
      packs.removeAt(index);
      return catalog;
    }
    final SampleJson pack = <String, Object?>{
      if (index >= 0)
        ...packs[index]! as SampleJson
      else ...<String, Object?>{
        'id': id,
        'version': '1.0.0',
        'name': id,
        'authors': const <String>[],
        'targetPlugin': '',
        'targetVersion': '',
        'targetVersions': const <String>['*'],
        'enabled': true,
        'trusted': false,
        'state': 'DEGRADED',
        'detail': 'target-plugin-unavailable',
        'fileName': '$id.toml',
        'metrics': const <Object?>[],
      },
      'rawContent': body['content'],
    };
    if (index < 0) {
      packs.add(pack);
    } else {
      packs[index] = pack;
    }
    return pack;
  }
}
