/// How an API pack does, in words of the page.
library;

import 'package:arcane_ui/workbench.dart' show WorkTone;

import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/plugin_api_pack.dart';
import '../../service/client_interfaces.dart';
import '../../state/grants.dart';
import '../../state/server_session.dart';

/// Whether the server gives its packs to this browser. It keeps them from
/// everybody but an admin.
bool mayReadPacks(ServerSession server) =>
    server.supports<IPluginApiPackClient>() &&
    roleOf(server) != null &&
    roleAllows(roleOf(server), Need.administer);

/// How many packs do not work as they should, and how bad the worst is.
(int, WorkTone) packTrouble(ServerSession server) {
  if (!mayReadPacks(server)) return (0, WorkTone.neutral);
  final PluginApiCatalog? catalog = server.packs.catalog;
  if (catalog == null) return (0, WorkTone.neutral);
  final List<WorkTone> bad = <WorkTone>[
    for (final PluginApiPack pack in catalog.packs)
      if (isTrouble(packTone(pack.state))) packTone(pack.state),
    for (final PluginApiValidationError _ in catalog.errors) WorkTone.problem,
  ];
  return (
    bad.length,
    bad.contains(WorkTone.problem)
        ? WorkTone.problem
        : bad.isEmpty
        ? WorkTone.neutral
        : WorkTone.warning,
  );
}

bool isTrouble(WorkTone tone) =>
    tone == WorkTone.problem || tone == WorkTone.warning;

/// The state that the plugin gives a pack. One that this page does not know
/// shows as the server writes it.
String packStateText(String state) => switch (state) {
  'HEALTHY' => reactorText(OperateText.packWorking),
  'DEGRADED' => reactorText(OperateText.packPartly),
  'LOADING' => reactorText(SharedText.commonLoading),
  'TARGET_MISSING' => reactorText(OperateText.packNoPlugin),
  'QUARANTINED' => reactorText(OperateText.packStopped),
  'INVALID' => reactorText(OperateText.packInvalid),
  'INCOMPATIBLE' => reactorText(OperateText.packWrongVersion),
  'DISABLED' => reactorText(SharedText.commonDisabled),
  _ => serverReason(state.replaceAll('_', '-').toLowerCase()),
};

final RegExp _code = RegExp(r'^[a-z][a-z0-9-]*(:|$)');

/// A reason of the plugin, which it writes as a sentence or as a code such as
/// "sampler-id-conflict:towny".
String serverReason(String reason) {
  final String text = reason.trim();
  final RegExpMatch? code = _code.firstMatch(text);
  if (code == null) return text;
  final String words = code[0]!.replaceAll('-', ' ').replaceAll(':', ': ');
  return '${words[0].toUpperCase()}${words.substring(1)}'
      '${text.substring(code.end)}';
}

/// What the state alone does not say.
String? packNote(PluginApiPack pack) => switch (pack.detail.trim()) {
  '' ||
  'loading' ||
  'disabled-by-pack' ||
  'all-metrics-available' ||
  'all-metrics-quarantined' => null,
  // The column with the metrics says the same.
  final String detail when detail.endsWith(' metrics available') => null,
  final String detail => serverReason(detail),
};

int availableOf(PluginApiPack pack) =>
    pack.metrics.where((PluginApiMetric metric) => metric.available).length;

/// "3 of 4".
String packMetricsText(PluginApiPack pack) => pack.metrics.isEmpty
    ? ''
    : reactorText(OperateText.featuresOnOf, <String, Object?>{
        'on': availableOf(pack),
        'count': pack.metrics.length,
      });
