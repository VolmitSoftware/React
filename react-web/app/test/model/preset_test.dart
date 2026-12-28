library;

import 'dart:io';

import 'package:react_web/model/control_item.dart';
import 'package:react_web/model/knob.dart';
import 'package:react_web/model/preset.dart';
import 'package:test/test.dart';

const String _menu =
    'core/src/main/java/art/arcane/react/core/gui/ReactSettingsMenu.java';

const List<ControlItem> _features = <ControlItem>[
  ControlItem(
    id: 'dynamic-view-distance',
    name: 'Dynamic View Distance',
    category: 'Players',
    enabled: true,
    description: 'Shrinks view distance under load.',
  ),
  ControlItem(
    id: 'mob-stacking',
    name: 'Mob Stacking',
    category: 'Entities',
    enabled: false,
    description: 'Stacks nearby mobs.',
    knobs: <Knob>[
      Knob(key: 'radius', label: 'Radius', type: KnobType.intType, value: 4),
    ],
  ),
  ControlItem(
    id: 'redstone-limiter',
    name: 'Redstone Limiter',
    category: 'World',
    enabled: false,
    description: '',
  ),
];

/// The plugin's source next to this folder, or null outside its repository.
File? _pluginMenu() {
  Directory folder = Directory.current;
  while (folder.path != folder.parent.path) {
    final File file = File('${folder.path}/React/$_menu');
    if (file.existsSync()) return file;
    folder = folder.parent;
  }
  return null;
}

void main() {
  final File? menu = _pluginMenu();

  test('a preset manages the features that the plugin manages', () {
    final String source = menu!.readAsStringSync();
    final int start = source.indexOf('PRESET_MANAGED_IDS');
    final String list = source.substring(start, source.indexOf(';', start));
    expect(<String>[
      for (final RegExpMatch id in RegExp('"([^"]+)"').allMatches(list))
        id.group(1)!,
    ], kPresetFeatureIds);
  }, skip: menu == null ? 'the plugin source is not here' : null);

  test('names no feature twice', () {
    expect(kPresetFeatureIds.toSet(), hasLength(kPresetFeatureIds.length));
  });

  group('filterControlItems', () {
    test('matches name, id and description, ignoring case', () {
      expect(
        filterControlItems(
          _features,
          query: 'STACK',
        ).map((ControlItem i) => i.id),
        <String>['mob-stacking'],
      );
      expect(
        filterControlItems(_features, query: 'view distance').single.id,
        'dynamic-view-distance',
      );
      expect(
        filterControlItems(_features, query: 'redstone-lim').single.id,
        'redstone-limiter',
      );
    });

    test('the Governors filter picks the governor features', () {
      expect(
        filterControlItems(
          _features,
          category: governorsFilter,
        ).map((ControlItem i) => i.id),
        <String>['dynamic-view-distance'],
      );
      expect(kGovernorFeatureIds, hasLength(14));
    });

    test('a category filter keeps that category only', () {
      expect(
        filterControlItems(_features, category: 'World').single.id,
        'redstone-limiter',
      );
      expect(filterControlItems(_features), hasLength(3));
    });
  });
}
