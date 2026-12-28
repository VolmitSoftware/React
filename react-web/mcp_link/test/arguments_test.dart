import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

void main() {
  const ObjectArg change = ObjectArg(<String, Arg>{
    'op': TextArg(needed: true, choices: <String>['add', 'remove']),
    'path': TextArg(needed: true, longest: 5),
    'value': AnyArg(),
  });
  const Map<String, Arg> fields = <String, Arg>{
    'revision': TextArg(about: 'From the project.', needed: true),
    'changes': ListArg(change, least: 1, most: 2),
    'count': WholeArg(least: 0, most: 500),
    'scale': NumberArg(least: 0.5, most: 2),
    'dryRun': FlagArg(),
  };

  String? fault(Json given) => faultOf(fields, given);

  test('arguments become a JSON schema', () {
    expect(schemaOf(fields), <String, Object?>{
      'type': 'object',
      'properties': <String, Object?>{
        'revision': <String, Object?>{
          'type': 'string',
          'description': 'From the project.',
        },
        'changes': <String, Object?>{
          'type': 'array',
          'items': <String, Object?>{
            'type': 'object',
            'properties': <String, Object?>{
              'op': <String, Object?>{
                'type': 'string',
                'enum': <String>['add', 'remove'],
              },
              'path': <String, Object?>{'type': 'string', 'maxLength': 5},
              'value': <String, Object?>{},
            },
            'required': <String>['op', 'path'],
            'additionalProperties': false,
          },
          'minItems': 1,
          'maxItems': 2,
        },
        'count': <String, Object?>{
          'type': 'integer',
          'minimum': 0,
          'maximum': 500,
        },
        'scale': <String, Object?>{
          'type': 'number',
          'minimum': 0.5,
          'maximum': 2,
        },
        'dryRun': <String, Object?>{'type': 'boolean'},
      },
      'required': <String>['revision'],
      'additionalProperties': false,
    });
    expect(schemaOf(const <String, Arg>{}), <String, Object?>{
      'type': 'object',
      'properties': <String, Object?>{},
      'additionalProperties': false,
    });
  });

  test('what fits has no fault', () {
    expect(fault(<String, Object?>{'revision': 'a'}), isNull);
    expect(
      fault(<String, Object?>{
        'revision': 'a',
        'changes': <Object?>[
          <String, Object?>{'op': 'add', 'path': '/a', 'value': null},
        ],
        'count': 500,
        'scale': 1,
        'dryRun': true,
      }),
      isNull,
    );
  });

  test('a fault names the argument and what it needs', () {
    expect(fault(<String, Object?>{}), 'Give revision.');
    expect(fault(<String, Object?>{'revision': null}), 'Give revision.');
    expect(fault(<String, Object?>{'revision': 1}), 'revision is a text.');
    expect(
      fault(<String, Object?>{'revision': 'a', 'other': 1}),
      'There is no argument other.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'count': 1.5}),
      'count is a whole number.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'count': 501}),
      'count is at most 500.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'count': -1}),
      'count is at least 0.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'scale': 'x'}),
      'scale is a number.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'scale': 3}),
      'scale is at most 2.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'dryRun': 'yes'}),
      'dryRun is true or false.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'changes': 1}),
      'changes is a list.',
    );
    expect(
      fault(<String, Object?>{'revision': 'a', 'changes': <Object?>[]}),
      'changes has 1 to 2 entries.',
    );
    expect(
      fault(<String, Object?>{
        'revision': 'a',
        'changes': <Object?>[1],
      }),
      'changes/0 is an object.',
    );
    expect(
      fault(<String, Object?>{
        'revision': 'a',
        'changes': <Object?>[
          <String, Object?>{'op': 'move', 'path': '/a'},
        ],
      }),
      'changes/0/op is one of add, remove.',
    );
    expect(
      fault(<String, Object?>{
        'revision': 'a',
        'changes': <Object?>[
          <String, Object?>{'op': 'add', 'path': '/abcde'},
        ],
      }),
      'changes/0/path has at most 5 characters.',
    );
  });

  test('an optional argument may be null, a needed value of any kind may not be missing', () {
    expect(fault(<String, Object?>{'revision': 'a', 'count': null}), isNull);
    expect(
      faultOf(
        const <String, Arg>{'value': AnyArg(needed: true)},
        const <String, Object?>{'value': null},
      ),
      isNull,
    );
    expect(
      faultOf(const <String, Arg>{
        'value': AnyArg(needed: true),
      }, const <String, Object?>{}),
      'Give value.',
    );
  });

  test('a whole number may be written with a point', () {
    expect(fault(<String, Object?>{'revision': 'a', 'count': 2.0}), isNull);
    expect(
      fault(<String, Object?>{'revision': 'a', 'count': double.nan}),
      'count is a whole number.',
    );
  });
}
