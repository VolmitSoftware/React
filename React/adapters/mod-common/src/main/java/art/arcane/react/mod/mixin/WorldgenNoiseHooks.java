package art.arcane.react.mod.mixin;

import art.arcane.react.mod.cost.CostBucket;
import art.arcane.react.mod.cost.WorldgenCost;
import art.arcane.react.mod.cost.WorldgenStep;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.CarverOutput;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.ChunkTerrainBuilder;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The terrain step. Carvers write a carving mask first, then one pass fills noise and applies the surface rules, so
 * surface time is charged to noise.
 */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class WorldgenNoiseHooks {
    @WrapOperation(method = "buildTerrain(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/server/level/WorldGenRegion;Ljava/util/Set;Lnet/minecraft/world/level/levelgen/NoiseSettings;)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/ChunkTerrainBuilder;fillChunk(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;Lnet/minecraft/world/level/chunk/CarvingMask;)V"))
    private void react$timeNoise(ChunkTerrainBuilder builder, ChunkAccess chunk, NoiseChunk noise, CarvingMask mask, Operation<Void> original) {
        if (!WorldgenCost.active()) {
            original.call(builder, chunk, noise, mask);
            return;
        }
        long start = System.nanoTime();
        try {
            original.call(builder, chunk, noise, mask);
        } finally {
            WorldgenCost.step(WorldgenStep.NOISE, start);
        }
    }

    @WrapMethod(method = "generateCarvingMask(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/server/level/WorldGenRegion;Lnet/minecraft/world/level/biome/NoiseBiomeResolver;Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/world/level/levelgen/VerticalAnchor$Context;)Lnet/minecraft/world/level/chunk/CarvingMask;",
            require = 0)
    private CarvingMask react$timeCarverStep(ChunkAccess chunk, Blender blender, RandomState random, WorldGenRegion region, NoiseBiomeResolver biomes,
                                            LevelHeightAccessor height, VerticalAnchor.Context anchors, Operation<CarvingMask> original) {
        if (!WorldgenCost.active()) {
            return original.call(chunk, blender, random, region, biomes, height, anchors);
        }
        long start = System.nanoTime();
        try {
            return original.call(chunk, blender, random, region, biomes, height, anchors);
        } finally {
            WorldgenCost.step(WorldgenStep.CARVERS, start);
        }
    }

    @WrapOperation(method = "generateCarvingMask", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/carver/WorldCarver;carve(Lnet/minecraft/world/level/levelgen/VerticalAnchor$Context;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/CarverOutput;)Z"))
    private boolean react$timeCarver(WorldCarver carver, VerticalAnchor.Context anchors, RandomSource random, ChunkPos chunkPos, ChunkPos sourcePos,
                                    CarverOutput output, Operation<Boolean> original) {
        if (!WorldgenCost.active()) {
            return original.call(carver, anchors, random, chunkPos, sourcePos, output);
        }
        CostBucket bucket = WorldgenCost.bucket(carver);
        long start = WorldgenCost.enter();
        try {
            return original.call(carver, anchors, random, chunkPos, sourcePos, output);
        } finally {
            WorldgenCost.exit(start, bucket);
        }
    }
}
