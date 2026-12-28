library;

import 'package:test/test.dart';
import 'package:react_web/model/knob.dart';
import 'package:react_web/model/config_tree.dart';

void main() {
  final Map<String, Object?> sampleJson = <String, Object?>{
    'sections': <Object?>[
      <String, Object?>{
        'name': 'Load Governors',
        'nodes': <Object?>[
          <String, Object?>{
            'key': 'view.min',
            'label': 'Min View',
            'type': 'int',
            'value': 4,
            'options': <Object?>[],
            'doc': 'min chunks',
          },
          <String, Object?>{
            'key': 'view.adaptive',
            'label': 'Adaptive',
            'type': 'bool',
            'value': true,
          },
        ],
      },
      <String, Object?>{
        'name': 'Memory',
        'nodes': <Object?>[
          <String, Object?>{
            'key': 'gc.threshold',
            'label': 'GC %',
            'type': 'double',
            'value': 80.0,
          },
        ],
      },
    ],
  };

  group('ConfigTree.fromJson', () {
    test('sections.length is 2', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      expect(tree.sections.length, equals(2));
    });

    test('sections[0].name is Load Governors', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      expect(tree.sections[0].name, equals('Load Governors'));
    });

    test('sections[0].nodes.length is 2', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      expect(tree.sections[0].nodes.length, equals(2));
    });

    test('sections[0].nodes[0].type is intType', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      expect(tree.sections[0].nodes[0].type, equals(KnobType.intType));
    });

    test('sections[0].nodes[0].value is 4', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      expect(tree.sections[0].nodes[0].value, equals(4));
    });

    test('sections[1].nodes[0].value is 80', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      expect(tree.sections[1].nodes[0].value, equals(80.0));
    });

    test('empty tree when sections absent', () {
      final ConfigTree tree = ConfigTree.fromJson(<String, Object?>{});
      expect(tree.sections, isEmpty);
    });
  });

  group('ConfigTree.node', () {
    test('node returns knob for gc.threshold', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      final Knob? knob = tree.node('gc.threshold');
      expect(knob, isNotNull);
      expect(knob!.key, equals('gc.threshold'));
      expect(knob.value, equals(80.0));
    });

    test('node returns null for unknown key', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      expect(tree.node('nope'), isNull);
    });
  });

  group('ConfigSection.fromJson', () {
    test('round-trip toJson preserves name', () {
      final ConfigSection section = ConfigSection.fromJson(<String, Object?>{
        'name': 'Test',
        'nodes': <Object?>[],
      });
      expect(section.toJson()['name'], equals('Test'));
    });

    test('missing nodes defaults to empty list', () {
      final ConfigSection section = ConfigSection.fromJson(<String, Object?>{
        'name': 'Empty',
      });
      expect(section.nodes, isEmpty);
    });
  });

  group('ConfigTree.toJson', () {
    test('toJson sections length matches', () {
      final ConfigTree tree = ConfigTree.fromJson(sampleJson);
      final Map<String, Object?> j = tree.toJson();
      expect((j['sections'] as List<Object?>).length, equals(2));
    });
  });
}
