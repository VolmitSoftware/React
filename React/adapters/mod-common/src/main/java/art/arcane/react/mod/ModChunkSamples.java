package art.arcane.react.mod;

import art.arcane.react.api.sampler.Sampler;
import art.arcane.react.content.sampler.SamplerEntities;
import art.arcane.react.model.ChunkCostTally;
import art.arcane.react.model.SampledChunk;
import art.arcane.react.platform.HopperHost;
import art.arcane.react.platform.RuntimeStatsHost;
import com.google.common.util.concurrent.AtomicDouble;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Sampler values attributed to chunks, keyed by dimension id. Once a second, like the Bukkit observer, the chunks are
 * scored into the chunk cost shares, counters halve and chunks with nothing left are dropped.
 */
final class ModChunkSamples {
    private static final long DECAY_INTERVAL_MS = 1_000L;
    static final long ENTITY_COUNT_FRESH_MS = 1_000L;
    static final long ENTITY_COUNT_KEEP_MS = 10_000L;
    private final Map<String, Map<Long, SampledChunk>> worlds = new ConcurrentHashMap<>();
    private final AtomicLong nextDecayMs = new AtomicLong();
    private volatile long entityCountsMs;
    private volatile RuntimeStatsHost.CostShares costShares = ChunkCostTally.EMPTY;

    AtomicDouble counter(Object subject, Sampler sampler) {
        decayIfDue(System.currentTimeMillis());
        SampledChunk chunk = chunkOf(subject);
        if (chunk == null) {
            return new AtomicDouble();
        }
        return sampler.isChunkGauge() ? chunk.gauge(sampler.getId()) : chunk.get(sampler.getId());
    }

    Optional<Double> sample(Object subject, Sampler sampler) {
        if (!(subject instanceof LevelChunk chunk) || !(chunk.getLevel() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        ChunkPos pos = chunk.getPos();
        return chunk(ModReactWorld.nameOf(level), VanillaApi.chunkX(pos), VanillaApi.chunkZ(pos))
                .flatMap((SampledChunk sampled) -> sampled.optional(sampler.getId()))
                .map(AtomicDouble::get);
    }

    Optional<SampledChunk> chunk(String worldKey, int chunkX, int chunkZ) {
        Map<Long, SampledChunk> chunks = worldKey == null ? null : worlds.get(worldKey);
        return chunks == null ? Optional.empty() : Optional.ofNullable(chunks.get(VanillaApi.pack(chunkX, chunkZ)));
    }

    List<SampledChunk> chunks() {
        List<SampledChunk> all = new ArrayList<>();
        for (Map<Long, SampledChunk> world : worlds.values()) {
            all.addAll(world.values());
        }
        return all;
    }

    double value(String worldKey, int chunkX, int chunkZ, String samplerId) {
        return chunk(worldKey, chunkX, chunkZ)
                .flatMap((SampledChunk sampled) -> sampled.optional(samplerId))
                .map(AtomicDouble::get)
                .orElse(0D);
    }

    List<HopperHost.SampledChunkRate> rates(String samplerId) {
        List<HopperHost.SampledChunkRate> rates = new ArrayList<>();
        for (Map.Entry<String, Map<Long, SampledChunk>> world : worlds.entrySet()) {
            for (SampledChunk chunk : world.getValue().values()) {
                double rate = chunk.optional(samplerId).map(AtomicDouble::get).orElse(0D);
                rates.add(new HopperHost.SampledChunkRate(world.getKey(), chunk.getChunkX(), chunk.getChunkZ(), rate));
            }
        }
        return rates;
    }

    /** Replaces a gauge for every chunk of one world; chunks missing from {@code values} lose it. */
    void replaceGauge(ServerLevel level, String samplerId, Map<Long, Integer> values) {
        String worldKey = ModReactWorld.nameOf(level);
        Map<Long, SampledChunk> chunks = worlds.computeIfAbsent(worldKey, (String ignored) -> new ConcurrentHashMap<>());
        for (Map.Entry<Long, SampledChunk> entry : chunks.entrySet()) {
            if (!values.containsKey(entry.getKey())) {
                entry.getValue().getValues().remove(samplerId);
            }
        }
        for (Map.Entry<Long, Integer> entry : values.entrySet()) {
            long key = entry.getKey();
            chunks.computeIfAbsent(key, (Long ignored) -> new SampledChunk(ModReactWorld.idOf(level), worldKey,
                    ChunkPos.getX(key), ChunkPos.getZ(key))).gauge(samplerId).set(entry.getValue());
        }
    }

    void decayIfDue(long nowMs) {
        long due = nextDecayMs.get();
        if (nowMs < due || !nextDecayMs.compareAndSet(due, nowMs + DECAY_INTERVAL_MS)) {
            return;
        }
        long counted = entityCountsMs;
        if (counted != 0L && entityCountsExpired(counted, nowMs)) {
            entityCountsMs = 0L;
            for (Map<Long, SampledChunk> chunks : worlds.values()) {
                for (SampledChunk chunk : chunks.values()) {
                    chunk.getValues().remove(SamplerEntities.ID);
                }
            }
        }
        costShares = ChunkCostTally.captureAndDecay(worlds.values());
    }

    /**
     * Server thread. Counts every entity of the level into its chunk's entity gauge, the per-chunk count Bukkit's
     * observer keeps all the time.
     */
    void countEntities(ServerLevel level, long nowMs) {
        Map<Long, Integer> entities = new HashMap<>();
        for (Entity entity : level.getAllEntities()) {
            entities.merge(VanillaApi.pack(entity.chunkPosition()), 1, Integer::sum);
        }
        replaceGauge(level, SamplerEntities.ID, entities);
        entityCountsMs = nowMs;
    }

    boolean entityCountsFresh(long nowMs) {
        return entityCountsFresh(entityCountsMs, nowMs);
    }

    static boolean entityCountsFresh(long countedMs, long nowMs) {
        return countedMs != 0L && nowMs - countedMs >= 0L && nowMs - countedMs < ENTITY_COUNT_FRESH_MS;
    }

    /** Counts nobody refreshed for a while are dropped, so they cannot linger in chunk scores. */
    static boolean entityCountsExpired(long countedMs, long nowMs) {
        return nowMs - countedMs > ENTITY_COUNT_KEEP_MS;
    }

    /** The chunk with the highest current total score, as the Bukkit observer's worst chunk. */
    Optional<SampledChunk> worst() {
        SampledChunk worst = null;
        double worstScore = 0D;
        for (Map<Long, SampledChunk> chunks : worlds.values()) {
            for (SampledChunk chunk : chunks.values()) {
                double score = chunk.totalScore();
                if (score > worstScore) {
                    worst = chunk;
                    worstScore = score;
                }
            }
        }
        return Optional.ofNullable(worst);
    }

    RuntimeStatsHost.CostShares costShares() {
        return costShares;
    }

    private SampledChunk chunkOf(Object subject) {
        ServerLevel level;
        int chunkX;
        int chunkZ;
        if (subject instanceof ModBlockRef block) {
            level = block.level();
            chunkX = block.pos().getX() >> 4;
            chunkZ = block.pos().getZ() >> 4;
        } else if (subject instanceof LevelChunk chunk && chunk.getLevel() instanceof ServerLevel chunkLevel) {
            level = chunkLevel;
            chunkX = VanillaApi.chunkX(chunk.getPos());
            chunkZ = VanillaApi.chunkZ(chunk.getPos());
        } else {
            return null;
        }
        String worldKey = ModReactWorld.nameOf(level);
        Map<Long, SampledChunk> chunks = worlds.get(worldKey);
        if (chunks == null) {
            chunks = worlds.computeIfAbsent(worldKey, (String ignored) -> new ConcurrentHashMap<>());
        }
        Long key = VanillaApi.pack(chunkX, chunkZ);
        SampledChunk chunk = chunks.get(key);
        if (chunk != null) {
            return chunk;
        }
        return chunks.computeIfAbsent(key,
                (Long ignored) -> new SampledChunk(ModReactWorld.idOf(level), worldKey, chunkX, chunkZ));
    }
}
