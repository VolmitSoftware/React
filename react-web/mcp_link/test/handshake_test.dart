import 'dart:convert';
import 'dart:io';

import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

void main() {
  test('proofs equal those of the program', () {
    final Json sample =
        jsonDecode(File('test/handshake.json').readAsStringSync()) as Json;
    String proof(String role, String theirs, String own) => proofOf(
      key: sample['key']! as String,
      editor: sample['editor']! as String,
      role: role,
      theirs: sample[theirs]! as String,
      own: sample[own]! as String,
    );
    expect(proof('page', 'hub', 'client'), sample['page']);
    expect(proof('peer', 'hub', 'client'), sample['peer']);
    expect(proof('hub', 'client', 'hub'), sample['welcome']);
  });

  test('secrets have 32 bytes and differ', () {
    final Set<String> all = <String>{
      for (int at = 0; at < 100; at += 1) newSecret(),
    };
    expect(all, hasLength(100));
    expect(all.every(isSecret), isTrue);
    expect(base64Url.decode(base64Url.normalize(all.first)), hasLength(32));
    expect(isSecret('short'), isFalse);
    expect(isSecret(null), isFalse);
  });

  test('texts are compared whatever they are', () {
    expect(sameText('abc', 'abc'), isTrue);
    expect(sameText('abd', 'abc'), isFalse);
    expect(sameText('ab', 'abc'), isFalse);
    expect(sameText(null, 'abc'), isFalse);
  });
}
