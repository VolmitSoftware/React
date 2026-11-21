package art.arcane.react.neoforge.client;

import art.arcane.react.client.ClientTransport;
import art.arcane.react.mod.network.ReactUiPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The client half of {@code react:ui} on NeoForge, which announces optional payloads to NeoForge and Bukkit servers. */
public final class NeoForgeClientChannel implements ClientTransport {
    @Override
    public boolean open() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(ReactUiPayload.TYPE);
    }

    @Override
    public void send(byte[] payload) {
        ClientPacketDistributor.sendToServer(new ReactUiPayload(payload));
    }
}
