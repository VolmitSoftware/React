/// What a server says about its machine, as names and values. Free of
/// widgets.
library;

import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/environment_info.dart';
import '../../model/host_facts.dart';
import '../../model/units.dart';

/// The facts that a server may measure as well, by their sampler.
const Map<String, String> _measured = <String, String>{
  'physicalUsed': 'physical-memory-used',
  'physicalFree': 'physical-memory-free',
};

/// The sections of [info], then its disks and network adapters. What has a row
/// in the table is left out: the mounts, and what the server [measures].
List<HostSection> factList(
  EnvironmentInfo info, {
  required bool Function(String samplerId) measures,
}) => <HostSection>[
  for (final HostSection section in hostSections(info))
    HostSection(section.title, <(String, String)>[
      for (final (String, String) fact in section.facts)
        if (!_measured.containsKey(fact.$1) || !measures(_measured[fact.$1]!))
          fact,
    ]),
  HostSection(reactorText(WatchText.environmentDisk), <(String, String)>[
    for (final EnvironmentDisk disk in info.disks)
      (
        disk.model.isEmpty ? disk.name : '${disk.name} (${disk.model})',
        inOneLine(<String>[
          if (disk.sizeBytes > 0) humanBytes(disk.sizeBytes.toDouble()),
          _counted(SharedText.environmentRead, disk.readBytes),
          _counted(SharedText.environmentWrite, disk.writeBytes),
        ]),
      ),
  ]),
  HostSection(reactorText(WatchText.environmentNetwork), <(String, String)>[
    for (final EnvironmentNetworkInterface each in info.network)
      (
        each.displayName.isEmpty || each.displayName == each.name
            ? each.name
            : '${each.displayName} (${each.name})',
        inOneLine(<String>[
          _counted(SharedText.environmentReceived, each.receivedBytes),
          _counted(SharedText.environmentSent, each.sentBytes),
        ]),
      ),
  ]),
].where((HostSection section) => section.facts.isNotEmpty).toList();

String _counted(SharedText what, int bytes) =>
    '${reactorText(what)} ${humanBytes(bytes.toDouble())}';

/// For the clipboard.
String factLines(List<HostSection> sections) => <String>[
  for (final HostSection section in sections)
    <String>[
      section.title,
      for (final (String name, String value) in section.facts) '$name: $value',
    ].join('\n'),
].join('\n\n');
