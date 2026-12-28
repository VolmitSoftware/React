library;

import 'package:test/test.dart';
import 'package:react_web/model/action_descriptor.dart';
import 'package:react_web/model/knob.dart';

void main() {
  final Map<String, Object?> fullJson = <String, Object?>{
    'id': 'fill',
    'name': 'Fill',
    'description': 'Fills an area',
    'destructive': true,
    'params': <Object?>[
      <String, Object?>{
        'key': 'count',
        'label': 'Count',
        'type': 'int',
        'required': true,
        'default': 64,
        'options': <Object?>[],
      },
      <String, Object?>{
        'key': 'mode',
        'label': 'Mode',
        'type': 'enum',
        'required': false,
        'default': 'fast',
        'options': <Object?>['fast', 'safe'],
      },
    ],
  };

  group('ActionDescriptor.fromJson', () {
    test('parses id, name, description, destructive', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      expect(d.id, equals('fill'));
      expect(d.name, equals('Fill'));
      expect(d.description, equals('Fills an area'));
      expect(d.destructive, isTrue);
    });

    test('parses params length', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      expect(d.params.length, equals(2));
    });

    test('first param type is intType', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      expect(d.params[0].type, equals(KnobType.intType));
    });

    test('first param required is true', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      expect(d.params[0].required, isTrue);
    });

    test('first param defaultValue is 64', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      expect(d.params[0].defaultValue, equals(64));
    });

    test('second param type is enumType', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      expect(d.params[1].type, equals(KnobType.enumType));
    });

    test('second param options equals fast and safe', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      expect(d.params[1].options, equals(<String>['fast', 'safe']));
    });

    test('missing destructive defaults to false', () {
      final Map<String, Object?> j = <String, Object?>{'id': 'x', 'name': 'X'};
      final ActionDescriptor d = ActionDescriptor.fromJson(j);
      expect(d.destructive, isFalse);
    });

    test('missing description defaults to empty string', () {
      final Map<String, Object?> j = <String, Object?>{'id': 'x', 'name': 'X'};
      final ActionDescriptor d = ActionDescriptor.fromJson(j);
      expect(d.description, equals(''));
    });

    test('missing params defaults to empty list', () {
      final Map<String, Object?> j = <String, Object?>{'id': 'x', 'name': 'X'};
      final ActionDescriptor d = ActionDescriptor.fromJson(j);
      expect(d.params, isEmpty);
    });
  });

  group('ActionParam.fromJson', () {
    test('missing required defaults to false', () {
      final Map<String, Object?> j = <String, Object?>{
        'key': 'k',
        'label': 'K',
        'type': 'string',
      };
      final ActionParam p = ActionParam.fromJson(j);
      expect(p.required, isFalse);
    });

    test('missing default yields null defaultValue', () {
      final Map<String, Object?> j = <String, Object?>{
        'key': 'k',
        'label': 'K',
        'type': 'string',
      };
      final ActionParam p = ActionParam.fromJson(j);
      expect(p.defaultValue, isNull);
    });

    test('missing options defaults to empty list', () {
      final Map<String, Object?> j = <String, Object?>{
        'key': 'k',
        'label': 'K',
        'type': 'string',
      };
      final ActionParam p = ActionParam.fromJson(j);
      expect(p.options, isEmpty);
    });
  });

  group('ActionDescriptor.toJson round-trip', () {
    test('toJson round-trips all fields', () {
      final ActionDescriptor d = ActionDescriptor.fromJson(fullJson);
      final Map<String, Object?> json = d.toJson();
      expect(json['id'], equals('fill'));
      expect(json['destructive'], isTrue);
      final List<Object?> params = json['params'] as List<Object?>;
      expect(params.length, equals(2));
      final Map<String, Object?> p0 = params[0] as Map<String, Object?>;
      expect(p0['key'], equals('count'));
      expect(p0['default'], equals(64));
      final Map<String, Object?> p1 = params[1] as Map<String, Object?>;
      expect(p1['options'], equals(<String>['fast', 'safe']));
    });
  });

  group('ActionTicket.fromJson', () {
    test('parses ticketId and status', () {
      final ActionTicket t = ActionTicket.fromJson(<String, Object?>{
        'ticketId': 't-1',
        'status': 'queued',
      });
      expect(t.ticketId, equals('t-1'));
      expect(t.status, equals('queued'));
    });

    test('toJson emits ticketId and status', () {
      final ActionTicket t = ActionTicket.fromJson(<String, Object?>{
        'ticketId': 't-1',
        'status': 'queued',
      });
      final Map<String, Object?> json = t.toJson();
      expect(json['ticketId'], equals('t-1'));
      expect(json['status'], equals('queued'));
    });
  });

  group('the words of an action', () {
    const String plain = 'Requests JVM garbage collection.';

    test('firstSentence keeps the first sentence only', () {
      expect(
        firstSentence('Removes eligible entities. Players are never touched.'),
        'Removes eligible entities.',
      );
      expect(firstSentence(plain), plain);
      expect(firstSentence(''), '');
    });

    test('whatItDoes drops the plugin config preamble', () {
      expect(
        whatItDoes(
          'Configuration for Collect Garbage action. Requests JVM garbage '
          'collection and reports immediate heap reclaimed.',
        ),
        'Requests JVM garbage collection and reports immediate heap '
        'reclaimed.',
      );
      expect(
        whatItDoes('Configuration for Unknown action.'),
        'Configuration for Unknown action.',
        reason: 'nothing else to say',
      );
      expect(
        whatItDoes('Removes eligible entities.'),
        'Removes eligible entities.',
      );
      expect(whatItDoes(''), '');
    });
  });
}
