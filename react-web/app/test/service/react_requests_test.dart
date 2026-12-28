import 'package:react_web/model/server_capabilities.dart';
import 'package:react_web/model/snapshot.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/service/react_requests.dart';
import 'package:test/test.dart';

/// Answers everything with [answer] and keeps what was asked.
final class _Asked extends ReactRequests {
  _Asked(this.answer);

  final Map<String, Object?> answer;
  final List<String> asked = <String>[];
  final List<bool> empty = <bool>[];

  @override
  Future<Map<String, Object?>> send(
    String method,
    String path, {
    Map<String, Object?>? body,
    bool mayBeEmpty = false,
  }) async {
    asked.add('$method $path');
    empty.add(mayBeEmpty);
    return answer;
  }

  @override
  Future<ServerCapabilities> ping() => throw UnimplementedError();

  @override
  Future<SnapshotExport> exportSnapshot(SnapshotMeta meta) =>
      throw UnimplementedError();

  @override
  Future<void> close() async {}
}

void main() {
  test('should ask for a world by its whole name', () async {
    final _Asked server = _Asked(<String, Object?>{
      'data': <String, Object?>{
        'key': 'a:b',
        'name': 'Sky #2/old?',
        'pressureMode': 'NORMAL',
        'budgetMs': 45.0,
        'panicMs': 60.0,
        'releaseMs': 30.0,
      },
    });
    await server.setWorld('Sky #2/old?', budgetMs: 45);
    expect(server.asked, <String>['PUT /worlds/Sky%20%232%2Fold%3F']);
  });

  test('should call an answer that is no snapshot a fault', () async {
    final _Asked server = _Asked(<String, Object?>{'samplers': 'none'});
    await expectLater(server.metrics(), throwsA(isA<ReactServerFault>()));
    await expectLater(server.owners(), throwsA(isA<ReactServerFault>()));
    await expectLater(server.identity(), throwsA(isA<ReactServerFault>()));
  });

  test('should end its own pairing without a body in return', () async {
    final _Asked server = _Asked(const <String, Object?>{});
    await server.endPairing();
    expect(server.asked, <String>['DELETE /token']);
    expect(server.empty, <bool>[true]);
  });

  test('should take no answer for a deleted snapshot only', () async {
    final _Asked server = _Asked(const <String, Object?>{});
    await server.deleteSnapshot('a b');
    expect(server.asked, <String>['DELETE /snapshots/a%20b']);
    expect(server.empty, <bool>[true]);
    await expectLater(server.config(), throwsA(isA<ReactServerFault>()));
    expect(server.empty, <bool>[true, false]);
  });
}
