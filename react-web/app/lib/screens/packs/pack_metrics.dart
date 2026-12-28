import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../model/plugin_api_pack.dart';
import '../../ui/ui.dart';
import 'pack_words.dart';

/// The metrics of one pack under its row, and why one has no values.
class PackMetrics extends StatelessWidget {
  const PackMetrics(this.pack, {super.key});

  final PluginApiPack pack;

  static const BoxStyle _inset = BoxStyle(
    padding: Insets.only(
      left: Length.px(24),
      right: Length.px(24),
      bottom: Length.px(6),
    ),
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_inset],
    children: <Widget>[
      WorkTable<PluginApiMetric>(
        id: 'pack-metrics-${pack.id}',
        label: reactorText(OperateText.packMetricsOf, <String, Object?>{
          'pack': pack.name.isEmpty ? pack.id : pack.name,
        }),
        rows: pack.metrics,
        keyOf: (PluginApiMetric metric) => metric.id,
        columns: <TableColumn<PluginApiMetric>>[
          TableColumn<PluginApiMetric>(
            'name',
            reactorText(OperateText.pluginApiColumnMetric),
            text: (PluginApiMetric metric) =>
                metric.displayName.isEmpty ? metric.id : metric.displayName,
            width: 160,
            share: 2,
          ),
          TableColumn<PluginApiMetric>(
            'id',
            reactorText(OperateText.pluginId),
            text: (PluginApiMetric metric) => metric.samplerId,
            priority: 3,
            width: 150,
            share: 2,
          ),
          TableColumn<PluginApiMetric>(
            'state',
            reactorText(OperateText.pluginApiAvailable),
            text: _stateOf,
            cell: _State.new,
            priority: 1,
            width: 150,
            share: 1,
          ),
          TableColumn<PluginApiMetric>(
            'source',
            reactorText(OperateText.pluginApiColumnSource),
            text: (PluginApiMetric metric) => serverReason(
              metric.sourceType.replaceAll('_', '-').toLowerCase(),
            ),
            priority: 4,
            width: 100,
          ),
          TableColumn<PluginApiMetric>(
            'samples',
            reactorText(OperateText.packSamples),
            text: _samplesOf,
            priority: 2,
            width: 150,
            end: true,
          ),
        ],
      ),
    ],
  );

  static String _stateOf(PluginApiMetric metric) => metric.available
      ? reactorText(OperateText.pluginApiAvailable)
      : metric.quarantined
      ? reactorText(OperateText.packStopped)
      : metric.availabilityReason.trim().isEmpty
      ? reactorText(OperateText.pluginApiUnavailable)
      : serverReason(metric.availabilityReason);

  static String _samplesOf(PluginApiMetric metric) => metric.failedSamples == 0
      ? '${metric.acceptedSamples}'
      : reactorText(OperateText.packSamplesFailed, <String, Object?>{
          'count': metric.acceptedSamples,
          'failed': metric.failedSamples,
        });
}

class _State extends StatelessWidget {
  const _State(this.metric);

  final PluginApiMetric metric;

  @override
  Widget build(BuildContext context) => StyledBox.text(
    PackMetrics._stateOf(metric),
    styles: <BoxStyle>[
      oneLine,
      if (!metric.available)
        BoxStyle(color: WorkColors.of(context).inkOf(WorkTone.warning)),
    ],
  );
}
