import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';
import 'package:clock/clock.dart';

import '../../frame/frame_state.dart';
import '../../frame/go_to.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/action_descriptor.dart';
import '../../model/ages.dart';
import '../../model/incident_status.dart';
import '../../model/limits.dart';
import '../../model/metric_catalog.dart';
import '../../model/range_history.dart';
import '../../model/reading.dart';
import '../../model/series_view.dart';
import '../../plot/time_chart.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../state/problem_desk.dart';
import '../../ui/ui.dart';
import '../metrics/series_follow.dart';
import 'now_model.dart';
import 'problem_actions.dart';

/// Everything that is known about the picked problem, and what to do. A part
/// without content is not there.
class ProblemDetails extends StatelessWidget {
  const ProblemDetails(this.model, {super.key});

  final NowModel model;

  /// The records of an incident only ever grow, so their count says whether
  /// there is news.
  String _shown() {
    final Problem? problem = model.picked;
    final Incident? incident = problem?.incident;
    return <Object?>[
      problem?.id,
      problem?.acknowledged,
      problem?.alert == null,
      incident?.id,
      incident?.events.length,
      incident?.latest.occurredAtMs,
      incident?.actions.length,
      incident?.actions.firstOrNull?.status,
      model.endedAt,
    ].join(' ');
  }

  @override
  Widget build(BuildContext context) => Follow<String>(
    of: <Watchable>[model],
    pick: _shown,
    builder: (BuildContext context, String _) {
      final Problem? problem = model.picked;
      if (problem == null) return nothing;
      final Incident? incident = problem.incident;
      return StyledBox(
        styles: const <BoxStyle>[
          BoxStyle(display: BoxDisplay.flex, direction: FlexDirection.column),
        ],
        children: <Widget>[
          _Facts(model, problem),
          _Chart(model, problem),
          if (incident != null) ..._cause(incident),
          if (problem.place case final IncidentLocation place)
            _where(context, place),
          if (model.endedAt == null) _Steps(model, problem),
          if (incident != null) ...<Widget>[
            _done(context, incident),
            _evidence(context, incident),
            _more(problem, incident),
          ],
        ],
      );
    },
  );

  List<Widget> _cause(Incident incident) {
    final Set<String> said = <String>{
      incident.start.summary.trim(),
      incident.start.cause.trim(),
    }..remove('');
    return <Widget>[
      if (said.isNotEmpty)
        DockPart(
          reactorText(WatchText.nowCause),
          rows: <Widget>[for (final String text in said) DockText(text)],
        ),
    ];
  }

  Widget _where(BuildContext context, IncidentLocation place) {
    final MapPlace map = MapPlace(
      model.server.serverId,
      world: place.world,
      x: place.x,
      z: place.z,
      radius: 8,
    );
    return DockPart(
      reactorText(WatchText.nowWhere),
      rows: <Widget>[
        DockRow(
          NowModel.placeText(place),
          end: <Widget>[
            if (model.server.supports<IHeatmapClient>())
              Button.outline(
                label: reactorText(WatchText.nowShowOnMap),
                href: model.console.route.href(map),
                onNavigate: (Uri _) => openPlace(model.console, map),
              ),
            CopyButton('${place.world} ${place.x} ${place.y} ${place.z}'),
          ],
        ),
      ],
    );
  }

  Widget _done(BuildContext context, Incident incident) {
    final List<IncidentAction> actions = incident.actions;
    if (actions.isEmpty) return nothing;
    return DockPart(
      reactorText(WatchText.nowWhatReactDid),
      rows: <Widget>[
        for (final IncidentAction action in actions)
          DockRow(
            action.label,
            value: action.occurredAtMs == 0
                ? null
                : clockText(
                    DateTime.fromMillisecondsSinceEpoch(action.occurredAtMs),
                  ),
            under: dockNote(
              context,
              inOneLine(<String>[
                incidentStateLabel(action.status),
                if (action.detail.isNotEmpty) action.detail,
              ]),
            ),
          ),
      ],
    );
  }

  Widget _evidence(BuildContext context, Incident incident) {
    final List<IncidentContributor> measured = incident.events
        .map((IncidentRecord event) => event.evidence)
        .firstWhere(
          (List<IncidentContributor> all) => all.isNotEmpty,
          orElse: () => const <IncidentContributor>[],
        );
    if (measured.isEmpty) return nothing;
    return DockPart(
      reactorText(WatchText.incidentsEvidence),
      rows: <Widget>[
        for (final IncidentContributor each in measured)
          DockRow(each.label, value: factorText(each)),
      ],
    );
  }

  Widget _more(Problem problem, Incident incident) => Follow<bool>(
    of: <Watchable>[model.console.preferences],
    pick: () => model.console.preferences.advanced,
    builder: (BuildContext context, bool advanced) {
      final List<(String, String)> pairs = <(String, String)>[
        for (final MapEntry<String, String> pair
            in incident.latest.context.entries)
          if (!_said(problem, pair.key)) (factName(pair.key), pair.value),
        if (advanced) ...<(String, String)>[
          if (incident.latest.phase case final String phase
              when phase.isNotEmpty)
            (reactorText(WatchText.nowPhase), phase),
          if (incident.latest.source case final String source
              when source.isNotEmpty)
            (reactorText(WatchText.nowSource), source),
        ],
      ];
      return pairs.isEmpty
          ? nothing
          : DockPart(
              reactorText(WatchText.incidentsDetails),
              rows: <Widget>[
                for (final (String name, String value) in pairs)
                  FactRow(name, value),
              ],
            );
    },
  );
}

/// Whether the side column or "Where" says already what [key] stands for.
bool _said(Problem problem, String key) => switch (key) {
  'server' => true,
  'world' || 'worldId' || 'x' || 'y' || 'z' => problem.place != null,
  _ => false,
};

/// "142 ms, 31 points", or "no value" for an input that was not there.
String factorText(IncidentContributor factor) => factor.available
    ? inOneLine(<String>[
        if (factor.display.isNotEmpty) factor.display,
        reactorText(WatchText.nowPoints, <String, Object?>{
          'points': shownPoints(factor.scorePoints),
        }),
      ])
    : reactorText(SharedText.valueNone);

String shownPoints(double points) => points == points.roundToDouble()
    ? '${points.round()}'
    : points.toStringAsFixed(1);

/// "Resolved after 3 min", and the value of the problem where the list does
/// not stand beside the dock.
class _Facts extends StatelessWidget {
  const _Facts(this.model, this.problem);

  final NowModel model;
  final Problem problem;

  @override
  Widget build(BuildContext context) => Follow<String>(
    of: <Watchable>[
      model,
      model.live,
      model.console.alerts,
      model.console.ages,
      model.console.frame,
    ],
    pick: () {
      final String outcome = model.outcomeOf(problem);
      final bool alone = model.console.frame.fit != FrameFit.wide;
      return <String>[
        outcome,
        if (alone && outcome.isEmpty) ...<String>[
          model.valueOf(problem),
          problem.since.text(clock.now()),
        ],
      ].where((String text) => text.isNotEmpty).join('\n');
    },
    builder: (BuildContext context, String text) => text.isEmpty
        ? nothing
        : StyledBox(
            styles: const <BoxStyle>[dockFacts],
            children: <Widget>[
              if (model.endedAt == null) SeverityMark(problem.tone),
              for (final String fact in text.split('\n'))
                StyledBox.text(
                  fact,
                  reading: sideFor(context, fact),
                  styles: const <BoxStyle>[
                    BoxStyle(tabularFigures: true, weight: 600),
                  ],
                ),
            ],
          ),
  );
}

/// The metric of the problem over the last hour.
class _Chart extends StatelessWidget {
  const _Chart(this.model, this.problem);

  final NowModel model;
  final Problem problem;

  static const BoxStyle _part = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
  );
  static const BoxStyle _inset = BoxStyle(
    padding: Insets.symmetric(horizontal: Length.px(8)),
  );
  static const BoxStyle _named = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.baseline,
    columnGap: Length.px(8),
    minWidth: Length.zero,
  );
  static final BoxStyle _name = const BoxStyle(
    margin: Insets.zero,
    fontSize: Length.rem(.8125),
    weight: 600,
  ).under(oneLine);

  @override
  Widget build(BuildContext context) {
    final String? metric = metricOf(problem);
    if (metric == null) return nothing;
    return StyledBox(
      styles: const <BoxStyle>[_part],
      children: <Widget>[
        Follow<(String?, double?)>(
          of: <Watchable>[model, model.live, model.console.frame],
          pick: () => (model.dockChartId, model.picked?.alert?.threshold),
          builder: (BuildContext context, (String?, double?) now) =>
              switch (now.$1) {
                final String id => StyledBox(
                  styles: const <BoxStyle>[_inset],
                  children: <Widget>[_chart(id, now.$2)],
                ),
                null => nothing,
              },
        ),
        DockLink(
          reactorText(WatchText.nowOpenMetrics),
          href: model.console.route.href(
            MetricsPlace(model.server.serverId, metric: metric),
          ),
        ),
      ],
    );
  }

  static Widget _title(BuildContext context, String name, String range) =>
      StyledBox(
        styles: const <BoxStyle>[_named],
        children: <Widget>[
          StyledBox.text(name, tag: BoxTag.h3, styles: <BoxStyle>[_name]),
          StyledBox.text(
            range,
            styles: <BoxStyle>[BoxStyle(color: WorkColors.of(context).muted)],
          ),
        ],
      );

  /// The [limit] is the one that the problem went past, or else the first.
  Widget _chart(String id, double? limit) => SeriesFollow(
    server: model.server,
    id: id,
    offers: model.dockOffers,
    builder: (BuildContext context, SeriesView series, ChartRange range) {
      final String name = metricRow(
        id,
      ).name(model.snapshot?.sampler(id), modded: model.server.identity.modded);
      return TimeChart(
        id: 'problem-chart',
        label: name,
        series: series,
        range: range,
        names: <String, String>{id: name},
        unit: chartUnitOf(model.snapshot?.sampler(id), <double>[
          for (final SeriesLine line in series.lines) ...line.values,
        ]),
        limit: limit ?? limitOf(id, model.console.alerts.limits),
        height: 96,
        showsNewest: false,
        lead: _title(context, name, rangeText(range)),
        retry: model.server.series?.retry,
      );
    },
  );
}

/// Up to three actions, then the place that shows more.
class _Steps extends StatelessWidget {
  const _Steps(this.model, this.problem);

  final NowModel model;
  final Problem problem;

  @override
  Widget build(BuildContext context) => Follow<String>(
    of: <Watchable>[
      if (model.server.supports<IActionClient>()) model.server.actions,
      model.console.frame,
    ],
    pick: () => <String>[
      for (final ActionDescriptor step in model.stepsOf(problem))
        '${step.id} ${step.name} ${step.destructive}',
    ].join('\n'),
    builder: (BuildContext context, String _) {
      final List<ActionDescriptor> steps = model.stepsOf(problem);
      final Widget? next = _next();
      if (steps.isEmpty && next == null) return nothing;
      return StyledBox(
        styles: const <BoxStyle>[
          BoxStyle(display: BoxDisplay.flex, direction: FlexDirection.column),
        ],
        children: <Widget>[
          DockPart(
            reactorText(WatchText.nowWhatToDo),
            rows: <Widget>[
              for (final ActionDescriptor step in steps) _step(context, step),
            ],
          ),
          ?next,
        ],
      );
    },
  );

  Widget _step(BuildContext context, ActionDescriptor step) => DockRow(
    step.name,
    key: ValueKey<String>(step.id),
    under: step.destructive
        ? dockNote(
            context,
            reactorText(SharedText.actionsDestructive),
            tone: WorkTone.warning,
          )
        : null,
    end: <Widget>[
      GrantBuilder(
        server: model.server,
        need: needOf(step),
        builder: (BuildContext context, Grant grant) {
          final String name = reactorText(WatchText.nowRun, <String, Object?>{
            'action': step.name,
          });
          return Gated(
            grant: grant,
            label: name,
            builder: (bool enabled) => Button(
              label: reactorText(SharedText.consoleRun),
              semanticLabel: name,
              variant: step.id == kPlaybook
                  ? ButtonVariant.primary
                  : ButtonVariant.outline,
              size: ButtonSize.sm,
              disabled: !enabled,
              onPressed: enabled ? () => model.run(step, problem) : null,
            ),
          );
        },
      ),
    ],
  );

  Widget? _next() => switch (lookNext(problem)) {
    LookNext.profiler => DockLink(
      reactorText(WatchText.nowOpenProfiler),
      href: model.console.route.href(ProfilerPlace(model.server.serverId)),
    ),
    LookNext.memory => DockLink(
      reactorText(WatchText.nowOpenMemory),
      href: model.console.route.href(
        MetricsPlace(model.server.serverId, group: MetricGroup.memory),
      ),
    ),
    null => null,
  };
}
