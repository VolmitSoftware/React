import 'dart:typed_data';

import 'package:http/http.dart' as http;

import '../host/app_files.dart';
import 'sample_metrics.dart' show SampleJson;
import 'sample_server.dart';
import 'samples.dart';

/// The recorded servers that a page opened from disk shows, read from
/// `sample/` beside it. They answer addresses that end in `.sample`.
final class SampleFleet implements Samples {
  SampleFleet(this._files, {required this._pack});

  final AppFiles _files;
  final SamplePacker _pack;
  final Map<String, Future<SampleServer>> _servers =
      <String, Future<SampleServer>>{};

  late final Future<SampleJson> _index = _files
      .json('sample/index.json')
      .then((Object? json) => json! as SampleJson);

  @override
  Future<List<Object?>> saved() async =>
      (await _index)['saved']! as List<Object?>;

  @override
  http.Client requests(http.Client others) => _SampleClient(this, others);

  Future<SampleServer> _server(String name) => _servers[name] ??= _files
      .json('sample/$name.json')
      .then((Object? json) => SampleServer(json! as SampleJson, pack: _pack));

  Future<http.Response> _answer(http.Request request) async {
    final Uri address = request.url;
    final SampleJson hosts = (await _index)['hosts']! as SampleJson;
    final SampleJson? paths = hosts[address.host] as SampleJson?;
    String? name;
    String path = address.path;
    // The longest path first, or a proxy would answer for its members.
    final List<String> bases = <String>[...?paths?.keys]
      ..sort((String a, String b) => b.length - a.length);
    for (final String base in bases) {
      if (!path.startsWith('$base/api/v1/')) continue;
      name = paths![base] as String?;
      path = path.substring(base.length + '/api/v1/'.length);
      break;
    }
    if (name == null) {
      throw http.ClientException('The server does not answer', address);
    }
    return (await _server(name)).answer(request, path);
  }
}

final class _SampleClient extends http.BaseClient {
  _SampleClient(this._fleet, this._others);

  final SampleFleet _fleet;
  final http.Client _others;

  @override
  Future<http.StreamedResponse> send(http.BaseRequest request) async {
    if (!Samples.answers(request.url.host) || request is! http.Request) {
      return _others.send(request);
    }
    final http.Response answer = await _fleet._answer(request);
    final Uint8List bytes = answer.bodyBytes;
    return http.StreamedResponse(
      Stream<List<int>>.value(bytes),
      answer.statusCode,
      contentLength: bytes.length,
      headers: answer.headers,
      request: request,
    );
  }

  @override
  void close() => _others.close();
}
