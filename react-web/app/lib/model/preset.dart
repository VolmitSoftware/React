/// Feature ids that this page treats as a group.
library;

import 'control_item.dart';

/// The features that govern load adaptively.
const Set<String> kGovernorFeatureIds = <String>{
  'dynamic-view-distance',
  'dynamic-activation-range',
  'activation-range-governor',
  'tracker-range-governor',
  'random-tick-governor',
  'pathfinder-budget',
  'per-world-tick-budget',
  'afk-view-shedding',
  'adaptive-entity-sleep',
  'incident-mode',
  'feature-trinity-incident-mode',
  'circuit-manager',
  'feature-adapt-runtime-surge-guard',
  'feature-iris-terrain-surge-guard',
};

/// The category filter value that picks the governors.
const String governorsFilter = '#governors';

/// [items] that contain [query] (name, id or description, any case) and
/// sit in [category] (null for all, [governorsFilter] for the governors).
List<ControlItem> filterControlItems(
  List<ControlItem> items, {
  String query = '',
  String? category,
}) {
  final String needle = query.trim().toLowerCase();
  return <ControlItem>[
    for (final ControlItem item in items)
      if ((category == null ||
              (category == governorsFilter
                  ? kGovernorFeatureIds.contains(item.id)
                  : item.category == category)) &&
          (needle.isEmpty ||
              item.name.toLowerCase().contains(needle) ||
              item.id.toLowerCase().contains(needle) ||
              item.description.toLowerCase().contains(needle)))
        item,
  ];
}

/// The features a preset turns on or off, in the plugin's order
/// (`ReactSettingsMenu.PRESET_MANAGED_IDS`).
const List<String> kPresetFeatureIds = <String>[
  'dynamic-view-distance',
  'afk-view-shedding',
  'per-world-tick-budget',
  'random-tick-governor',
  'tracker-range-governor',
  'activation-range-governor',
  'dynamic-activation-range',
  'adaptive-entity-sleep',
  'pathfinder-budget',
  'mob-stacking',
  'item-super-stacker',
  'entity-trimmer',
];
