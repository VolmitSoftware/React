package art.arcane.react.neoforge;

import art.arcane.react.mod.network.ModClientLink;
import art.arcane.react.mod.network.ReactUiPayload;
import art.arcane.react.mod.network.UiChannel;
import art.arcane.react.mod.network.UiClientInbound;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers {@code react:ui} as an optional NeoForge payload, so vanilla peers and peers without React connect untouched. */
final class NeoForgeUiChannel implements UiChannel {
    private NeoForgeUiChannel() {
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playBidirectional(ReactUiPayload.TYPE, ReactUiPayload.CLIENTBOUND_CODEC, NeoForgeUiChannel::receive);
    }

    static void install() {
        ModClientLink.channel(new NeoForgeUiChannel());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ModClientLink.joined(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ModClientLink.left(player);
            }
        });
    }

    @Override
    public boolean open(ServerPlayer player) {
        return player.connection.hasChannel(ReactUiPayload.TYPE);
    }

    @Override
    public void send(ServerPlayer player, byte[] payload) {
        PacketDistributor.sendToPlayer(player, new ReactUiPayload(payload));
    }

    private static void receive(ReactUiPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            ModClientLink.receive(player, payload.data());
            return;
        }
        UiClientInbound.accept(payload.data());
    }
}
