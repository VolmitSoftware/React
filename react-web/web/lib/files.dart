import 'dart:async';
import 'dart:js_interop';
import 'dart:typed_data';

import 'package:react_web/host/react_host.dart' show PickedText;
import 'package:web/web.dart' as web;

Future<PickedText?> pickText(List<String> types) {
  final Completer<PickedText?> picked = Completer<PickedText?>();
  final web.HTMLInputElement input = web.HTMLInputElement()
    ..type = 'file'
    ..accept = types.join(',');
  input.onChange.first.then((web.Event _) async {
    final web.File? file = input.files?.item(0);
    if (file == null) return picked.complete();
    try {
      final String text = (await file.text().toDart).toDart;
      picked.complete(PickedText(file.name, text));
    } catch (error, trace) {
      picked.completeError(error, trace);
    }
  });
  const web.EventStreamProvider<web.Event>('cancel')
      .forTarget(input)
      .first
      .then((web.Event _) => picked.complete());
  input.click();
  return picked.future;
}

Future<bool> saveFile(String name, String type, Uint8List bytes) async {
  try {
    final String url = web.URL.createObjectURL(
      web.Blob(<JSAny>[bytes.toJS].toJS, web.BlobPropertyBag(type: type)),
    );
    web.HTMLAnchorElement()
      ..href = url
      ..download = name
      ..click();
    web.URL.revokeObjectURL(url);
    return true;
  } on Object {
    return false;
  }
}

/// The clipboard exists only on a page over https, from this computer or
/// from disk.
Future<bool> copyText(String text) async {
  try {
    await web.window.navigator.clipboard.writeText(text).toDart;
    return true;
  } on Object {
    return false;
  }
}
