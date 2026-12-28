import 'dart:convert';
import 'dart:math';

import 'package:crypto/crypto.dart';

const int linkVersion = 1;

/// 32 random bytes as text, for keys and nonces.
String newSecret() {
  final Random random = Random.secure();
  return _text(<int>[for (int at = 0; at < 32; at += 1) random.nextInt(256)]);
}

bool isSecret(Object? value) =>
    value is String && RegExp(r'^[\w-]{43}$').hasMatch(value);

/// What the side in [role] sends to show that it has [key]. [theirs] is the nonce of the side that checks.
String proofOf({
  required String key,
  required String editor,
  required String role,
  required String theirs,
  required String own,
}) => _text(
  Hmac(sha256, base64Url.decode(base64Url.normalize(key)))
      .convert(
        utf8.encode('mcp-link $linkVersion\n$editor\n$role\n$theirs\n$own'),
      )
      .bytes,
);

/// Takes the same time wherever the texts differ.
bool sameText(Object? one, String other) {
  if (one is! String || one.length != other.length) return false;
  int difference = 0;
  for (int at = 0; at < one.length; at += 1) {
    difference |= one.codeUnitAt(at) ^ other.codeUnitAt(at);
  }
  return difference == 0;
}

String _text(List<int> bytes) => base64Url.encode(bytes).replaceAll('=', '');
