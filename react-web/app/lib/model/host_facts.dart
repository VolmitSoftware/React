/// The machine and JVM of a server as rows of names and values.
library;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'environment_info.dart';
import 'units.dart';

/// A raw section of `/environment`.
final class HostSection {
  const HostSection(this.title, this.facts);

  final String title;
  final List<(String, String)> facts;
}

const List<String> _first = <String>['cpu', 'memory', 'jvm', 'server'];

/// The raw sections of [info], the known ones first, without React's own
/// entries and without sections that hold nothing else.
List<HostSection> hostSections(EnvironmentInfo info) => <HostSection>[
  for (final String section in <String>[
    ..._first.where(info.sections.containsKey),
    ...info.sectionNames.where(
      (String name) => !_first.contains(name) && !isReactFact(name),
    ),
  ])
    if (_facts(info, section) case final List<(String, String)> facts
        when facts.isNotEmpty)
      HostSection(_sectionTitle(section), facts),
];

List<(String, String)> _facts(EnvironmentInfo info, String section) =>
    <(String, String)>[
      for (final MapEntry<String, Object?> entry in info.entriesOf(section))
        if (!isReactFact(entry.key))
          (entry.key, factText(section, entry.key, entry.value)),
    ];

/// Whether a raw entry is about React itself rather than the server or JVM.
bool isReactFact(String key) => key.toLowerCase().contains('react');

String _sectionTitle(String key) {
  if (key == 'cpu' || key == 'jvm') return key.toUpperCase();
  if (key == 'memory') return reactorText(SharedText.memoryTitle);
  if (key == 'server') return reactorText(SharedText.commonServer);
  if (key.isEmpty) return key;
  return key[0].toUpperCase() + key.substring(1);
}

final RegExp _colorCode = RegExp('§.');

/// [value] as text: a number that looks like bytes as a size, without the
/// colour codes a server name may carry.
String factText(String section, String key, Object? value) {
  if (value == null) return '';
  if (value is num && looksLikeBytes(section, key)) {
    return humanBytes(value.toDouble());
  }
  if (value is List<Object?>) return value.join(', ');
  return value.toString().replaceAll(_colorCode, '');
}

/// The server sends raw numbers without a unit, so the name has to say
/// whether [key] of [section] is a count of bytes.
bool looksLikeBytes(String section, String key) {
  final String k = key.toLowerCase().replaceAll(' ', '');
  if (k.endsWith('mb') ||
      k.endsWith('kb') ||
      k.endsWith('gb') ||
      k.endsWith('tb') ||
      k.contains('percent') ||
      k.contains('pct')) {
    return false;
  }
  if (k.contains('byte')) return true;
  final String s = section.toLowerCase();
  final bool byteSection =
      s.contains('mem') ||
      s.contains('disk') ||
      s.contains('storage') ||
      s.contains('gpu');
  if (!byteSection) return false;
  if (k.startsWith('physical') ||
      k.startsWith('virtual') ||
      k.startsWith('swap') ||
      k.startsWith('heap') ||
      k.contains('vram')) {
    return true;
  }
  return k.endsWith('total') ||
      k.endsWith('free') ||
      k.endsWith('used') ||
      k.endsWith('max') ||
      k.endsWith('size') ||
      k.endsWith('capacity');
}
