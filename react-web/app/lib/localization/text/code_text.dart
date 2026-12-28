import '../reactor_text.dart';

/// Map, Profiler and Snapshots.
enum CodeText implements ReactorText {
  heatmapsLoading('screen.heatmaps.loading', 'Loading heatmaps'),
  heatmapsWorld('screen.heatmaps.world', 'World'),
  mapRadius('screen.heatmaps.radius_chunks', 'Radius in chunks'),
  mapWholeNumber(
    'map.whole_number',
    'Enter a whole number between {min} and {max}.',
    <String>{'max', 'min'},
  ),
  mapDataFrom('map.data_from', 'Data from {time}', <String>{'time'}),
  mapLoading('map.loading', 'Loading {map}', <String>{'map'}),
  heatmapsZoomIn('screen.heatmaps.zoom_in', 'Zoom in'),
  heatmapsZoomOut('screen.heatmaps.zoom_out', 'Zoom out'),
  mapGoToSpawn('screen.heatmaps.center_spawn', 'Go to spawn'),
  mapShowBorder('screen.heatmaps.fit_border', 'Show the whole border'),
  mapNoBorder('map.no_border', 'No world border'),
  mapWorldBorder('map.world_border', 'World border'),
  mapSpawn('map.spawn', 'Spawn'),
  mapGoToPlace('map.go_to_place', 'Go to a place'),
  mapCountIn('map.count_in', 'Count in'),
  mapBlocks('map.blocks', 'Blocks'),
  mapNeedsLive(
    'screen.heatmaps.live_required',
    'The map needs a live connection.',
  ),
  profilerSnapshots('screen.profiler.snapshots', 'Snapshots'),
  profilerSampler('screen.profiler.sampler', 'Sampler'),
  profilerOff('screen.profiler.off', 'Off'),
  profilerStart('screen.profiler.start', 'Start'),
  profilerStop('screen.profiler.stop', 'Stop'),
  profilerClear('screen.profiler.reset', 'Clear {samples}', <String>{
    'samples',
  }),
  profilerClearTitle('profiler.clear_title', 'Clear {samples}?', <String>{
    'samples',
  }),
  profilerOneSample('profiler.one_sample', '1 sample'),
  profilerSampleCount('profiler.sample_count', '{count} samples', <String>{
    'count',
  }),
  profilerMethods('profiler.methods', 'Methods'),
  profilerFlameGraph('profiler.flame_graph', 'Flame graph'),
  profilerLoading('profiler.loading', 'Loading the profile'),
  profilerTimeLeft('profiler.time_left', '{time} left', <String>{'time'}),
  profilerSamples('screen.profiler.samples', 'Samples'),
  profilerInterval('screen.profiler.interval', 'Interval'),
  profilerStopsAfter('screen.profiler.stops_after', 'Stops after'),
  profilerThreads('screen.profiler.threads', 'Threads'),
  profilerThreadsServer('screen.profiler.threads_server', 'Server thread'),
  profilerThreadsAll('screen.profiler.threads_all', 'All threads'),
  profilerRefreshEvery('screen.profiler.refresh_every', 'Update every'),
  profilerRefreshNow('screen.profiler.refresh_now', 'Refresh now'),
  profilerHotMethods('screen.profiler.hot_methods', 'Hot methods'),
  profilerMethod('screen.profiler.method', 'Method'),
  profilerSelf('screen.profiler.self', 'Self'),
  profilerTotal('screen.profiler.total', 'Total'),
  profilerTopMethod('screen.profiler.top_method', 'Top method'),
  profilerCallTree('screen.profiler.call_tree', 'Call tree'),
  profilerThread('screen.profiler.thread', 'Thread'),
  profilerThreadState('screen.profiler.thread_state', 'Thread state'),
  profilerNoSamples('screen.profiler.no_samples', 'No samples yet'),
  profilerUnsupported(
    'screen.profiler.unsupported',
    'This server has no profiler',
  ),
  profilerLoadFailed(
    'screen.profiler.load_failed',
    'Could not load the profile',
  ),
  profilerFilter('screen.profiler.filter', 'Filter methods'),
  profilerNoMethod(
    'screen.profiler.no_matches',
    'No method contains “{text}”',
    <String>{'text'},
  ),
  profilerShowInTree('profiler.show_in_tree', 'Show in the call tree'),
  profilerIdle('screen.profiler.idle', 'Idle threads'),
  profilerOnly('profiler.only', 'Only {plugin}', <String>{'plugin'}),
  profilerOpenIn('profiler.open_in', 'Open in {page}', <String>{'page'}),
  profilerAllPlugins('profiler.all_plugins', 'All plugins'),
  profilerAllMods('profiler.all_mods', 'All mods'),
  profilerCloseAll('profiler.close_all', 'Close all'),
  profilerFrames('profiler.frames', '({count} frames)', <String>{'count'}),
  profilerShare('screen.profiler.share', 'Profiler share'),
  profilerRunningFor('profiler.running_for', 'Running {time}', <String>{
    'time',
  }),
  profilerOffKept('profiler.off_kept', 'Off, {time} of samples kept', <String>{
    'time',
  }),
  profilerUpdatesPaused('profiler.updates_paused', 'updates paused'),
  profilerNotStarted('profiler.not_started', 'The profiler did not start'),
  profilerNotStopped('profiler.not_stopped', 'The profiler did not stop'),
  profilerNotCleared('profiler.not_cleared', 'The samples were not cleared'),
  snapshotSave('screen.snapshots.take', 'Save a snapshot'),
  details('code.details', 'Details'),
  snapshotTaken('screen.snapshots.taken', 'Snapshot saved'),
  snapshotFailed('screen.snapshots.failed', 'Could not save the snapshot'),
  snapshotKind('screen.snapshots.kind', 'Kind'),
  snapshotKindAll('screen.snapshots.kind_all', 'All kinds'),
  snapshotKindProfile('screen.snapshots.kind_profile', 'Profile'),
  snapshotKindHeatmap('screen.snapshots.kind_heatmap', 'Heatmap'),
  snapshotLabel('screen.snapshots.label', 'Name'),
  snapshotTakenAt('screen.snapshots.taken_at', 'Taken'),
  snapshotSummary('screen.snapshots.summary', 'Summary'),
  snapshotSize('screen.snapshots.size', 'Size'),
  snapshotsOne('snapshots.one', '1 snapshot'),
  snapshotsCount('snapshots.count', '{count} snapshots', <String>{'count'}),
  snapshotsSaveOne(
    'snapshots.save_one',
    'Save one from the Profiler or the Map',
  ),
  snapshotsUnsupported(
    'snapshots.unsupported',
    'This server cannot keep snapshots',
  ),
  snapshotsLoading('snapshots.loading', 'Loading the snapshots'),
  snapshotLoading('snapshots.loading_one', 'Loading the snapshot'),
  snapshotLoadFailed(
    'snapshots.load_one_failed',
    'Could not load the snapshot',
  ),
  snapshotSavedGrid('snapshots.saved_grid', 'Saved grid'),
  snapshotsNone('screen.snapshots.none', 'No snapshots'),
  snapshotsLoadFailed(
    'screen.snapshots.load_failed',
    'Could not load the snapshots',
  ),
  snapshotExport('screen.snapshots.export', 'Export'),
  snapshotExportFailed(
    'screen.snapshots.export_failed',
    'Could not export the snapshot',
  ),
  snapshotSavePng('screen.snapshots.save_png', 'Save as a picture'),
  snapshotPngFailed(
    'screen.snapshots.png_failed',
    'Could not save the picture',
  ),
  snapshotGone('snapshots.gone', 'This snapshot is no longer on the server'),
  snapshotTooLarge(
    'snapshots.too_large',
    'This snapshot is too large for the browser',
  ),
  snapshotEmpty('snapshots.empty', 'This snapshot has no data'),
  snapshotDelete('screen.snapshots.delete', 'Delete'),
  snapshotDeleteProfile(
    'screen.snapshots.delete_title',
    'Delete the profile from {time}?',
    <String>{'time'},
  ),
  snapshotDeleteHeatmap(
    'snapshots.delete_heatmap',
    'Delete the heatmap from {time}?',
    <String>{'time'},
  ),
  snapshotDeleteNamed('snapshot.delete_named', 'Delete {name}?', <String>{
    'name',
  }),
  snapshotProfileDeleted(
    'screen.snapshots.deleted',
    'Deleted the profile from {time}',
    <String>{'time'},
  ),
  snapshotHeatmapDeleted(
    'snapshots.heatmap_deleted',
    'Deleted the heatmap from {time}',
    <String>{'time'},
  ),
  snapshotNamedDeleted('snapshot.named_deleted', 'Deleted {name}', <String>{
    'name',
  }),
  snapshotDeleteFailed(
    'screen.snapshots.delete_failed',
    'Could not delete the snapshot',
  ),
  mapNoSamplesHere('heatmap.no_scored_chunks', 'No samples here yet'),
  mapNoCellSamples('heatmap.no_loaded_samples', 'No samples'),
  mapCell('map.cell', 'Chunk'),
  mapPickCell('map.pick_cell', 'Pick a cell'),
  mapRegion('map.region', 'Region'),
  mapRegionRange('map.region_range', '{from} to {to}', <String>{'from', 'to'}),
  mapPeak('map.peak', 'Peak'),
  mapAverage('map.average', 'Average'),
  mapLegend('map.legend', 'Legend'),
  heatmapChunkCoordinate('heatmap.chunk_coordinate', 'Chunk {x}, {z}', <String>{
    'x',
    'z',
  }),
  heatmapChunkRange(
    'heatmap.chunk_range',
    'Chunks {minX} to {maxX}, {minZ} to {maxZ}',
    <String>{'maxX', 'maxZ', 'minX', 'minZ'},
  ),
  heatmapBlockRange(
    'heatmap.block_range',
    '{minX} to {maxX}, {minZ} to {maxZ}',
    <String>{'maxX', 'maxZ', 'minX', 'minZ'},
  ),
  mapNorthUp(
    'heatmap.north_up_grid',
    '{map}, map with north at the top',
    <String>{'map'},
  ),
  heatmapCopyPosition('heatmap.copy_position', 'Copy position'),
  heatmapPlayer('heatmap.player', 'Player'),
  heatmapNoOnlinePlayers('heatmap.no_online_players', 'No players online'),
  heatmapPlayersLoading('heatmap.players_loading', 'Loading players'),
  mapPlayersFailed('map.players_failed', 'Could not load the players'),
  heatmapTeleport('heatmap.teleport', 'Teleport'),
  teleportTitle(
    'heatmap.teleport_confirm_title',
    'Teleport {player} to {place}?',
    <String>{'place', 'player'},
  ),
  teleportQueued(
    'heatmap.teleport_queued',
    'Teleport of {player} queued',
    <String>{'player'},
  ),
  teleportFailed(
    'heatmap.teleport_failed',
    'Could not teleport {player}',
    <String>{'player'},
  ),
  mapGridFailed(
    'screen.heatmaps.request_failed',
    'Could not load {map}',
    <String>{'map'},
  ),
  mapListFailed('map.list_failed', 'Could not load the heatmaps'),
  mapNoHeatmaps('screen.heatmaps.no_chunk_heatmaps', 'No heatmaps'),
  heatmapsNoWorlds('screen.heatmaps.no_worlds', 'No worlds');

  @override
  final String key;
  @override
  final String english;
  @override
  final Set<String> placeholders;

  const CodeText(
    this.key,
    this.english, [
    this.placeholders = const <String>{},
  ]);
}
