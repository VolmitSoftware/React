package art.arcane.react.fabric.client;

import art.arcane.react.client.ClientTransport;
import art.arcane.react.mod.network.ReactUiPayload;
import art.arcane.react.mod.network.UiClientInbound;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;

/** The client half of {@code react:ui} on Fabric; Fabric announces the channel to Fabric and Bukkit servers alike. */
public final class FabricClientChannel implements ClientTransport {
    private FabricClientChannel() {
    }

    public static FabricClientChannel register() {
        ClientPlayNetworking.registerGlobalReceiver(ReactUiPayload.ID, (Minecraft minecraft, ClientPacketListener handler,
                FriendlyByteBuf buffer, PacketSender sender) -> UiClientInbound.accept(ReactUiPayload.readClientbound(buffer).data()));
        return new FabricClientChannel();
    }

    @Override
    public boolean open() {
        return Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(ReactUiPayload.ID);
    }

    @Override
    public void send(byte[] payload) {
        ClientPlayNetworking.send(ReactUiPayload.ID, new ReactUiPayload(payload).buffer());
    }
}
