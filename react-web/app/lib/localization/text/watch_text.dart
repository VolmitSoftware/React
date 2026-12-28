import '../reactor_text.dart';

/// Now and Metrics.
enum WatchText implements ReactorText {
  worldsTitle('screen.worlds.title', 'Worlds'),
  metricsAverage('screen.metrics.average', 'Average'),
  incidentsBacklog('screen.incidents.backlog', 'Backlog'),
  incidentsBacklogGrowth('screen.incidents.backlog_growth', 'Backlog growth'),
  incidentsContributors(
    'screen.incidents.contributing_factors',
    'Contributing factors',
  ),
  incidentsEvidence('screen.incidents.evidence', 'Evidence'),
  incidentsDetails('screen.incidents.details', 'Details'),
  incidentsNoFactors('screen.incidents.no_factors', 'No contributing factors'),
  metricsNonePublished('screen.metrics.none_published', 'No metrics published'),
  environmentDisk('screen.environment.disk', 'Disk'),
  environmentSystemMounts('screen.environment.system_mounts', 'System mounts'),
  environmentNetwork('screen.environment.network', 'Network'),
  environmentModTraffic('screen.environment.mod_traffic', 'Traffic by mod'),
  nowCriticalFor('screen.now.critical_for', 'Critical for {age}', <String>{
    'age',
  }),
  nowWarningFor('screen.now.warning_for', 'Warning for {age}', <String>{'age'}),
  nowProblems('screen.now.problems', 'Problems'),
  nowNoProblems('screen.now.no_problems', 'No open problems'),
  nowProblem('screen.now.problem', 'Problem'),
  nowValue('screen.now.value', 'Value'),
  nowSince('screen.now.since', 'Since'),
  nowAge('screen.now.age', 'Age'),
  nowLimited('screen.now.limited', '{value}, limit {limit}', <String>{
    'limit',
    'value',
  }),
  nowAcknowledge('screen.now.acknowledge', 'Acknowledge'),
  nowAcknowledged('screen.now.acknowledged', 'Acknowledged'),
  nowResolvedAfter(
    'screen.now.resolved_after',
    'Resolved after {age}',
    <String>{'age'},
  ),
  nowEarlier('screen.now.earlier', 'Earlier'),
  nowShowMore('screen.now.show_more', 'Show {count} more', <String>{'count'}),
  nowRun('screen.now.run', 'Run {action}', <String>{'action'}),
  nowOpenConsole('screen.now.open_console', 'Open the console'),
  nowCopyReport('screen.now.copy_report', 'Copy a report'),
  nowReport('screen.now.report', 'Report'),
  nowOpenMetrics('screen.now.open_metrics', 'Open in Metrics'),
  nowCause('screen.now.cause', 'Cause'),
  nowWhere('screen.now.where', 'Where'),
  nowWhatToDo('screen.now.what_to_do', 'What to do'),
  nowWhatReactDid('screen.now.what_react_did', 'What React did'),
  nowOpenProfiler('screen.now.open_profiler', 'Open the Profiler'),
  nowOpenMemory('screen.now.open_memory', 'Open Memory'),
  nowShowOnMap('screen.now.show_on_map', 'Show on map'),
  nowScoreOf('screen.now.score_of', '{score}, critical from {limit}', <String>{
    'limit',
    'score',
  }),
  nowPoints('screen.now.points', '{points} points', <String>{'points'}),
  nowIncidentsFailed(
    'screen.now.incidents_failed',
    'Could not load the incidents',
  ),
  nowLinkEnded('screen.now.link_ended', 'The problem of this link has ended'),
  nowPhase('screen.now.phase', 'Phase'),
  nowSource('screen.now.source', 'Source'),
  metricsSearch('screen.metrics.search', 'Search metrics'),
  metricsNothing(
    'screen.metrics.nothing',
    'No metric contains “{text}”',
    <String>{'text'},
  ),
  metricsGroup('screen.metrics.group', 'Group'),
  metricsMetric('screen.metrics.metric', 'Metric'),
  metricsChart('screen.metrics.chart', 'Chart'),
  metricsNow('screen.metrics.now', 'Now'),
  metricsLastMinutes(
    'screen.metrics.last_minutes',
    'Last {count} min',
    <String>{'count'},
  ),
  metricsLowest('screen.metrics.lowest', 'Lowest'),
  metricsHighest('screen.metrics.highest', 'Highest'),
  metricsLast('screen.metrics.last', 'Last'),
  metricsId('screen.metrics.id', 'Id'),
  metricsValues('screen.metrics.values', 'Values'),
  metricsCount('screen.metrics.count', '{count} values', <String>{'count'}),
  metricsEvery('screen.metrics.every', 'every {step}', <String>{'step'}),
  metricsStoredSince(
    'screen.metrics.stored_since',
    'stored since {date}',
    <String>{'date'},
  ),
  metricsLastValue('screen.metrics.last_value', 'Last value {date}', <String>{
    'date',
  }),
  metricsNoHistory('screen.metrics.no_history', 'This server keeps no history'),
  metricsFacts('screen.metrics.facts', 'Facts'),
  metricsAllFacts('screen.metrics.all_facts', 'all facts'),
  metricsFactsLive(
    'screen.metrics.facts_live',
    'Host facts need a live connection.',
  ),
  metricsFactsLoading('screen.metrics.facts_loading', 'Loading host facts'),
  metricsFactsFailed(
    'screen.metrics.facts_failed',
    'Could not load the host facts',
  );

  @override
  final String key;
  @override
  final String english;
  @override
  final Set<String> placeholders;

  const WatchText(
    this.key,
    this.english, [
    this.placeholders = const <String>{},
  ]);
}
