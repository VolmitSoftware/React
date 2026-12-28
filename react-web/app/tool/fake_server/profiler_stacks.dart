part of 'profiler_fixtures.dart';

/// One frame of the fake tree while it is built: weights, not samples.
final class _Shape {
  _Shape(this.method, this.owner, [this.weight = 0]);

  final String method;
  final String owner;

  /// The share of samples spent in this frame itself.
  double weight;
  final List<_Shape> children = <_Shape>[];

  _Shape child(String method, String owner, [double weight = 0]) {
    for (final _Shape existing in children) {
      if (existing.method == method) {
        existing.weight += weight;
        return existing;
      }
    }
    final _Shape created = _Shape(method, owner, weight);
    children.add(created);
    return created;
  }

  _Shape path(List<(String, String)> frames, double weight) {
    _Shape node = this;
    for (final (String method, String owner) in frames) {
      node = node.child(method, owner);
    }
    node.weight += weight;
    return node;
  }
}

final List<(String, String)> _threadNames = <(String, String)>[
  ('Server thread', 'RUNNABLE'),
  ('Netty Epoll Server IO #0', 'RUNNABLE'),
  ('Netty Epoll Server IO #1', 'RUNNABLE'),
  for (int worker = 1; worker <= 12; worker++)
    ('Worker-Main-$worker', worker % 3 == 0 ? 'WAITING' : 'RUNNABLE'),
  ('Chunk I/O Executor', 'TIMED_WAITING'),
  ('Craft Scheduler Thread - 4', 'TIMED_WAITING'),
  ('Craft Scheduler Thread - 7', 'RUNNABLE'),
  ('Iris Mantle Writer', 'RUNNABLE'),
  ('React Web', 'RUNNABLE'),
  ('Async Chat Thread - #2', 'WAITING'),
  ('dynmap-render', 'RUNNABLE'),
];

/// The stacks that a running server would be caught in.
extension _Stacks on FakeProfiler {
  /// How much a plugin works this moment: its base share, swaying slowly
  /// with the samples so the live view moves and a stopped one holds still.
  double _sway(FakeOwnerSpec owner, int index, int samples) {
    final double phase = samples / 800 + index * 1.7 + profile.index;
    final double stress = profile.isCritical
        ? 1.8
        : (profile.isStressed ? 1.3 : 1);
    final double bias = index == profile.index * 3 % fakeOwnerSpecs.length
        ? 2.5
        : 1;
    return owner.work * stress * bias * (1 + 0.35 * math.sin(phase));
  }

  List<_Shape> _shapes(int samples) {
    final _Shape main = _Shape('Server thread', _minecraft);
    const String server = 'net.minecraft.server.MinecraftServer';
    final _Shape run = main.child('$server.runServer', _minecraft);
    run
        .child('$server.waitUntilNextTick', _minecraft)
        .child('java.util.concurrent.locks.LockSupport.parkNanos', _java, 9);
    final _Shape tick = run.child('$server.tickServer', _minecraft, 0.4);
    final _Shape children = tick.child('$server.tickChildren', _minecraft, 0.3);
    final _Shape level = children.child(
      'net.minecraft.server.level.ServerLevel.tick',
      _minecraft,
      0.5,
    );
    level
        .child(
          'net.minecraft.server.level.ServerChunkCache.tick',
          _minecraft,
          1.2,
        )
        .child('net.minecraft.server.level.ChunkMap.tick', _minecraft, 2.1)
        .child(
          'net.minecraft.world.level.chunk.LevelChunk.postProcessGeneration',
          _minecraft,
          0.7,
        );
    final _Shape entities = level
        .child(
          'net.minecraft.world.level.entity.EntityTickList.forEach',
          _minecraft,
          0.2,
        )
        .child(
          'net.minecraft.server.level.ServerLevel.tickNonPassenger',
          _minecraft,
          0.6,
        );
    entities
        .child('net.minecraft.world.entity.Mob.aiStep', _minecraft, 2.8)
        .child(
          'net.minecraft.world.entity.ai.goal.GoalSelector.tick',
          _minecraft,
          1.9,
        )
        .child(
          'net.minecraft.world.entity.ai.navigation.PathNavigation.createPath',
          _minecraft,
          1.4,
        );
    entities
        .child(
          'net.minecraft.world.entity.item.ItemEntity.tick',
          _minecraft,
          0.9,
        )
        .child('java.util.ArrayList.forEach', _java, 0.3);
    level.child(
      'net.minecraft.world.level.redstone.NeighborUpdater.updateNeighborsAtExceptFromFacing',
      _minecraft,
      0.8,
    );
    children
        .child(
          'net.minecraft.server.network.ServerConnectionListener.tick',
          _minecraft,
          0.4,
        )
        .child('net.minecraft.network.Connection.tick', _minecraft, 0.6);
    final _Shape heartbeat = children.child(
      'org.bukkit.craftbukkit.scheduler.CraftScheduler.mainThreadHeartbeat',
      _minecraft,
      0.1,
    );
    final _Shape events = entities
        .child(
          'org.bukkit.craftbukkit.event.CraftEventFactory.callEvent',
          _minecraft,
        )
        .child(
          'org.bukkit.plugin.SimplePluginManager.callEvent',
          _minecraft,
          0.05,
        )
        .child(
          'org.bukkit.plugin.RegisteredListener.callEvent',
          _minecraft,
          0.05,
        );
    _deepServerThread(level, entities, samples);
    final Map<String, _Shape> workers = <String, _Shape>{
      for (final (String name, String _) in _threadNames.skip(1))
        name: _Shape(name, _minecraft),
    };
    _Shape thread(String name) => workers[name]!;
    thread('Netty Epoll Server IO #0').path(<(String, String)>[
      ('io.netty.util.concurrent.FastThreadLocalRunnable.run', _minecraft),
      ('io.netty.util.internal.ThreadExecutorMap\$2.run', _minecraft),
      ('io.netty.util.concurrent.SingleThreadEventExecutor\$4.run', _minecraft),
      ('io.netty.channel.epoll.EpollEventLoop.run', _minecraft),
      ('io.netty.channel.epoll.Native.epollWait', _minecraft),
    ], 6);
    for (final String name in <String>[
      'Netty Epoll Server IO #0',
      'Netty Epoll Server IO #1',
    ]) {
      thread(name).path(<(String, String)>[
        ('io.netty.util.concurrent.FastThreadLocalRunnable.run', _minecraft),
        ('io.netty.util.internal.ThreadExecutorMap\$2.run', _minecraft),
        (
          'io.netty.util.concurrent.SingleThreadEventExecutor\$4.run',
          _minecraft,
        ),
        ('io.netty.channel.epoll.EpollEventLoop.run', _minecraft),
        ('io.netty.channel.epoll.EpollEventLoop.processReady', _minecraft),
        (
          'io.netty.channel.AbstractChannelHandlerContext.invokeChannelRead',
          _minecraft,
        ),
        ('net.minecraft.network.PacketEncoder.encode', _minecraft),
        ('java.util.zip.Deflater.deflate', _java),
      ], name.endsWith('#1') ? 2.5 : 1.4);
    }
    final double iris = _ownerWork('Iris', samples);
    for (int worker = 1; worker <= 12; worker++) {
      _forgeWorker(thread('Worker-Main-$worker'), worker, iris);
    }
    thread('Chunk I/O Executor').path(<(String, String)>[
      ('java.lang.Thread.run', _java),
      ('net.minecraft.util.thread.ProcessorMailbox.run', _minecraft),
      ('net.minecraft.util.thread.ProcessorMailbox.pollTask', _minecraft),
      (
        'net.minecraft.world.level.chunk.storage.IOWorker.storePendingChunk',
        _minecraft,
      ),
      ('net.minecraft.nbt.NbtIo.write', _minecraft),
      ('java.io.DataOutputStream.write', _java),
    ], 1.2);
    thread('Chunk I/O Executor').path(<(String, String)>[
      ('java.lang.Thread.run', _java),
      ('net.minecraft.util.thread.ProcessorMailbox.run', _minecraft),
      ('java.util.concurrent.locks.LockSupport.parkNanos', _java),
    ], 2);
    final List<_Shape> asyncThreads = <_Shape>[
      thread('Craft Scheduler Thread - 4'),
      thread('Craft Scheduler Thread - 7'),
    ];
    for (final (int index, FakeOwnerSpec owner) in fakeOwnerSpecs.indexed) {
      if (!owner.enabled || owner.work <= 0) continue;
      final double work = _sway(owner, index, samples);
      final String pkg = owner.package;
      for (final String task in owner.tasks) {
        final String frame = '$pkg.$task';
        heartbeat
            .child(
              'org.bukkit.craftbukkit.scheduler.CraftTask.run',
              _minecraft,
              0.02,
            )
            .child(frame, owner.id, work * 0.35 / owner.tasks.length)
            .child(
              '${_class(frame)}.process',
              owner.id,
              work * 0.4 / owner.tasks.length,
            )
            .child(
              'java.util.HashMap.get',
              _java,
              work * 0.08 / owner.tasks.length,
            );
      }
      for (final String listener in owner.listeners) {
        final String frame = '$pkg.$listener';
        events
            .child(frame, owner.id, work * 0.3 / owner.listeners.length)
            .child(
              'org.bukkit.craftbukkit.block.CraftBlock.getType',
              _minecraft,
              work * 0.1 / owner.listeners.length,
            );
      }
      if (owner.tasks.isEmpty &&
          owner.listeners.isEmpty &&
          owner.async.isEmpty) {
        heartbeat.child('$pkg.task.SyncTask.run', owner.id, work * 0.5);
      }
      for (final (int at, String job) in owner.async.indexed) {
        final _Shape runs = owner.id == 'Iris'
            ? thread('Iris Mantle Writer')
            : owner.id == 'React'
            ? thread('React Web')
            : owner.id == 'dynmap'
            ? thread('dynmap-render')
            : asyncThreads[(index + at) % asyncThreads.length];
        runs
            .child('java.lang.Thread.run', _java)
            .child('java.util.concurrent.ThreadPoolExecutor\$Worker.run', _java)
            .child('java.util.concurrent.ThreadPoolExecutor.runWorker', _java)
            .child('$pkg.$job', owner.id, work * 0.6 / owner.async.length)
            .child('java.lang.String.hashCode', _java, work * 0.05);
      }
    }
    for (final _Shape idle in asyncThreads) {
      idle.path(<(String, String)>[
        ('java.lang.Thread.run', _java),
        ('java.util.concurrent.ThreadPoolExecutor\$Worker.run', _java),
        ('java.util.concurrent.ThreadPoolExecutor.runWorker', _java),
        ('java.util.concurrent.ThreadPoolExecutor.getTask', _java),
        ('java.util.concurrent.SynchronousQueue.poll', _java),
        ('java.util.concurrent.locks.LockSupport.parkNanos', _java),
      ], 1.5);
    }
    thread('React Web').path(<(String, String)>[
      ('java.lang.Thread.run', _java),
      ('java.util.concurrent.locks.LockSupport.park', _java),
    ], 2);
    thread('Async Chat Thread - #2').path(<(String, String)>[
      ('java.lang.Thread.run', _java),
      ('java.lang.Object.wait', _java),
    ], 1);
    return <_Shape>[main, ...workers.values];
  }

  /// How hard [id] works right now, 0 when it is not loaded.
  double _ownerWork(String id, int samples) {
    for (final (int index, FakeOwnerSpec owner) in fakeOwnerSpecs.indexed) {
      if (owner.id == id) {
        return owner.enabled ? _sway(owner, index, samples) : 0;
      }
    }
    return 0;
  }

  /// The server thread past the tick loop: block entities and the deeper
  /// entity AI, with plugin frames inside.
  void _deepServerThread(_Shape level, _Shape entities, int samples) {
    final _Shape blockEntities = level
        .child('net.minecraft.world.level.Level.tickBlockEntities', _minecraft)
        .child(
          'net.minecraft.world.level.chunk.LevelChunk\$RebindableTickingBlockEntityWrapper.tick',
          _minecraft,
        )
        .child(
          'net.minecraft.world.level.chunk.LevelChunk\$BoundTickingBlockEntity.tick',
          _minecraft,
          0.2,
        );
    blockEntities.path(<(String, String)>[
      (
        'net.minecraft.world.level.block.entity.HopperBlockEntity.pushItemsTick',
        _minecraft,
      ),
      (
        'net.minecraft.world.level.block.entity.HopperBlockEntity.tryMoveItems',
        _minecraft,
      ),
      (
        'net.minecraft.world.level.block.entity.HopperBlockEntity.suckInItems',
        _minecraft,
      ),
      (
        'net.minecraft.world.level.block.entity.HopperBlockEntity.getItemsAtAndAbove',
        _minecraft,
      ),
      ('net.minecraft.world.level.Level.getEntities', _minecraft),
      (
        'net.minecraft.world.level.entity.LevelEntityGetterAdapter.get',
        _minecraft,
      ),
      (
        'net.minecraft.world.level.entity.EntitySectionStorage.getEntities',
        _minecraft,
      ),
      ('net.minecraft.util.ClassInstanceMultiMap.find', _minecraft),
    ], 1.3);
    final double items = _ownerWork('ItemsAdder', samples);
    if (items > 0) {
      blockEntities.path(<(String, String)>[
        (
          'net.minecraft.world.level.block.entity.BlockEntityTicker.tick',
          _minecraft,
        ),
        ('dev.lone.itemsadder.main.CustomFurnace.tick', 'ItemsAdder'),
        ('dev.lone.itemsadder.main.CustomFurnace.updateRecipe', 'ItemsAdder'),
        ('java.util.HashMap.get', _java),
      ], items * 0.4);
    }
    final _Shape goals = entities
        .child('net.minecraft.world.entity.Mob.aiStep', _minecraft)
        .child('net.minecraft.world.entity.LivingEntity.aiStep', _minecraft)
        .child('net.minecraft.world.entity.Mob.serverAiStep', _minecraft, 0.4)
        .child(
          'net.minecraft.world.entity.ai.goal.GoalSelector.tickRunningGoals',
          _minecraft,
          0.3,
        )
        .child(
          'net.minecraft.world.entity.ai.goal.WrappedGoal.tick',
          _minecraft,
        );
    goals.path(<(String, String)>[
      ('net.minecraft.world.entity.ai.goal.MoveToBlockGoal.tick', _minecraft),
      (
        'net.minecraft.world.entity.ai.navigation.PathNavigation.moveTo',
        _minecraft,
      ),
      (
        'net.minecraft.world.entity.ai.navigation.PathNavigation.createPath',
        _minecraft,
      ),
      ('net.minecraft.world.level.pathfinder.PathFinder.findPath', _minecraft),
      (
        'net.minecraft.world.level.pathfinder.WalkNodeEvaluator.getNeighbors',
        _minecraft,
      ),
      (
        'net.minecraft.world.level.pathfinder.WalkNodeEvaluator.findAcceptedNode',
        _minecraft,
      ),
      (
        'net.minecraft.world.level.pathfinder.WalkNodeEvaluator.getBlockPathType',
        _minecraft,
      ),
      ('net.minecraft.world.level.Level.getBlockState', _minecraft),
    ], 2.2);
    final double mythic = _ownerWork('MythicMobs', samples);
    if (mythic > 0) {
      goals.path(<(String, String)>[
        (
          'io.lumine.mythic.bukkit.adapters.ai.PathfinderAdapter.tick',
          'MythicMobs',
        ),
        (
          'io.lumine.mythic.core.mobs.ai.goals.GoalFollowTarget.tick',
          'MythicMobs',
        ),
        ('io.lumine.mythic.core.skills.SkillTrigger.run', 'MythicMobs'),
      ], mythic * 0.3);
    }
  }
}

String _class(String method) => method.substring(0, method.lastIndexOf('.'));

/// One chunk worker of a Forge-style pool: the ForkJoin and mailbox
/// plumbing, then noise, features and light down to the leaves, Iris
/// generating inside it, and the parked idle time.
void _forgeWorker(_Shape worker, int index, double iris) {
  final double sway = 1 + 0.18 * math.sin(index * 1.3);
  const List<(String, String)> pool = <(String, String)>[
    ('java.util.concurrent.ForkJoinWorkerThread.run', _java),
    ('java.util.concurrent.ForkJoinPool.runWorker', _java),
  ];
  const List<(String, String)> task = <(String, String)>[
    ...pool,
    ('java.util.concurrent.ForkJoinPool.scan', _java),
    ('java.util.concurrent.ForkJoinTask.doExec', _java),
    ('java.util.concurrent.CompletableFuture\$AsyncSupply.exec', _java),
    ('java.util.concurrent.CompletableFuture\$AsyncSupply.run', _java),
    ('net.minecraft.util.thread.ProcessorMailbox.run', _minecraft),
    ('net.minecraft.util.thread.ProcessorMailbox.pollTask', _minecraft),
    ('net.minecraft.util.thread.StrictQueue\$QueueStrictQueue.pop', _minecraft),
    (
      'net.minecraft.server.level.ChunkMap.lambda\$scheduleChunkGeneration\$27',
      _minecraft,
    ),
    ('net.minecraft.world.level.chunk.ChunkStatus.generate', _minecraft),
    (
      'net.minecraft.world.level.chunk.ChunkStatus\$SimpleGenerationTask.doWork',
      _minecraft,
    ),
  ];
  worker.path(<(String, String)>[
    ...task,
    (
      'net.minecraft.world.level.chunk.ChunkStatus.lambda\$static\$9',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.fillFromNoise',
      _minecraft,
    ),
    ('java.util.concurrent.CompletableFuture.supplyAsync', _java),
    (
      'net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.lambda\$fillFromNoise\$4',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.doFill',
      _minecraft,
    ),
    ('net.minecraft.world.level.levelgen.NoiseChunk.selectCellYZ', _minecraft),
    ('net.minecraft.world.level.levelgen.NoiseChunk.fillSlice', _minecraft),
    (
      'net.minecraft.world.level.levelgen.NoiseChunk\$NoiseInterpolator.fillArray',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.DensityFunctions\$Ap2.fillArray',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.DensityFunctions\$Ap2.compute',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.DensityFunctions\$Mapped.compute',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.DensityFunctions\$RangeChoice.compute',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.DensityFunctions\$Ap2.compute',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.DensityFunctions\$Noise.compute',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.synth.NormalNoise.getValue',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.synth.PerlinNoise.getValue',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.synth.ImprovedNoise.noise',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.synth.ImprovedNoise.sampleAndLerp',
      _minecraft,
    ),
  ], 1.9 * sway);
  worker.path(<(String, String)>[
    ...task,
    (
      'net.minecraft.world.level.chunk.ChunkStatus.lambda\$static\$12',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.chunk.ChunkGenerator.applyBiomeDecoration',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.placement.PlacedFeature.placeWithBiomeCheck',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.placement.PlacedFeature.placeWithContext',
      _minecraft,
    ),
    ('java.util.stream.ReferencePipeline\$3\$1.accept', _java),
    (
      'net.minecraft.world.level.levelgen.placement.PlacedFeature.lambda\$placeWithContext\$2',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.feature.ConfiguredFeature.place',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.feature.TreeFeature.place',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.feature.TreeFeature.doPlace',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer.createFoliage',
      _minecraft,
    ),
    ('net.minecraft.server.level.WorldGenRegion.setBlock', _minecraft),
  ], 0.9 * sway);
  worker.path(<(String, String)>[
    ...task,
    (
      'net.minecraft.world.level.chunk.ChunkStatus.lambda\$static\$14',
      _minecraft,
    ),
    (
      'net.minecraft.server.level.ThreadedLevelLightEngine.lightChunk',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.lighting.LevelLightEngine.runLightUpdates',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.lighting.LightEngine.runLightUpdates',
      _minecraft,
    ),
    (
      'net.minecraft.world.level.lighting.BlockLightEngine.propagateIncrease',
      _minecraft,
    ),
  ], 0.5 * sway);
  if (iris > 0) {
    worker.path(<(String, String)>[
      ...task,
      (
        'net.minecraft.world.level.chunk.ChunkStatus.lambda\$static\$9',
        _minecraft,
      ),
      (
        'net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.fillFromNoise',
        _minecraft,
      ),
      (
        'art.arcane.iris.engine.platform.BukkitChunkGenerator.generateNoise',
        'Iris',
      ),
      ('art.arcane.iris.engine.IrisEngine.generate', 'Iris'),
      ('art.arcane.iris.engine.framework.EngineMantle.generateMatter', 'Iris'),
      (
        'art.arcane.iris.engine.mantle.components.MantleObjectComponent.generateLayer',
        'Iris',
      ),
      ('art.arcane.iris.engine.object.IrisObject.place', 'Iris'),
      ('art.arcane.iris.util.noise.CNG.noise', 'Iris'),
      ('art.arcane.iris.util.noise.SimplexNoise.noise', 'Iris'),
    ], iris * 0.2 * sway);
  }
  worker.path(<(String, String)>[
    ...pool,
    ('java.util.concurrent.ForkJoinPool.awaitWork', _java),
    ('java.util.concurrent.locks.LockSupport.park', _java),
    ('jdk.internal.misc.Unsafe.park', _java),
  ], 3.2 / sway);
}
