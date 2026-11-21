package art.arcane.react.fabric;

import art.arcane.react.mod.network.ModClientLink;
import art.arcane.react.mod.network.ReactUiPayload;
import art.arcane.react.mod.network.UiChannel;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.S2CPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import java.util.List;

/** Registers {@code react:ui} with Fabric networking. Fabric payloads are optional: peers without it never see one. */
final class FabricUiChannel implements UiChannel {
    private FabricUiChannel() {
    }

    static void register() {
        PayloadTypeRegistry.playS2C().register(ReactUiPayload.TYPE, ReactUiPayload.CLIENTBOUND_CODEC);
        PayloadTypeRegistry.playC2S().register(ReactUiPayload.TYPE, ReactUiPayload.SERVERBOUND_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReactUiPayload.TYPE,
                (ReactUiPayload payload, ServerPlayNetworking.Context context) -> ModClientLink.receive(context.player(), payload.data()));
        ModClientLink.channel(new FabricUiChannel());
        ServerPlayConnectionEvents.JOIN.register((ServerGamePacketListenerImpl handler, PacketSender sender, MinecraftServer server) ->
                ModClientLink.joined(handler.player));
        S2CPlayChannelEvents.REGISTER.register((ServerGamePacketListenerImpl handler, PacketSender sender, MinecraftServer server,
                List<ResourceLocation> channels) -> {
            if (channels.contains(ReactUiPayload.ID)) {
                ModClientLink.registered(handler.player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((ServerGamePacketListenerImpl handler, MinecraftServer server) ->
                ModClientLink.left(handler.player));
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
