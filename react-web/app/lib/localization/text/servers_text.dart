import '../reactor_text.dart';

/// Servers, alerts, pairing, settings and proxies.
enum ServersText implements ReactorText {
  serversCritical('servers.critical', '{count} critical', <String>{'count'}),
  serversOneWarning('servers.one_warning', '1 warning'),
  serversWarnings('servers.warnings', '{count} warnings', <String>{'count'}),
  serversNotReachable(
    'servers.not_reachable',
    '{count} not reachable',
    <String>{'count'},
  ),
  serversOneEnded('servers.one_ended', '1 pairing ended'),
  serversEnded('servers.ended', '{count} pairings ended', <String>{'count'}),
  serversOnePlayer('servers.one_player', '1 player'),
  serversTag('servers.tag', 'Tag'),
  serversAllTags('servers.all_tags', 'All tags'),
  serversLowerBetter('servers.lower_better', 'Lower is better'),
  serversHigherBetter('servers.higher_better', 'Higher is better'),
  serversProblem('servers.problem', 'Problem'),
  serversRole('servers.role', 'Role'),
  serversPath('servers.path', 'Path'),
  serversDirect('servers.direct', 'Direct'),
  serversRelay('servers.relay', 'Relay'),
  serversRelayInstead('servers.relay_instead', 'Relay (direct set up)'),
  serversOnline(
    'servers.online',
    '{online} of {total} servers online',
    <String>{'online', 'total'},
  ),
  serversForget('servers.forget', 'Forget server'),
  serversForgetOne('servers.forget_one', 'Forget {server}', <String>{'server'}),
  serversForgetAll('servers.forget_all', 'Forget {count} servers', <String>{
    'count',
  }),
  serversForgot('servers.forgot', 'Forgot {server}', <String>{'server'}),
  serversForgotOneBehind(
    'servers.forgot_one_behind',
    'Forgot {server} and 1 server behind it',
    <String>{'server'},
  ),
  serversForgotBehind(
    'servers.forgot_behind',
    'Forgot {server} and {count} servers behind it',
    <String>{'count', 'server'},
  ),
  serversForgotAll('servers.forgot_all', 'Forgot {count} servers', <String>{
    'count',
  }),
  serversRenamed('servers.renamed', 'Renamed to {name}', <String>{'name'}),
  serversTagged('servers.tagged', 'Saved the tags of {server}', <String>{
    'server',
  }),
  serversNoTag('servers.no_tag', 'No server has the tag “{tag}”', <String>{
    'tag',
  }),
  serversImport('servers.import', 'Import connections'),
  serversExport(
    'servers.export',
    'Export connections (contains access tokens)',
  ),
  serversImportedOne(
    'servers.imported_one',
    'Imported 1 server in place of {before}',
    <String>{'before'},
  ),
  serversImported(
    'servers.imported',
    'Imported {count} servers in place of {before}',
    <String>{'before', 'count'},
  ),
  serversImportedOneFirst('servers.imported_one_first', 'Imported 1 server'),
  serversImportedFirst(
    'servers.imported_first',
    'Imported {count} servers',
    <String>{'count'},
  ),
  serversSkippedOne('servers.skipped_one', '1 entry could not be read'),
  serversSkipped(
    'servers.skipped',
    '{count} entries could not be read',
    <String>{'count'},
  ),
  serversImportFailed(
    'servers.import_failed',
    'The connection file could not be imported',
  ),
  serversExportedOne('servers.exported_one', 'Exported 1 server'),
  serversExported('servers.exported', 'Exported {count} servers', <String>{
    'count',
  }),
  fleetImportInvalidJson('fleet_import.invalid_json', 'Invalid JSON'),
  fleetImportInvalidFile(
    'fleet_import.invalid_file',
    'Not a valid server-group export file',
  ),
  fleetImportWrongKind(
    'fleet_import.wrong_kind',
    'Not a reactor-fleet server export file',
  ),
  fleetImportInvalidServerList(
    'fleet_import.invalid_server_list',
    'Missing or invalid servers list',
  ),
  fleetImportNoValidServers(
    'fleet_import.no_valid_servers',
    'No valid servers found. Malformed entry count: {count}',
    <String>{'count'},
  ),
  fleetImportNoServers('fleet_import.no_servers', 'No servers in file'),
  detailsTitle('details.title', 'Details'),
  detailsName('details.name', 'Name'),
  detailsNameMissing('details.name_missing', 'Enter a name.'),
  detailsTags('details.tags', 'Tags'),
  detailsTagsTip(
    'details.tags_tip',
    'Separate tags with commas. The server table can be narrowed by tag.',
  ),
  detailsAddress('details.address', 'Address'),
  detailsNone('details.none', 'None'),
  detailsInUse('details.in_use', 'In use'),
  detailsSoftware('details.software', 'Software'),
  detailsPairing('details.pairing', 'Pairing'),
  detailsPairingEnds('details.pairing_ends', 'Pairing ends'),
  detailsUnlessUsed('details.unless_used', '{date} unless used', <String>{
    'date',
  }),
  detailsEnded('details.ended', 'Ended'),
  detailsFingerprint('details.fingerprint', 'Fingerprint'),
  alertsNone('alerts.none', 'No open alerts'),
  alertsAcknowledge('alerts.acknowledge', 'Acknowledge'),
  alertsAcknowledged('alerts.acknowledged', 'Acknowledged'),
  alertsAcknowledgeAll(
    'alerts.acknowledge_all',
    'Acknowledge all {count}',
    <String>{'count'},
  ),
  alertsReopen('alerts.reopen', 'Open again'),
  alertsAlert('alerts.alert', 'Alert'),
  alertsSeverity('alerts.severity', 'Severity'),
  alertsAllSeverities('alerts.all_severities', 'All severities'),
  alertsValue('alerts.value', 'Value'),
  alertsSince('alerts.since', 'Since'),
  alertsLimits('alerts.limits', 'Limits'),
  alertsNoCritical('alerts.no_critical', 'No critical alerts'),
  alertsNoCriticalOn(
    'alerts.no_critical_on',
    'No critical alerts on {server}',
    <String>{'server'},
  ),
  alertsNoWarnings('alerts.no_warnings', 'No alerts at the warning level'),
  alertsNoWarningsOn(
    'alerts.no_warnings_on',
    'No alerts at the warning level on {server}',
    <String>{'server'},
  ),
  alertsNoneOn('alerts.none_on', 'No open alerts on {server}', <String>{
    'server',
  }),
  alertsWaitingOne('alerts.waiting_one', 'Waiting for the first values'),
  alertsWaiting(
    'alerts.waiting',
    'Waiting for the first values from {count} servers',
    <String>{'count'},
  ),
  alertsNobody('alerts.nobody', 'No server answers. Alerts need live values.'),
  pairRun('pair.run', 'Run on the server'),
  pairRunTip(
    'pair.run_tip',
    'In game or in the console. It prints a link that works once, within 10 minutes. role=viewer or role=admin changes what it allows.',
  ),
  pairLink('pair.link', 'Pairing link'),
  pairPasteLink('pair.paste_link', 'Paste the link from the console or chat.'),
  pairSetupGuide('pair.setup_guide', 'Connection setup'),
  pairPair('pair.pair', 'Pair'),
  pairServer('pair.server', 'Pair {server}', <String>{'server'}),
  pairAllows('pair.allows', 'Allows'),
  pairScopeRead('pair.scope.read', 'See performance, players and incidents'),
  pairScopeOperate('pair.scope.op_execute', 'Run actions and switch features'),
  pairScopeAdmin('pair.scope.admin', 'Change settings and run heavy actions'),
  pairScopeConsoleRead('pair.scope.console_read', 'Read the console'),
  pairScopeConsoleRun('pair.scope.console_execute', 'Run console commands'),
  pairValidity('pair.validity', 'Link'),
  pairWorksUntil('pair.works_until', 'Works until {time}, once', <String>{
    'time',
  }),
  pairBrowser('pair.browser', 'Browser name'),
  pairBrowserTip(
    'pair.browser_tip',
    'How /react web tokens lists this browser.',
  ),
  pairRemember('pair.remember', 'Remember this browser'),
  pairRememberTip(
    'pair.remember_tip',
    'Off on a shared computer: the pairing then ends with this tab.',
  ),
  pairFingerprintTip(
    'pair.fingerprint_tip',
    'Must match what /react web status prints.',
  ),
  pairLinkName('pair.link_name', 'Link name'),
  pairRunning('pair.running', 'Pairing with {server}', <String>{'server'}),
  pairPaired('pair.paired', 'Paired with {server}', <String>{'server'}),
  pairSaved('pair.saved', '{server} is paired', <String>{'server'}),
  pairProblemNotALink('pair.problem.not_a_link', 'This is not a pairing link.'),
  pairProblemUsed('pair.problem.used', 'This link was already used.'),
  pairProblemExpired('pair.problem.expired', 'This link expired.'),
  pairProblemRevoked('pair.problem.revoked', 'This link was revoked.'),
  pairProblemUnknown(
    'pair.problem.unknown',
    'The server does not know this link.',
  ),
  pairProblemOrigin(
    'pair.problem.origin',
    "The server does not accept this page's address.",
  ),
  pairProblemUnreachable(
    'pair.problem.unreachable',
    'The server did not answer.',
  ),
  pairProblemBlocked(
    'pair.problem.blocked',
    'The browser blocked the connection to your server.',
  ),
  pairProblemWrongServer(
    'pair.problem.wrong_server',
    'A different server answered.',
  ),
  pairProblemBusy('pair.problem.busy', 'The server is busy.'),
  pairProblemOther('pair.problem.other', 'The server refused the link.'),
  pairNextNewLink(
    'pair.next.new_link',
    'Run /react web pair again, then open or paste the new link.',
  ),
  pairNextNotALink(
    'pair.next.not_a_link',
    'Copy the whole link from the console or chat, or run /react web pair for a new one.',
  ),
  pairNextOrigin(
    'pair.next.origin',
    'Add {origin} to {key} in {file}, then press Pair again.',
    <String>{'file', 'key', 'origin'},
  ),
  pairNextUnreachable(
    'pair.next.unreachable',
    'Check that the server and React are running, then press Pair again.',
  ),
  pairNextBlocked(
    'pair.next.blocked',
    'Check that React is running and allow local network access if your browser asks. If your browser blocks plain HTTP, use an HTTPS reverse proxy or a secure relay.',
  ),
  pairNextMixedContent(
    'pair.next.mixed_content',
    'Use an HTTPS reverse proxy on the server or a secure WSS relay, then run /react web pair again.',
  ),
  pairNextBusy('pair.next.busy', 'Wait a few seconds, then press Pair again.'),
  pairNextOther('pair.next.other', 'Press Pair again, or make a new link.'),
  settingsDetailTip(
    'settings.detail_tip',
    "Advanced adds rare metrics, React's own values, raw configuration and connection files.",
  ),
  settingsBrowser('settings.browser', 'This browser'),
  settingsNoLanguage('settings.no_language', 'No language found'),
  settingsLimits('settings.limits', 'Alert limits'),
  settingsReset('settings.reset', 'Reset'),
  settingsResetLimits('settings.reset_limits', 'Reset limits'),
  settingsLimitsReset(
    'settings.limits_reset',
    'The limits are back to the defaults',
  ),
  settingsCriticalFrom(
    'settings.critical_from',
    'Critical from {value}',
    <String>{'value'},
  ),
  settingsNotANumber('settings.not_a_number', 'Enter a number of 0 or more.'),
  settingsUpTo('settings.up_to', 'Enter a number from 0 to {value}.', <String>{
    'value',
  }),
  settingsAboveCritical(
    'settings.above_critical',
    'Has to be above {value}, the critical limit.',
    <String>{'value'},
  ),
  proxyWithReact('proxy.with_react', '{count} with React', <String>{'count'}),
  proxyLatency('proxy.latency', 'Latency'),
  proxyVersion('proxy.version', 'Version'),
  proxyPlatform('proxy.platform', 'Platform'),
  proxyLoader('proxy.loader', 'Loader'),
  proxyLastContact('proxy.last_contact', 'Last contact'),
  proxyUnknown('proxy.unknown', 'Unknown'),
  proxyEmpty('proxy.empty', 'No servers behind this proxy'),
  proxyNeedsReact('proxy.needs_react', 'Needs React on that server'),
  proxyLoading('proxy.loading', 'Loading the servers of the proxy'),
  proxyFailed('proxy.failed', 'Could not load the servers of the proxy');

  @override
  final String key;
  @override
  final String english;
  @override
  final Set<String> placeholders;

  const ServersText(
    this.key,
    this.english, [
    this.placeholders = const <String>{},
  ]);
}
