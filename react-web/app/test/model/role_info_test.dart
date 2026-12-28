library;

import 'package:test/test.dart';

import 'package:react_web/model/role_info.dart';

void main() {
  group('RoleInfo.fromJson', () {
    test('parses operator role with read and execute scopes', () {
      final RoleInfo info = RoleInfo.fromJson(<String, Object?>{
        'role': 'operator',
        'scopes': <Object?>['read', 'op:execute'],
      });
      expect(info.role, equals('operator'));
      expect(info.canExecute, isTrue);
      expect(info.isAdmin, isFalse);
    });

    test('parses admin scopes -> isAdmin true', () {
      final RoleInfo info = RoleInfo.fromJson(<String, Object?>{
        'role': 'admin',
        'scopes': <Object?>['read', 'op:execute', 'console:execute', 'admin'],
      });
      expect(info.isAdmin, isTrue);
      expect(info.canExecuteConsole, isTrue);
    });

    test('parses a viewer, who may only read', () {
      final RoleInfo info = RoleInfo.fromJson(<String, Object?>{
        'role': 'viewer',
        'scopes': <Object?>['read'],
      });
      expect(info.canExecute, isFalse);
      expect(info.canExecuteConsole, isFalse);
      expect(info.isAdmin, isFalse);
    });

    test('missing scopes key yields empty list', () {
      final RoleInfo info = RoleInfo.fromJson(<String, Object?>{
        'role': 'viewer',
      });
      expect(info.scopes, isEmpty);
      expect(info.canExecute, isFalse);
    });
  });
}
