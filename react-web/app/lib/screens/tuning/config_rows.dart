/// Which parts of the configuration file show, and what they are called.
library;

import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../model/config_tree.dart';
import '../../model/knob.dart';

/// "Main" for the section `main`.
String sectionWords(String name) =>
    name.isEmpty ? name : name[0].toUpperCase() + name.substring(1);

/// The name of a setting. The language of the plugin says so, or it would be
/// taken for the one of this page.
String settingWords(Knob node) => node.key == 'main.language'
    ? reactorText(OperateText.configPluginLanguage)
    : node.label;

/// The sections with the settings whose name, key or section contains
/// [query].
List<ConfigSection> configShown(ConfigTree tree, String query) {
  final String needle = query.trim().toLowerCase();
  if (needle.isEmpty) return tree.sections;
  bool has(String text) => text.toLowerCase().contains(needle);
  return <ConfigSection>[
    for (final ConfigSection section in tree.sections)
      if (has(section.name))
        section
      else if (<Knob>[
            for (final Knob node in section.nodes)
              if (has(settingWords(node)) || has(node.key)) node,
          ]
          case final List<Knob> found when found.isNotEmpty)
        ConfigSection(name: section.name, nodes: found),
  ];
}
