import 'package:react_web/model/knob.dart';

class ConfigSection {
  final String name;
  final List<Knob> nodes;

  const ConfigSection({required this.name, required this.nodes});

  factory ConfigSection.fromJson(Map<String, Object?> j) {
    return ConfigSection(
      name: j['name'] as String,
      nodes:
          (j['nodes'] as List<Object?>?)
              ?.map((Object? e) => Knob.fromJson(e as Map<String, Object?>))
              .toList() ??
          const <Knob>[],
    );
  }

  Map<String, Object?> toJson() => <String, Object?>{
    'name': name,
    'nodes': nodes.map((Knob k) => k.toJson()).toList(),
  };
}

class ConfigTree {
  final List<ConfigSection> sections;

  const ConfigTree({this.sections = const <ConfigSection>[]});

  factory ConfigTree.fromJson(Map<String, Object?> j) {
    return ConfigTree(
      sections:
          (j['sections'] as List<Object?>?)
              ?.map(
                (Object? e) =>
                    ConfigSection.fromJson(e as Map<String, Object?>),
              )
              .toList() ??
          const <ConfigSection>[],
    );
  }

  Knob? node(String key) {
    for (final ConfigSection section in sections) {
      for (final Knob k in section.nodes) {
        if (k.key == key) {
          return k;
        }
      }
    }
    return null;
  }

  Map<String, Object?> toJson() => <String, Object?>{
    'sections': sections.map((ConfigSection s) => s.toJson()).toList(),
  };
}
