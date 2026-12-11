package art.arcane.react.mod;

import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Prediction;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

final class VanillaCompat {
    private VanillaCompat() {
    }

    static void dropFromPlayer(ServerPlayer player, ItemStack item) {
        player.drop(item, false, Prediction.SERVER_ONLY);
    }

    static boolean isTrader(EntityType<?> type) {
        return type == EntityTypes.VILLAGER || type == EntityTypes.WANDERING_TRADER;
    }

    // Batch A: ai
    /** Spigot's inactive tick: the entity keeps its age and interpolation but runs none of its own logic. */
    static void inactiveTick(Entity entity) {
        entity.commonTick();
    }

    // Batch A: items
    static void syncVelocity(Entity entity) {
        entity.syncVelocity = true;
    }

    static Packet<?> mergedExplosionPacket(double x, double y, double z, float radius) {
        ParticleOptions particle = radius >= 2.0F ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION;
        return new ClientboundExplodePacket(new Vec3(x, y, z), radius, 0, Optional.of(particle), Optional.of(SoundEvents.GENERIC_EXPLODE),
                WeightedList.<ExplosionParticleInfo>of());
    }
}
