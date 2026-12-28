import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../model/alert_thresholds.dart';
import '../../model/health.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'settings_model.dart';

/// When this browser warns, for all servers alike.
class LimitSettings extends StatefulWidget {
  const LimitSettings(this.model, {super.key});

  final SettingsModel model;

  @override
  State<LimitSettings> createState() => _LimitSettingsState();
}

class _LimitSettingsState extends State<LimitSettings> {
  static const String _id = 'settings-limits';

  int _shown = 0;

  void _showOnce(BuildContext context) {
    final int asked = widget.model.limitsAsked;
    if (asked == _shown) return;
    _shown = asked;
    final PageWindow window = PageWindow.of(context);
    window.afterBuild(() => window.reveal(_id));
  }

  @override
  Widget build(BuildContext context) {
    final SettingsModel model = widget.model;
    return Follow<Object>(
      of: <Watchable>[model, model.console.alerts],
      pick: () => (model.limitsOpen, model.limitsAsked, model.limits),
      builder: (BuildContext context, Object _) {
        _showOnce(context);
        return WorkGroup(
          id: _id,
          label: reactorText(ServersText.settingsLimits),
          open: model.limitsOpen,
          onToggle: (bool open) => model.limitsOpen = open,
          builder: () => WorkProperties(
            children: <Widget>[
              for (final Threshold limit in Threshold.values)
                _LimitField(model, limit, key: ValueKey<Threshold>(limit)),
            ],
          ),
        );
      },
    );
  }
}

/// One limit. It saves on Enter and when the person leaves it. Nothing says
/// so but the field itself, which has the way back to the default beside it.
class _LimitField extends StatefulWidget {
  const _LimitField(this.model, this.limit, {super.key});

  final SettingsModel model;
  final Threshold limit;

  @override
  State<_LimitField> createState() => _LimitFieldState();
}

class _LimitFieldState extends State<_LimitField> {
  String? _problem;

  /// What the field shows while it has the focus. A limit from another tab
  /// would end the typing, so it waits until the person leaves.
  double? _held;

  Threshold get _limit => widget.limit;
  AlertThresholds get _limits => widget.model.limits;

  double get _least => _limit == Threshold.tpsWarn ? _limits.tpsCrit : 0;

  double? get _most => _limit == Threshold.tpsCrit
      ? _limits.tpsWarn
      : _limit.unit == '%'
      ? 100
      : null;

  String _words(WorkNumberFault fault, String? least, String? most) =>
      switch (fault) {
        WorkNumberFault.range when most != null => reactorText(
          ServersText.settingsUpTo,
          <String, Object?>{'value': most},
        ),
        WorkNumberFault.range when _least > 0 => reactorText(
          ServersText.settingsAboveCritical,
          <String, Object?>{'value': least},
        ),
        _ => reactorText(ServersText.settingsNotANumber),
      };

  /// A stored value can be past its end, because the ends came later.
  String? get _stored {
    final double value = _limit.of(_limits);
    final double? most = _most;
    return most != null && value > most
        ? _words(WorkNumberFault.range, null, formatThreshold(most))
        : null;
  }

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = widget.model.console;
    final String id = 'limit-${_limit.name}';
    return WorkProperty(
      label: _limit.label,
      controlId: id,
      problem: _problem ?? _stored,
      note: _limit == Threshold.incidentScoreWarn
          ? reactorText(ServersText.settingsCriticalFrom, <String, Object?>{
              'value': formatThreshold(kIncidentScoreCritical),
            })
          : null,
      control: FieldLine(
        undo: '${reactorText(ServersText.settingsReset)} ${_limit.label}',
        onUndo: widget.model.isDefault(_limit)
            ? null
            : () => _resetLimit(console, _limit),
        width: 150,
        child: StyledBox(
          onFocus: (bool focused) =>
              setState(() => _held = focused ? _limit.of(_limits) : null),
          children: <Widget>[
            WorkNumber(
              id: id,
              value: _held ?? _limit.of(_limits),
              min: _least,
              max: _most,
              required: true,
              live: false,
              unit: _limit.unit.isEmpty ? null : _limit.unit,
              words: _words,
              onProblem: (String? problem) =>
                  setState(() => _problem = problem),
              onChanged: (double? value) {
                if (value == null) return;
                if (_held != null) _held = value;
                console.alerts.setLimits(_limit.set(_limits, value));
              },
            ),
          ],
        ),
      ),
    );
  }
}

void _resetLimit(ReactConsole console, Threshold limit) {
  const AlertThresholds defaults = AlertThresholds.defaults;
  final AlertThresholds next = limit.set(
    console.alerts.limits,
    limit.of(defaults),
  );
  // The other limit of TPS has to go along when the default is past it.
  console.alerts.setLimits(
    next.tpsCrit > next.tpsWarn
        ? next.copyWith(tpsWarn: defaults.tpsWarn, tpsCrit: defaults.tpsCrit)
        : next,
  );
}

void resetLimits(ReactConsole console) => console.messages.done(
  'limits',
  reactorText(ServersText.settingsLimitsReset),
  undo: console.alerts.setLimits(AlertThresholds.defaults),
);
