package art.arcane.react.client.maps;

import art.arcane.react.api.rendering.Graph;
import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.api.rendering.MapTheme;
import art.arcane.react.api.rendering.ReactRenderer;
import art.arcane.react.api.rendering.RendererAdaptMetrics;
import art.arcane.react.api.rendering.RendererBiletoolsMetrics;
import art.arcane.react.api.rendering.RendererGlossMetrics;
import art.arcane.react.api.rendering.RendererHiddenoreMetrics;
import art.arcane.react.api.rendering.RendererIrisMetrics;
import art.arcane.react.api.rendering.RendererIrisWorldMetrics;
import art.arcane.react.api.rendering.RendererReactMetrics;
import art.arcane.react.api.rendering.RendererWormholesMetrics;
import art.arcane.react.api.rendering.SamplerRenderer;
import art.arcane.react.api.sampler.Sampler;
import art.arcane.react.api.web.heatmap.HeatmapWorldRef;
import art.arcane.react.content.feature.AdaptAbilityImpactListRenderer;
import art.arcane.react.content.feature.AdaptPressureHeatmap;
import art.arcane.react.content.feature.AnimusCostSharePieRenderer;
import art.arcane.react.content.feature.AnimusMetrics;
import art.arcane.react.content.feature.AnimusNetworkListRenderer;
import art.arcane.react.content.feature.AnimusPressureHeatmap;
import art.arcane.react.content.feature.ChunkCostHeatmap;
import art.arcane.react.content.feature.ChunkHeatmapRenderer;
import art.arcane.react.content.feature.ChunkLoadGenCostHeatmap;
import art.arcane.react.content.feature.EntityPressureHeatmap;
import art.arcane.react.content.feature.HopperThroughputHeatmap;
import art.arcane.react.content.feature.IrisBiomeSharePieRenderer;
import art.arcane.react.content.feature.IrisPressureHeatmap;
import art.arcane.react.content.feature.IrisWorldSharePieRenderer;
import art.arcane.react.content.feature.OwnerCostKindRenderer;
import art.arcane.react.content.feature.OwnerEventImpactListRenderer;
import art.arcane.react.content.feature.OwnerImpactPieRenderer;
import art.arcane.react.content.feature.OwnerSharePieRenderer;
import art.arcane.react.content.feature.PlayerImpactHeatmap;
import art.arcane.react.content.feature.RedstoneActivityHeatmap;
import art.arcane.react.content.feature.TickSpikeReplay;
import art.arcane.react.content.feature.TickSpikeReplayHeatmap;
import art.arcane.react.core.controller.LoadedChunkCoordinate;
import art.arcane.react.localization.catalog.RendererMessages;
import art.arcane.react.platform.ChunkHeatmapHost;
import art.arcane.react.platform.EventMeasurement;
import art.arcane.react.platform.IntegrationMetricsHost;
import art.arcane.react.platform.MapAnchorHost;
import art.arcane.react.platform.MapRenderTarget;
import art.arcane.react.platform.cost.OwnerCostModel;
import art.arcane.react.platform.cost.OwnerCostProbe;
import art.arcane.volmlib.integration.IntegrationMetricGroup;
import art.arcane.volmlib.integration.IntegrationMetricSample;
import art.arcane.volmlib.integration.IntegrationMetricSchema;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * One renderer of every core map kind, each fed fixed in-memory data so it draws real content without a server.
 */
final class HeadlessCatalog {
  static final UUID WORLD = UUID.fromString("00000000-0000-0000-0000-00000000beef");
  static final UUID VIEWER = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
  private static final String WORLD_KEY = "minecraft:overworld";
  private static final long SAMPLED_AT = Long.MAX_VALUE / 4L;
  private static final long COST_CLOCK_MS = 1_000_000L;
  private static final Map<String, Double> SAMPLER_VALUES = samplerValues();
  private static final List<Sampler> SAMPLERS = samplers();

  private HeadlessCatalog() {
  }

  static MapRendererRegistry registry() {
    Graph.bindLatest((String samplerId) -> {
      Double value = SAMPLER_VALUES.get(samplerId);
      return value == null ? null : new Graph.Latest(true, value);
    });

    FixedAnchors anchors = new FixedAnchors(new MapAnchorHost.MapAnchor(WORLD, 20D, 36D, false, VIEWER));
    FixedChunks chunks = new FixedChunks();
    FixedIntegrations integrations = new FixedIntegrations();
    FixedEvents events = new FixedEvents(costModel());
    Predicate<UUID> online = (UUID id) -> true;
    ChunkHeatmapRenderer.Settings settings = ChunkHeatmapRenderer.DEFAULT_SETTINGS;
    AnimusMetrics.Snapshot animus = animusSnapshot();

    List<ReactRenderer> renderers = new ArrayList<>();
    renderers.add(new RendererReactMetrics(HeadlessCatalog::sampler));
    renderers.addAll(RendererIrisMetrics.dashboards(integrations));
    renderers.addAll(RendererIrisWorldMetrics.dashboards(integrations));
    renderers.add(new RendererAdaptMetrics(integrations, () -> IntegrationMetricSchema.ADAPT_ABILITY_OPS, () -> "successful"));
    renderers.add(new RendererWormholesMetrics(integrations));
    renderers.add(new RendererGlossMetrics(integrations));
    renderers.add(new RendererHiddenoreMetrics(integrations));
    renderers.add(new RendererBiletoolsMetrics(integrations));

    renderers.add(new ChunkCostHeatmap(chunks, anchors, settings));
    renderers.add(new ChunkLoadGenCostHeatmap(chunks, anchors, settings));
    renderers.add(new EntityPressureHeatmap(chunks, anchors, settings));
    renderers.add(new RedstoneActivityHeatmap(chunks, anchors, settings));
    renderers.add(new HopperThroughputHeatmap(chunks, anchors, settings));
    renderers.add(new PlayerImpactHeatmap(chunks, anchors, PlayerImpactHeatmap.DEFAULT_PLAYER_SETTINGS));
    renderers.add(new TickSpikeReplayHeatmap(chunks, anchors, settings, tickSpikeReplay()));
    renderers.add(new IrisPressureHeatmap(chunks, anchors, settings, integrations));
    renderers.add(new AdaptPressureHeatmap(chunks, anchors, settings, integrations));
    renderers.add(new AnimusPressureHeatmap(chunks, anchors, settings, () -> animus));

    renderers.add(new OwnerSharePieRenderer("event-mod-pie-map", RendererMessages.TITLE_MOD_EVENT_SHARE, MapTheme.INFO,
        OwnerSharePieRenderer.Unit.MS_PER_SECOND, HeadlessCatalog::eventShare, RendererMessages.PIE_NO_DATA));
    renderers.add(new OwnerSharePieRenderer("entity-mod-pie-map", RendererMessages.TITLE_MOD_ENTITY_SHARE, MapTheme.OK,
        OwnerSharePieRenderer.Unit.MS_PER_SECOND, HeadlessCatalog::entityShare, RendererMessages.PIE_NO_DATA));
    renderers.add(new OwnerSharePieRenderer("chunk-loader-mod-pie-map", RendererMessages.TITLE_MOD_CHUNK_LOADER_SHARE,
        MapTheme.ACCENT_TEAL, OwnerSharePieRenderer.Unit.CHUNKS, HeadlessCatalog::chunkLoaderShare, RendererMessages.PIE_NO_DATA));
    renderers.add(new OwnerSharePieRenderer("network-mod-pie-map", RendererMessages.TITLE_MOD_NETWORK_SHARE, MapTheme.ACCENT_MAGENTA,
        OwnerSharePieRenderer.Unit.BYTES_PER_SECOND, HeadlessCatalog::networkShare, RendererMessages.PIE_NO_DATA));
    renderers.add(new OwnerImpactPieRenderer(() -> events, online));
    renderers.add(new IrisBiomeSharePieRenderer((MapRenderTarget target) -> biomeCounts(), online));
    renderers.add(new IrisWorldSharePieRenderer(integrations, online));
    renderers.add(new AnimusCostSharePieRenderer(() -> animus, online));
    renderers.add(new OwnerEventImpactListRenderer(anchors, () -> events, () -> 0, () -> 6));
    renderers.add(new AdaptAbilityImpactListRenderer(integrations, anchors, () -> 0));
    renderers.add(new AnimusNetworkListRenderer(() -> animus, anchors));
    renderers.add(new OwnerCostKindRenderer(() -> events));

    for (Sampler sampler : SAMPLERS) {
      renderers.add(SamplerRenderer.of(sampler));
    }

    MapRendererRegistry registry = new MapRendererRegistry();
    for (ReactRenderer renderer : renderers) {
      registry.register(renderer);
    }
    return registry;
  }

  static void unbind() {
    Graph.bindLatest(null);
    for (Sampler sampler : SAMPLERS) {
      SamplerRenderer.forget(sampler);
    }
  }

  private static Sampler sampler(String id) {
    Double value = SAMPLER_VALUES.get(id);
    return new FixedSampler(id, value == null ? 1D : value);
  }

  private static Map<String, Double> samplerValues() {
    Map<String, Double> values = new LinkedHashMap<>();
    values.put("tick-time", 38.4D);
    values.put("ticks-per-second", 19.62D);
    values.put("memory-used", 6144D);
    values.put("chunks-loaded", 1843D);
    values.put("entities-hostile", 412D);
    return values;
  }

  private static List<Sampler> samplers() {
    List<Sampler> samplers = new ArrayList<>();
    for (Map.Entry<String, Double> entry : samplerValues().entrySet()) {
      samplers.add(new FixedSampler(entry.getKey(), entry.getValue()));
    }
    return samplers;
  }

  private static TickSpikeReplay tickSpikeReplay() {
    TickSpikeReplay replay = new TickSpikeReplay(TickSpikeReplay.DEFAULT_SETTINGS);
    long now = System.currentTimeMillis();
    replay.captureUniform(WORLD, 1, 2, 180D, now);
    replay.captureUniform(WORLD, -2, 3, 95D, now);
    return replay;
  }

  private static OwnerCostModel costModel() {
    long[] nanos = {0L};
    OwnerCostModel model = new OwnerCostModel(new FixedCostProbe(), () -> COST_CLOCK_MS, () -> nanos[0]);
    model.start();
    nanos[0] = 5_000_000_000L;
    model.collect();
    return model;
  }

  private static AnimusMetrics.Snapshot animusSnapshot() {
    List<AnimusMetrics.Entry> costs = List.of(
        new AnimusMetrics.Entry("navigation", "Navigation", 4.25D),
        new AnimusMetrics.Entry("combat", "Combat", 2.75D),
        new AnimusMetrics.Entry("presentation", "Presentation", 1.5D));
    List<AnimusMetrics.Entry> packets = List.of(
        new AnimusMetrics.Entry("move", "Move", 1200D),
        new AnimusMetrics.Entry("metadata", "Metadata", 800D),
        new AnimusMetrics.Entry("spawn", "Spawn", 300D));
    return new AnimusMetrics.Snapshot(true, costs, packets, 2048D, 120D, 900D, 70D);
  }

  private static Map<String, Long> eventShare() {
    return ordered("create", 42_500L, "ae2", 12_000L, "mekanism", 6_250L, "lithium", 900L);
  }

  private static Map<String, Long> entityShare() {
    return ordered("minecraft", 61_000L, "create", 18_500L, "alexsmobs", 7_750L);
  }

  private static Map<String, Long> chunkLoaderShare() {
    return ordered("ftbchunks", 144L, "create", 36L, "mekanism", 9L);
  }

  private static Map<String, Long> networkShare() {
    return ordered("minecraft", 182_000L, "create", 48_000L, "jei", 12_400L);
  }

  private static Map<String, Long> biomeCounts() {
    return ordered("plains", 412L, "dark_forest", 233L, "badlands", 118L, "frozen_peaks", 64L);
  }

  private static Map<String, Long> ordered(Object... pairs) {
    Map<String, Long> values = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      values.put((String) pairs[i], (Long) pairs[i + 1]);
    }
    return values;
  }

  private static IntegrationMetricSample availableSample(String key, double value) {
    return IntegrationMetricSample.available(IntegrationMetricSchema.descriptor(key), value, SAMPLED_AT);
  }

  private static double value(String key) {
    return switch (IntegrationMetricSchema.descriptor(key).type()) {
      case INTEGER, LONG -> Math.floorMod(key.hashCode(), 900) + 3;
      default -> (Math.floorMod(key.hashCode(), 400) / 7D) + 0.25D;
    };
  }

  private static Map<String, IntegrationMetricSample> adaptSamples() {
    Map<String, IntegrationMetricSample> samples = new LinkedHashMap<>();
    samples.put(IntegrationMetricSchema.ADAPT_ABILITY_CHECK_OPS, availableSample(IntegrationMetricSchema.ADAPT_ABILITY_CHECK_OPS, 420D));
    double[][] abilities = {{12, 3.5, 40, 0.25}, {80, 1.25, 90, 0.5}, {4, 0.75, 4, 0.01}};
    String[] ids = {"pickaxe-veinminer", "agility_wall_jump", "tamingHealthBoost"};
    for (int i = 0; i < ids.length; i++) {
      for (String key : IntegrationMetricSchema.adaptAbilityDetailKeys(ids[i])) {
        double value = switch (IntegrationMetricSchema.adaptAbilitySignal(key)) {
          case IntegrationMetricSchema.ADAPT_ABILITY_DETAIL_EXECUTION_OPS -> abilities[i][0];
          case IntegrationMetricSchema.ADAPT_ABILITY_DETAIL_EXECUTION_TIMING_MS -> abilities[i][1];
          case IntegrationMetricSchema.ADAPT_ABILITY_DETAIL_GUARD_CHECKS -> abilities[i][2];
          default -> abilities[i][3];
        };
        samples.put(key, availableSample(key, value));
      }
    }
    return samples;
  }

  private static IntegrationMetricGroup irisWorld(String scope, String label, double loadedChunks) {
    Map<String, IntegrationMetricSample> samples = new LinkedHashMap<>();
    for (String key : RendererIrisWorldMetrics.dashboardMetricKeys()) {
      samples.put(key, availableSample(key, value(key)));
    }
    samples.put(IntegrationMetricSchema.IRIS_LOADED_CHUNKS, availableSample(IntegrationMetricSchema.IRIS_LOADED_CHUNKS, loadedChunks));
    return new IntegrationMetricGroup("world", scope, label, Map.of(), samples);
  }

  private record FixedAnchors(MapAnchorHost.MapAnchor anchor) implements MapAnchorHost {
    @Override
    public Optional<MapAnchor> anchor(MapRenderTarget target) {
      return Optional.ofNullable(anchor);
    }

    @Override
    public boolean frameAnchored(MapRenderTarget target) {
      return anchor != null && anchor.frameAnchored();
    }
  }

  private static final class FixedChunks implements ChunkHeatmapHost {
    private static final List<LoadedChunkCoordinate> LOADED = loaded();

    private static List<LoadedChunkCoordinate> loaded() {
      List<LoadedChunkCoordinate> loaded = new ArrayList<>();
      for (int x = -4; x <= 5; x++) {
        for (int z = -3; z <= 6; z++) {
          if (Math.floorMod((x * 7) + (z * 3), 5) != 0) {
            loaded.add(new LoadedChunkCoordinate(x, z));
          }
        }
      }
      return List.copyOf(loaded);
    }

    @Override
    public Optional<HeatmapWorldRef> heatmapWorld(UUID worldId) {
      return WORLD.equals(worldId)
          ? Optional.of(new HeatmapWorldRef(WORLD, WORLD_KEY, "world", 0, 0, 0D, 0D, 60_000_000D))
          : Optional.empty();
    }

    @Override
    public List<LoadedChunkCoordinate> loadedChunks(UUID worldId, int minChunkX, int maxChunkX, int minChunkZ, int maxChunkZ) {
      return LOADED;
    }

    @Override
    public double chunkSample(String worldKey, int chunkX, int chunkZ, String samplerId) {
      int salt = Math.floorMod(samplerId.hashCode(), 7) + 1;
      if (Math.floorMod(chunkX + chunkZ + salt, 5) == 0) {
        return 0D;
      }
      return ((Math.abs(chunkX) * 3D) + (Math.abs(chunkZ) * 2D) + 1D) * salt * 0.75D;
    }

    @Override
    public double chunkTotalScore(String worldKey, int chunkX, int chunkZ) {
      return (Math.abs(chunkX) * 1.5D) + (Math.abs(chunkZ) + 0.25D);
    }

    @Override
    public List<PlayerPosition> playersInColumn(UUID worldId, double x, double z, double radiusBlocks) {
      return List.of(
          new PlayerPosition(VIEWER, "alice", 20D, 36D, 0.2D, false, false),
          new PlayerPosition(UUID.fromString("00000000-0000-0000-0000-0000000000bb"), "bob", -30D, 10D, 1.4D, true, false),
          new PlayerPosition(UUID.fromString("00000000-0000-0000-0000-0000000000cc"), "carol", 70D, 60D, 0D, false, true));
    }
  }

  private static final class FixedIntegrations implements IntegrationMetricsHost {
    @Override
    public boolean available() {
      return true;
    }

    @Override
    public Status status(String integrationId) {
      return new Status("HEALTHY", "");
    }

    @Override
    public IntegrationMetricSample sample(String integrationId, String key) {
      if ("adapt".equals(integrationId)) {
        IntegrationMetricSample detail = adaptSamples().get(key);
        if (detail != null) {
          return detail;
        }
      }
      return availableSample(key, value(key));
    }

    @Override
    public Map<String, IntegrationMetricSample> samples(String integrationId) {
      return "adapt".equals(integrationId) ? adaptSamples() : Map.of();
    }

    @Override
    public IntegrationMetricGroup group(String integrationId, String scopeKind, String scopeId) {
      return "iris".equals(integrationId) && "world".equals(scopeKind) ? irisWorld(scopeId, "Iris Overworld", 1220D) : null;
    }

    @Override
    public List<IntegrationMetricGroup> groups(String integrationId, String scopeKind) {
      if (!"iris".equals(integrationId) || !"world".equals(scopeKind)) {
        return List.of();
      }
      return List.of(
          irisWorld(WORLD_KEY, "iris_overworld", 1220D),
          irisWorld("minecraft:the_nether", "iris_nether", 357D),
          irisWorld("minecraft:the_end", "iris_end", 96D));
    }

    @Override
    public String worldScope(MapRenderTarget target) {
      return WORLD_KEY;
    }
  }

  private static final class FixedCostProbe implements OwnerCostProbe {
    private boolean active;

    @Override
    public boolean available() {
      return true;
    }

    @Override
    public String unavailableReason() {
      return "";
    }

    @Override
    public void setActive(boolean active) {
      this.active = active;
    }

    @Override
    public boolean active() {
      return active;
    }

    @Override
    public void drain(OwnerCostConsumer consumer) {
      consumer.accept("create", "Create", "entity", 92_000_000L, 4_200L, 0L);
      consumer.accept("create", "Create", "block_entity", 61_000_000L, 9_800L, 0L);
      consumer.accept("create", "Create", "event", 14_000_000L, 1_200L, 0L);
      consumer.accept("ae2", "Applied Energistics 2", "block_entity", 48_000_000L, 3_100L, 0L);
      consumer.accept("ae2", "Applied Energistics 2", "event", 6_500_000L, 640L, 0L);
      consumer.accept("mekanism", "Mekanism", "block_entity", 22_000_000L, 2_050L, 0L);
      consumer.accept("iris", "Iris", "worldgen", 37_000_000L, 0L, 180L);
      consumer.accept("lithium", "Lithium", "entity", 3_400_000L, 410L, 0L);
    }
  }

  private record FixedEvents(OwnerCostModel costModel) implements EventMeasurement {
    @Override
    public boolean isMeasuring() {
      return true;
    }

    @Override
    public long getWindowPublishedAtMs() {
      return 1L;
    }

    @Override
    public double getWindowSeconds() {
      return 5D;
    }

    @Override
    public void markSamplerActivity() {
    }

    @Override
    public double getEventTimeMsPerSecond() {
      return 12.6D;
    }

    @Override
    public int getListenerCount() {
      return 184;
    }

    @Override
    public double getCallsPerTick() {
      return 31.5D;
    }

    @Override
    public Map<String, Double> snapshotPluginEventTimeMS() {
      Map<String, Double> time = new HashMap<>();
      time.put("WorldEdit", 42.5D);
      time.put("essentials_x", 12D);
      time.put("Iris", 3.25D);
      time.put("tiny-plugin", 0.5D);
      return time;
    }

    @Override
    public Map<String, Integer> snapshotPluginEventCalls() {
      Map<String, Integer> calls = new HashMap<>();
      calls.put("WorldEdit", 1200);
      calls.put("essentials_x", 300);
      calls.put("Iris", 75);
      calls.put("tiny-plugin", 9);
      return calls;
    }

    @Override
    public OwnerCostModel ownerCostModel() {
      return costModel;
    }
  }

  private record FixedSampler(String id, double value) implements Sampler {
    @Override
    public String getId() {
      return id;
    }

    @Override
    public double sample() {
      return value;
    }

    @Override
    public String formattedValue(double t) {
      return String.format(Locale.ROOT, "%.1f", t);
    }

    @Override
    public String formattedSuffix(double t) {
      return "";
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
    }
  }
}
