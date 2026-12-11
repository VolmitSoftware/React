package art.arcane.react.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

/** Sounds React plays itself. A block's sounds come from the sound set the level resolves for its state. */
final class VanillaSounds {
    private VanillaSounds() {
    }

    static void playBreak(ServerLevel level, double x, double y, double z, BlockState state) {
        state.getSounds(level).breakSound().ifPresent((Holder<SoundEvent> sound) ->
                level.playSound(null, x, y, z, sound, SoundSource.MASTER, 1F, 1F));
    }

    static void playPlace(ServerLevel level, BlockPos block, BlockState state) {
        state.getSounds(level).placeSound().ifPresent((Holder<SoundEvent> sound) ->
                level.playSound(null, block.getX(), block.getY(), block.getZ(), sound, SoundSource.MASTER, 1F, 1F));
    }

    static Holder<SoundEvent> bookPageTurn() {
        return SoundEvents.BOOK_PAGE_TURN;
    }
}
