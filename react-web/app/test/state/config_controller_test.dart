library;

import 'package:react_web/model/config_tree.dart';
import 'package:react_web/model/knob.dart';
import 'package:react_web/service/client_interfaces.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/config_controller.dart';
import 'package:test/test.dart';

ConfigTree _fakeTree(List<String> keys) => ConfigTree(
  sections: <ConfigSection>[
    ConfigSection(
      name: 'Performance',
      nodes: <Knob>[
        for (final String k in keys)
          Knob(key: k, label: k, type: KnobType.intType, value: 1),
      ],
    ),
  ],
);

class _FakeConfigClient implements IConfigClient {
  ConfigTree configResult = const ConfigTree();
  bool throwOnConfig = false;

  ConfigTree applyConfigResult = const ConfigTree();
  bool throwOnApplyConfig = false;
  Map<String, Object?>? capturedApplyConfigArgs;
  int applyConfigCallCount = 0;

  ConfigTree applyPresetResult = const ConfigTree();
  bool throwOnApplyPreset = false;
  String? capturedPresetName;

  @override
  Future<ConfigTree> config() async {
    if (throwOnConfig) throw const ReactUnavailable('forced');
    return configResult;
  }

  @override
  Future<ConfigTree> applyConfig(Map<String, Object?> changes) async {
    applyConfigCallCount++;
    capturedApplyConfigArgs = Map<String, Object?>.of(changes);
    if (throwOnApplyConfig) throw const ReactForbidden();
    return applyConfigResult;
  }

  @override
  Future<ConfigTree> applyPreset(String name) async {
    capturedPresetName = name;
    if (throwOnApplyPreset) throw const ReactForbidden();
    return applyPresetResult;
  }
}

void main() {
  group('ConfigController.load', () {
    test('sets tree and keeps unsaved edits on success', () async {
      final _FakeConfigClient client = _FakeConfigClient();
      client.configResult = _fakeTree(<String>['tick-rate']);
      int notifyCount = 0;
      final ConfigController controller = ConfigController(client)
        ..addListener(() => notifyCount++);

      controller.edit('stale', 99);
      await controller.load();

      expect(controller.tree.sections.length, equals(1));
      expect(controller.tree.sections[0].nodes[0].key, equals('tick-rate'));
      expect(controller.valueOf('stale'), 99);
      expect(controller.loading, isFalse);
      expect(controller.error, isNull);
      expect(notifyCount, greaterThanOrEqualTo(2));
    });

    test('sets error and reports the error on failure', () async {
      final _FakeConfigClient client = _FakeConfigClient();
      client.throwOnConfig = true;
      final ConfigController controller = ConfigController(client);

      await controller.load();

      expect(controller.tree.sections, isEmpty);
      expect(controller.loading, isFalse);
      expect(controller.error, isA<ReactUnavailable>());
      expect(controller.error, isA<ReactUnavailable>());
    });
  });

  group('ConfigController.edit', () {
    test('counts a change', () {
      final _FakeConfigClient client = _FakeConfigClient();
      final ConfigController controller = ConfigController(client);

      controller.edit('a.b', 5);

      expect(controller.editCount, 1);
      expect(controller.valueOf('a.b'), 5);
    });

    test('nothing is edited at first', () {
      final ConfigController controller = ConfigController(_FakeConfigClient());
      expect(controller.editCount, 0);
    });
  });

  group('ConfigController.saveEdits', () {
    test('sends every change in one request and replaces the tree', () async {
      final _FakeConfigClient client = _FakeConfigClient();
      client.applyConfigResult = _fakeTree(<String>['server-tick']);
      final ConfigController controller = ConfigController(client);

      controller.edit('tick-rate', 20);
      controller.edit('max-players', 100);
      await controller.saveEdits();

      expect(client.applyConfigCallCount, equals(1));
      expect(
        client.capturedApplyConfigArgs,
        equals(<String, Object?>{'tick-rate': 20, 'max-players': 100}),
      );
      expect(controller.tree.sections[0].nodes[0].key, equals('server-tick'));
      expect(controller.editCount, 0);
    });

    test('sends nothing without a change', () async {
      final _FakeConfigClient client = _FakeConfigClient();
      final ConfigController controller = ConfigController(client);

      await controller.saveEdits();

      expect(client.applyConfigCallCount, equals(0));
    });

    test('keeps the changes with the reason when it fails', () async {
      final _FakeConfigClient client = _FakeConfigClient();
      client.throwOnApplyConfig = true;
      Object? capturedError;
      final ConfigController controller = ConfigController(client);

      controller.edit('a.b', 5);
      capturedError = (await controller.saveEdits()).error;

      expect(capturedError, isA<ReactForbidden>());
      expect(controller.valueOf('a.b'), 5);
      expect(controller.editOf('a.b')!.error, isA<ReactForbidden>());
    });
  });

  group('ConfigController.applyPreset', () {
    test('replaces the tree and keeps the changes', () async {
      final _FakeConfigClient client = _FakeConfigClient();
      client.applyPresetResult = _fakeTree(<String>['preset-key']);
      final ConfigController controller = ConfigController(client);

      controller.edit('old-key', 42);
      await controller.applyPreset('balanced');

      expect(client.capturedPresetName, equals('balanced'));
      expect(controller.tree.sections[0].nodes[0].key, equals('preset-key'));
      expect(controller.valueOf('old-key'), 42);
    });

    test('reports the error when applyPreset throws', () async {
      final _FakeConfigClient client = _FakeConfigClient();
      client.throwOnApplyPreset = true;
      Object? capturedError;
      final ConfigController controller = ConfigController(client);

      capturedError = await controller.applyPreset('off');

      expect(capturedError, isA<ReactForbidden>());
    });
  });
}
