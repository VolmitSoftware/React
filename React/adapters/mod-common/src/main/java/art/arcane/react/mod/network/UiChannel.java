package art.arcane.react.mod.network;

import net.minecraft.server.level.ServerPlayer;

/** The loader's server half of the optional {@code react:ui} payload. */
public interface UiChannel {
    UiChannel NONE = new UiChannel() {
        @Override
        public boolean open(ServerPlayer player) {
            return false;
        }

        @Override
        public void send(ServerPlayer player, byte[] payload) {
        }
    };

    /** True when the player's client registered {@code react:ui}. */
    boolean open(ServerPlayer player);

    /** Queues one payload on the player's connection, in order with the packets queued around it. */
    void send(ServerPlayer player, byte[] payload);
}
