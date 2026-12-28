import 'dart:async';
import 'dart:convert';
import 'dart:js_interop';
import 'dart:typed_data';

import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:react_web/host/app_files.dart';
import 'package:react_web/sample/sample_fleet.dart';

@JS('sampleText')
external String _text(String path);

@JS('samplePack')
external JSUint8Array _pack(JSUint8Array bytes);

@JS('sampleFleet')
external set _fleet(JSFunction value);

/// The files that Node reads.
final class _Files extends AppFiles {
  const _Files();

  @override
  Future<Uint8List> read(String path) async => utf8.encode(_text(path));
}

extension type _Answer._(JSObject _) implements JSObject {
  external factory _Answer({int status, String type, JSUint8Array bytes});
}

/// Gives the browser checks the sample servers of a page from disk, so that
/// a hosted page in a check talks to the same ones.
void main() {
  _fleet = _open.toJS;
}

JSFunction _open() {
  final http.Client requests =
      SampleFleet(
        const _Files(),
        pack: (Uint8List bytes) async => _pack(bytes.toJS).toDart,
      ).requests(
        MockClient((http.Request request) async {
          throw http.ClientException('Not a sample server', request.url);
        }),
      );
  JSPromise<_Answer> answer(
    String method,
    String url,
    String? authorization,
    String? body,
  ) => _ask(requests, method, url, authorization, body).toJS;
  return answer.toJS;
}

Future<_Answer> _ask(
  http.Client requests,
  String method,
  String url,
  String? authorization,
  String? body,
) async {
  final http.Request request = http.Request(method, Uri.parse(url));
  if (authorization != null) request.headers['Authorization'] = authorization;
  if (body != null) request.body = body;
  final http.Response response = await http.Response.fromStream(
    await requests.send(request),
  );
  return _Answer(
    status: response.statusCode,
    type: response.headers['content-type'] ?? '',
    bytes: response.bodyBytes.toJS,
  );
}
