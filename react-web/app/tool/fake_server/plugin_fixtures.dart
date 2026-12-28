/// A plugin the fake servers load: its classes live under [package], and
/// [work] is how much of the server thread it takes (0 when disabled).
final class FakeOwnerSpec {
  const FakeOwnerSpec(
    this.id,
    this.version,
    this.package,
    this.work, {
    this.enabled = true,
    this.tasks = const <String>['task.SyncTask.run'],
    this.listeners = const <String>[],
    this.async = const <String>[],
  });

  final String id;
  final String version;
  final String package;
  final double work;
  final bool enabled;

  /// Scheduler tasks, `class.method` under [package].
  final List<String> tasks;

  /// Event handlers, `class.method` under [package].
  final List<String> listeners;

  /// Work on the plugin's own threads.
  final List<String> async;

  String get name => id;
}

const List<FakeOwnerSpec> fakeOwnerSpecs = <FakeOwnerSpec>[
  FakeOwnerSpec(
    'React',
    '5.0.0',
    'art.arcane.react',
    0.9,
    tasks: <String>[
      'core.controller.SampleController.tick',
      'content.feature.FeatureEntityStacker.scan',
    ],
    listeners: <String>['core.controller.EventCostController.onEvent'],
    async: <String>[
      'web.WebServer.handle',
      'core.telemetry.SelfTelemetry.flush',
    ],
  ),
  FakeOwnerSpec(
    'Iris',
    '4.0.0',
    'art.arcane.iris',
    3.4,
    tasks: <String>[
      'engine.framework.EngineMantle.update',
      'core.pregenerator.IrisPregenerator.tick',
    ],
    listeners: <String>['engine.platform.BukkitChunkGenerator.onChunkLoad'],
    async: <String>[
      'engine.IrisEngine.generate',
      'engine.mantle.MantleWriter.flush',
      'util.noise.CNG.noise',
    ],
  ),
  FakeOwnerSpec(
    'WorldEdit',
    '7.3.10',
    'com.sk89q.worldedit',
    0.7,
    tasks: <String>['bukkit.BukkitServerInterface.tick'],
    async: <String>['extent.reorder.MultiStageReorder.commit'],
  ),
  FakeOwnerSpec(
    'Essentials',
    '2.21.0',
    'com.earth2me.essentials',
    0,
    enabled: false,
  ),
  FakeOwnerSpec(
    'LuckPerms',
    '5.4.141',
    'me.lucko.luckperms',
    0.5,
    listeners: <String>[
      'bukkit.listeners.BukkitConnectionListener.onPlayerLogin',
    ],
    async: <String>['common.cacheddata.AbstractCachedDataManager.calculate'],
  ),
  FakeOwnerSpec(
    'Vault',
    '1.7.3',
    'net.milkbowl.vault',
    0.1,
    listeners: <String>['economy.plugins.Economy_Essentials.getBalance'],
  ),
  FakeOwnerSpec(
    'PlaceholderAPI',
    '2.11.6',
    'me.clip.placeholderapi',
    0.6,
    tasks: <String>['PlaceholderAPI.setPlaceholders'],
  ),
  FakeOwnerSpec(
    'ProtocolLib',
    '5.3.0',
    'com.comphenix.protocol',
    0.8,
    listeners: <String>[
      'injector.netty.channel.NettyChannelInjector.processOutbound',
    ],
    async: <String>['async.AsyncListenerHandler.processPacket'],
  ),
  FakeOwnerSpec(
    'CoreProtect',
    '22.4',
    'net.coreprotect',
    1.2,
    listeners: <String>[
      'listener.block.BlockBreakListener.onBlockBreak',
      'listener.player.PlayerInteractListener.onPlayerInteract',
    ],
    async: <String>['consumer.Consumer.run', 'database.Database.commit'],
  ),
  FakeOwnerSpec(
    'WorldGuard',
    '7.0.12',
    'com.sk89q.worldguard',
    1.6,
    listeners: <String>[
      'bukkit.listener.WorldGuardPlayerListener.onPlayerMove',
      'bukkit.listener.EventAbstractionListener.onBlockPhysics',
    ],
  ),
  FakeOwnerSpec(
    'Citizens',
    '2.0.35',
    'net.citizensnpcs',
    1.9,
    tasks: <String>['npc.CitizensNPC.update', 'npc.ai.CitizensNavigator.run'],
  ),
  FakeOwnerSpec(
    'Multiverse-Core',
    '4.3.14',
    'com.onarandombox.MultiverseCore',
    0.2,
    listeners: <String>['listeners.MVPlayerListener.playerTeleport'],
  ),
  FakeOwnerSpec(
    'dynmap',
    '3.7',
    'org.dynmap',
    1.1,
    tasks: <String>['bukkit.DynmapPlugin.processTick'],
    async: <String>[
      'MapManager.FullWorldRenderState.run',
      'hdmap.IsoHDPerspective.render',
    ],
  ),
  FakeOwnerSpec(
    'GriefPrevention',
    '16.18.4',
    'me.ryanhamshire.GriefPrevention',
    0.7,
    listeners: <String>[
      'BlockEventHandler.onBlockPistonExtend',
      'EntityEventHandler.onEntityDamage',
    ],
  ),
  FakeOwnerSpec(
    'mcMMO',
    '2.2.024',
    'com.gmail.nossr50',
    1.4,
    listeners: <String>[
      'listeners.BlockListener.onBlockBreak',
      'listeners.EntityListener.onEntityDamageByEntity',
    ],
    tasks: <String>['runnables.SaveTimerTask.run'],
  ),
  FakeOwnerSpec(
    'ViaVersion',
    '5.1.1',
    'com.viaversion.viaversion',
    0.9,
    async: <String>['protocol.ProtocolPipelineImpl.transform'],
  ),
  FakeOwnerSpec(
    'TAB',
    '4.1.9',
    'me.neznamy.tab',
    0.6,
    tasks: <String>['shared.features.layout.LayoutManagerImpl.tick'],
    async: <String>['shared.cpu.CpuManager.runMeasuredTask'],
  ),
  FakeOwnerSpec(
    'DiscordSRV',
    '1.28.0',
    'github.scarsz.discordsrv',
    0.3,
    listeners: <String>['listeners.PlayerChatListener.onAsyncPlayerChat'],
    async: <String>['dependencies.jda.internal.requests.Requester.execute'],
  ),
  FakeOwnerSpec(
    'MythicMobs',
    '5.7.2',
    'io.lumine.mythic',
    2.3,
    tasks: <String>[
      'core.mobs.MobExecutor.tick',
      'core.skills.SkillExecutor.runSkill',
    ],
    listeners: <String>['core.spawning.spawners.SpawnerManager.onChunkLoad'],
  ),
  FakeOwnerSpec(
    'ModelEngine',
    '4.0.8',
    'com.ticxo.modelengine',
    1.5,
    tasks: <String>['core.model.ActiveModelImpl.tick'],
    async: <String>['core.render.ModelRenderer.sendPackets'],
  ),
  FakeOwnerSpec(
    'Jobs',
    '5.2.4.4',
    'com.gamingmesh.jobs',
    0.4,
    listeners: <String>['listeners.JobsPaymentListener.onBlockBreak'],
  ),
  FakeOwnerSpec(
    'Chunky',
    '1.4.28',
    'org.popcraft.chunky',
    0.8,
    tasks: <String>['GenerationTask.run'],
  ),
  FakeOwnerSpec('HeadDatabase', '4.21.0', 'me.arcaniax.hdb', 0.1),
  FakeOwnerSpec(
    'DecentHolograms',
    '2.8.12',
    'eu.decentsoftware.holograms',
    0.5,
    tasks: <String>['api.holograms.HologramManager.tick'],
  ),
  FakeOwnerSpec(
    'Votifier',
    '2.7.3',
    'com.vexsoftware.votifier',
    0.05,
    async: <String>['net.VotifierSession.read'],
  ),
  FakeOwnerSpec(
    'SkinsRestorer',
    '15.4.4',
    'net.skinsrestorer',
    0.15,
    listeners: <String>['bukkit.listener.PlayerJoinListener.onJoin'],
  ),
  FakeOwnerSpec(
    'Geyser-Spigot',
    '2.5.0',
    'org.geysermc.geyser',
    0.9,
    async: <String>[
      'session.GeyserSession.tick',
      'translator.protocol.java.JavaLevelChunkTranslator.translate',
    ],
  ),
  FakeOwnerSpec('floodgate', '2.2.3', 'org.geysermc.floodgate', 0.05),
  FakeOwnerSpec(
    'BlueMap',
    '5.4',
    'de.bluecolored.bluemap',
    0.6,
    async: <String>[
      'common.rendermanager.RenderManager.renderTask',
      'core.map.hires.HiresModelManager.render',
    ],
  ),
  FakeOwnerSpec(
    'Quests',
    '3.15.2',
    'com.leonardobishop.quests',
    0.35,
    listeners: <String>['bukkit.tasktype.type.MiningTaskType.onBlockBreak'],
  ),
  FakeOwnerSpec('ShopGUIPlus', '1.97.1', 'net.brcdev.shopgui', 0.2),
  FakeOwnerSpec(
    'ItemsAdder',
    '4.0.4',
    'dev.lone.itemsadder',
    1.0,
    tasks: <String>['main.Hud.tick'],
    listeners: <String>['main.CustomBlocksListener.onBlockPhysics'],
  ),
];
