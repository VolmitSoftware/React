package art.arcane.react.fabric.client;

import art.arcane.react.client.ClientTransport;
import art.arcane.react.mod.network.ReactUiPayload;
import art.arcane.react.mod.network.UiClientInbound;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** The client half of {@code react:ui} on Fabric; Fabric announces the channel to Fabric and Bukkit servers alike. */
public final class FabricClientChannel implements ClientTransport {
    private FabricClientChannel() {
    }

    public static FabricClientChannel register() {
        ClientPlayNetworking.registerGlobalReceiver(ReactUiPayload.TYPE,
                (ReactUiPayload payload, ClientPlayNetworking.Context context) -> UiClientInbound.accept(payload.data()));
        return new FabricClientChannel();
    }

    @Override
    public boolean open() {
        return Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(ReactUiPayload.TYPE);
    }

    @Override
    public void send(byte[] payload) {
        ClientPlayNetworking.send(new ReactUiPayload(payload));
    }
}
