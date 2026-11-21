package art.arcane.react.fabric;

import art.arcane.react.mod.network.ModClientLink;
import art.arcane.react.mod.network.ReactUiPayload;
import art.arcane.react.mod.network.UiChannel;
import net.fabricmc.fabric.api.networking.v1.ClientboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Registers {@code react:ui} with Fabric networking. Fabric payloads are optional: peers without React never see one. */
final class FabricUiChannel implements UiChannel {
    private FabricUiChannel() {
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ReactUiPayload.TYPE, ReactUiPayload.CLIENTBOUND_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ReactUiPayload.TYPE, ReactUiPayload.SERVERBOUND_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReactUiPayload.TYPE,
                (ReactUiPayload payload, ServerPlayNetworking.Context context) -> ModClientLink.receive(context.player(), payload.data()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ModClientLink.joined(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ModClientLink.left(handler.player));
        ClientboundPlayChannelEvents.REGISTER.register((handler, sender, server, channels) -> {
            if (channels.contains(ReactUiPayload.ID)) {
                ModClientLink.registered(handler.player);
            }
        });
        ModClientLink.channel(new FabricUiChannel());
    }

    @Override
    public boolean open(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, ReactUiPayload.TYPE);
    }

    @Override
    public void send(ServerPlayer player, byte[] payload) {
        ServerPlayNetworking.send(player, new ReactUiPayload(payload));
    }
}
