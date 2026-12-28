import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/health.dart';
import '../../model/incident_status.dart';
import '../../model/limits.dart';
import '../../model/reading.dart';
import '../../model/sampler_sample.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'now_model.dart';
import 'problem_details.dart';

/// How near the server is to trouble, and what that is made of.
class ScoreDetails extends StatelessWidget {
  const ScoreDetails(this.model, {super.key});

  final NowModel model;

  static const String _scoreId = 'incident-score';
  static const List<(String, WatchText)> _backlog = <(String, WatchText)>[
    ('scheduler-backlog', WatchText.incidentsBacklog),
    ('backlog-growth-rate', WatchText.incidentsBacklogGrowth),
  ];

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
  );
  static const BoxStyle _ended = BoxStyle(
    padding: Insets.symmetric(horizontal: Length.px(8), vertical: Length.px(6)),
  );

  /// The live value goes before the one of the last answer.
  double? _score() =>
      model.snapshot?.sampler(_scoreId)?.value ??
      switch (model.incidents?.value) {
        final IncidentStatus status when status.scoreAvailable => status.score,
        _ => null,
      };

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_column],
    children: <Widget>[
      if (model.linkEnded)
        StyledBox.text(
          reactorText(WatchText.nowLinkEnded),
          tag: BoxTag.p,
          styles: <BoxStyle>[
            _ended,
            BoxStyle(margin: Insets.zero, color: WorkColors.of(context).muted),
          ],
        ),
      _now(),
      _factors(context),
    ],
  );

  Widget _now() => Follow<(double?, String, String, String)>(
    of: <Watchable>[model.live, ?model.incidents, model.console.alerts],
    pick: () => (
      _score(),
      incidentStateLabel(model.incidents?.value?.state ?? ''),
      '${toneOf(_scoreId, _score() ?? 0, model.console.alerts.limits)}',
      <String>[
        for (final (String id, WatchText _) in _backlog)
          readingOf(model.snapshot?.sampler(id)).text,
      ].join('\n'),
    ),
    builder: (BuildContext context, (double?, String, String, String) now) {
      final double? score = now.$1;
      final String value = score == null
          ? Reading.none.value
          : reactorText(WatchText.nowScoreOf, <String, Object?>{
              'score': shownPoints(shownValue(score)),
              'limit': kIncidentScoreCritical.round(),
            });
      final WorkTone tone = score == null
          ? WorkTone.neutral
          : toneOf(_scoreId, score, model.console.alerts.limits);
      return DockPart(
        reactorText(SharedText.commonIncidentScore),
        headed: false,
        rows: <Widget>[
          DockRow(
            value,
            under: StyledBox(
              styles: const <BoxStyle>[
                BoxStyle(
                  display: BoxDisplay.flex,
                  padding: Insets.symmetric(vertical: Length.px(5)),
                ),
              ],
              children: <Widget>[
                WorkMeter(
                  ((score ?? 0) / 100).clamp(0.0, 1.0),
                  width: double.infinity,
                  tone: tone == WorkTone.neutral ? WorkTone.accent : tone,
                ),
              ],
            ),
          ),
          if (now.$2.isNotEmpty)
            FactRow(reactorText(SharedText.commonState), now.$2),
          for (final (String id, WatchText name) in _backlog)
            if (model.snapshot?.sampler(id) case final SamplerSample sample)
              FactRow(reactorText(name), readingOf(sample).text),
        ],
      );
    },
  );

  Widget _factors(BuildContext context) {
    if (model.incidents == null) return nothing;
    return Follow<(String?, bool)>(
      of: <Watchable>[model.incidents!, model.console.preferences],
      pick: () => (
        model.incidents!.value == null
            ? null
            : <String>[
                for (final IncidentContributor each
                    in model.incidents!.value!.contributors)
                  '${each.label} ${factorText(each)} ${each.pressure}',
              ].join('\n'),
        model.console.preferences.advanced,
      ),
      builder: (BuildContext context, (String?, bool) now) {
        if (now.$1 == null) return nothing;
        final List<IncidentContributor> all =
            model.incidents!.value!.contributors;
        final List<IncidentContributor> shown = <IncidentContributor>[
          for (final IncidentContributor each in all)
            if (now.$2 || each.available && each.scorePoints > 0) each,
        ];
        return StyledBox(
          styles: const <BoxStyle>[_column],
          children: <Widget>[
            DockPart(
              reactorText(WatchText.incidentsContributors),
              rows: <Widget>[
                if (shown.isEmpty)
                  DockRow(reactorText(WatchText.incidentsNoFactors)),
                for (final IncidentContributor each in shown)
                  DockRow(
                    each.label,
                    value: factorText(each),
                    end: <Widget>[
                      if (each.available)
                        WorkMeter(each.pressure.clamp(0.0, 1.0)),
                    ],
                  ),
              ],
            ),
            if (!now.$2 && all.length > shown.length)
              HiddenRows(all.length - shown.length),
          ],
        );
      },
    );
  }
}
