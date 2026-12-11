package art.arcane.react.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/** Sounds React plays itself. A block's sounds come from its state's sound type. */
final class VanillaSounds {
    private VanillaSounds() {
    }

    static void playBreak(ServerLevel level, double x, double y, double z, BlockState state) {
        SoundType sound = state.getSoundType();
        level.playSound(null, x, y, z, sound.getBreakSound(), SoundSource.MASTER, 1F, 1F);
    }

    static void playPlace(ServerLevel level, BlockPos block, BlockState state) {
        SoundType sound = state.getSoundType();
        level.playSound(null, block.getX(), block.getY(), block.getZ(), sound.getPlaceSound(), SoundSource.MASTER, 1F, 1F);
    }

    static Holder<SoundEvent> bookPageTurn() {
        return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.BOOK_PAGE_TURN);
    }
}
