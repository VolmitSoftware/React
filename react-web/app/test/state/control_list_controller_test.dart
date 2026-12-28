library;

import 'dart:async';

import 'package:react_web/model/control_item.dart';
import 'package:react_web/model/knob.dart';
import 'package:react_web/model/world_settings.dart';
import 'package:react_web/service/client_interfaces.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:react_web/state/control_list_controller.dart';
import 'package:react_web/state/edits.dart';
import 'package:test/test.dart';

ControlItem _item(
  String id, {
  bool enabled = false,
  List<Knob> knobs = const <Knob>[],
}) => ControlItem(
  id: id,
  name: id,
  category: 'test',
  enabled: enabled,
  description: '',
  knobs: knobs,
);

Knob _knob(String key, Object? value) =>
    Knob(key: key, label: key, type: KnobType.intType, value: value);

class _FakeControlClient implements IControlClient {
  List<ControlItem> featuresResult = <ControlItem>[];
  bool throwOnFeatures = false;

  List<ControlItem> tweaksResult = <ControlItem>[];
  bool throwOnTweaks = false;

  int setFeatureEnabledCallCount = 0;
  Future<ControlItem> Function(String id, bool enabled)? onSetFeatureEnabled;

  int setTweakEnabledCallCount = 0;
  Future<ControlItem> Function(String id, bool enabled)? onSetTweakEnabled;

  Future<ControlItem> Function(String id, Map<String, Object?> knobs)?
  onSetFeatureConfig;
  Future<ControlItem> Function(String id, Map<String, Object?> knobs)?
  onSetTweakConfig;

  @override
  Future<List<ControlItem>> features() async {
    if (throwOnFeatures) throw const ReactUnavailable('forced');
    return featuresResult;
  }

  @override
  Future<ControlItem> feature(String id) async => throw UnimplementedError();

  @override
  Future<ControlItem> setFeatureEnabled(String id, bool enabled) {
    setFeatureEnabledCallCount++;
    if (onSetFeatureEnabled != null) return onSetFeatureEnabled!(id, enabled);
    throw UnimplementedError();
  }

  @override
  Future<ControlItem> setFeatureConfig(String id, Map<String, Object?> knobs) {
    if (onSetFeatureConfig != null) return onSetFeatureConfig!(id, knobs);
    throw UnimplementedError();
  }

  @override
  Future<List<ControlItem>> tweaks() async {
    if (throwOnTweaks) throw const ReactUnavailable('forced');
    return tweaksResult;
  }

  @override
  Future<ControlItem> tweak(String id) async => throw UnimplementedError();

  @override
  Future<ControlItem> setTweakEnabled(String id, bool enabled) {
    setTweakEnabledCallCount++;
    if (onSetTweakEnabled != null) return onSetTweakEnabled!(id, enabled);
    throw UnimplementedError();
  }

  @override
  Future<ControlItem> setTweakConfig(String id, Map<String, Object?> knobs) {
    if (onSetTweakConfig != null) return onSetTweakConfig!(id, knobs);
    throw UnimplementedError();
  }

  @override
  Future<List<WorldSettings>> worlds() async => <WorldSettings>[];

  @override
  Future<WorldSettings> setWorld(
    String name, {
    double? budgetMs,
    double? panicMs,
    double? releaseMs,
  }) async => throw UnimplementedError();
}

void main() {
  group('ControlListController.load (features)', () {
    test('populates items and clears loading on success', () async {
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[_item('a'), _item('b')];
      int notifyCount = 0;
      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      )..addListener(() => notifyCount++);

      await controller.load();

      expect(controller.items.length, equals(2));
      expect(controller.items[0].id, equals('a'));
      expect(controller.items[1].id, equals('b'));
      expect(controller.loading, isFalse);
      expect(controller.error, isNull);
      expect(notifyCount, greaterThanOrEqualTo(2));
    });

    test('sets error and reports the error on failure', () async {
      final _FakeControlClient client = _FakeControlClient();
      client.throwOnFeatures = true;
      int notifyCount = 0;
      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      )..addListener(() => notifyCount++);

      await controller.load();

      expect(controller.items, isEmpty);
      expect(controller.loading, isFalse);
      expect(controller.error, isA<ReactUnavailable>());
      expect(controller.error, isA<ReactUnavailable>());
      expect(notifyCount, greaterThanOrEqualTo(2));
    });
  });

  group('ControlListController.load (tweaks)', () {
    test('uses tweaks() when isTweaks is true', () async {
      final _FakeControlClient client = _FakeControlClient();
      client.tweaksResult = <ControlItem>[_item('t1')];
      final ControlListController controller = ControlListController(
        client,
        isTweaks: true,
      );

      await controller.load();

      expect(controller.items.length, equals(1));
      expect(controller.items[0].id, equals('t1'));
    });
  });

  group('ControlListController.toggle optimism', () {
    test('applies optimistic update before server responds', () async {
      final Completer<ControlItem> completer = Completer<ControlItem>();
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[_item('a', enabled: false)];
      client.onSetFeatureEnabled = (String id, bool enabled) =>
          completer.future;

      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      );
      await controller.load();

      final Future<void> pending = controller.toggle('a', true);

      expect(
        controller.items.firstWhere((ControlItem i) => i.id == 'a').enabled,
        isTrue,
        reason: 'optimistic update must be visible synchronously before server responds',
      );

      completer.complete(_item('a', enabled: true));
      await pending;

      expect(
        controller.items.firstWhere((ControlItem i) => i.id == 'a').enabled,
        isTrue,
      );
    });

    test('replaces item with server result after future completes', () async {
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[_item('a', enabled: false)];
      final ControlItem serverItem = _item('a', enabled: true);
      client.onSetFeatureEnabled = (String id, bool enabled) async =>
          serverItem;

      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      );
      await controller.load();
      await controller.toggle('a', true);

      expect(
        controller.items.firstWhere((ControlItem i) => i.id == 'a'),
        same(serverItem),
      );
    });
  });

  group('a switch that is pressed again before the answer', () {
    late List<(bool, Completer<ControlItem>)> sent;
    late ControlListController controller;
    late List<bool> seen;

    setUp(() async {
      sent = <(bool, Completer<ControlItem>)>[];
      seen = <bool>[];
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[_item('a', enabled: true)];
      client.onSetFeatureEnabled = (String id, bool enabled) {
        final Completer<ControlItem> answer = Completer<ControlItem>();
        sent.add((enabled, answer));
        return answer.future;
      };
      controller = ControlListController(client, isTweaks: false);
      await controller.load();
      controller.addListener(() => seen.add(controller.items.single.enabled));
    });

    void answer(int index) =>
        sent[index].$2.complete(_item('a', enabled: sent[index].$1));

    test('stays where the last press put it', () async {
      final Future<Object?> off = controller.toggle('a', false);
      final Future<Object?> on = controller.toggle('a', true);
      expect(sent, hasLength(1), reason: 'the second waits for the first');
      seen.clear();
      answer(0);
      await pumpEventQueue();
      expect(sent.map(((bool, Completer<ControlItem>) each) => each.$1), <bool>[
        false,
        true,
      ]);
      answer(1);
      expect(await off, isNull);
      expect(await on, isNull);
      expect(seen, everyElement(isTrue));
      expect(controller.items.single.enabled, isTrue);
    });

    test('shows what the server has when the last write fails', () async {
      final Future<Object?> off = controller.toggle('a', false);
      final Future<Object?> on = controller.toggle('a', true);
      answer(0);
      await pumpEventQueue();
      sent[1].$2.completeError(const ReactConflict());
      expect(await off, isA<ReactConflict>());
      expect(await on, isA<ReactConflict>());
      expect(controller.items.single.enabled, isFalse);
    });

    test('sends nothing more when it is back where it was sent', () async {
      final Future<Object?> off = controller.toggle('a', false);
      controller
        ..toggle('a', true).ignore()
        ..toggle('a', false).ignore();
      answer(0);
      expect(await off, isNull);
      expect(sent, hasLength(1));
      expect(controller.items.single.enabled, isFalse);
    });
  });

  group('ControlListController.toggle rollback', () {
    test(
      'restores previous value and reports the error on server failure',
      () async {
        final _FakeControlClient client = _FakeControlClient();
        client.featuresResult = <ControlItem>[_item('a', enabled: false)];
        client.onSetFeatureEnabled = (String id, bool enabled) async =>
            throw const ReactConflict();

        Object? capturedError;
        final ControlListController controller = ControlListController(
          client,
          isTweaks: false,
        );
        await controller.load();
        capturedError = await controller.toggle('a', true);

        expect(
          controller.items.firstWhere((ControlItem i) => i.id == 'a').enabled,
          isFalse,
          reason: 'must roll back to previous value when server throws',
        );
        expect(capturedError, isA<ReactConflict>());
      },
    );
  });

  group('ControlListController.saveEdits', () {
    test('the typed value shows before and after the server answers', () async {
      final Knob initialKnob = _knob('speed', 10);
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[
        _item('a', knobs: <Knob>[initialKnob]),
      ];
      final Completer<ControlItem> completer = Completer<ControlItem>();
      client.onSetFeatureConfig = (String id, Map<String, Object?> knobs) =>
          completer.future;

      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      );
      await controller.load();

      controller.stageKnob('a', 'speed', 99);
      final Future<void> pending = controller.saveEdits();

      final ControlItem optimisticItem = controller.items.firstWhere(
        (ControlItem i) => i.id == 'a',
      );
      expect(
        optimisticItem.knobs.firstWhere((Knob k) => k.key == 'speed').value,
        equals(99),
        reason: 'optimistic knob value must be visible before server responds',
      );

      final ControlItem serverItem = _item(
        'a',
        knobs: <Knob>[_knob('speed', 99)],
      );
      completer.complete(serverItem);
      await pending;

      expect(
        controller.items
            .firstWhere((ControlItem i) => i.id == 'a')
            .knobs
            .firstWhere((Knob k) => k.key == 'speed')
            .value,
        equals(99),
      );
    });

    test('what fails stays staged with its reason', () async {
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[
        _item('a', knobs: <Knob>[_knob('speed', 10)]),
        _item('b', knobs: <Knob>[_knob('speed', 10)]),
      ];
      client.onSetFeatureConfig =
          (String id, Map<String, Object?> knobs) async {
            if (id == 'a') throw const ReactUnavailable();
            return _item(id, knobs: <Knob>[_knob('speed', knobs['speed'])]);
          };

      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      );
      await controller.load();
      controller
        ..stageKnob('a', 'speed', 99)
        ..stageKnob('b', 'speed', 98);
      final SaveResult result = await controller.saveEdits();

      expect((result.saved, result.failed), (1, 1));
      expect(result.error, isA<ReactUnavailable>());
      expect(controller.items.first.knobs.single.value, 99);
      expect(controller.editOf('a', 'speed')!.error, isA<ReactUnavailable>());
      expect(controller.editCount, 1);
      controller.stageKnob('a', 'speed', 97);
      expect(controller.editOf('a', 'speed')!.error, isNull);
    });

    test('typing the server value back is no edit', () async {
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[
        _item('a', knobs: <Knob>[_knob('speed', 10)]),
      ];
      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      );
      await controller.load();
      controller.stageKnob('a', 'speed', 99);
      expect(controller.editCount, 1);
      controller.stageKnob('a', 'speed', 10);
      expect(controller.editCount, 0);
    });

    test('edits that were taken out can be put back', () async {
      final _FakeControlClient client = _FakeControlClient();
      client.featuresResult = <ControlItem>[
        _item('a', knobs: <Knob>[_knob('speed', 10)]),
      ];
      final ControlListController controller = ControlListController(
        client,
        isTweaks: false,
      );
      await controller.load();
      controller.stageKnob('a', 'speed', 99);
      final StagedEdits taken = controller.takeEdits();
      expect(controller.items.single.knobs.single.value, 10);
      controller.putEdits(taken);
      expect(controller.items.single.knobs.single.value, 99);
    });
  });
}
