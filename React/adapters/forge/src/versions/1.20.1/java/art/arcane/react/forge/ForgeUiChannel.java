package art.arcane.react.forge;

import art.arcane.react.mod.network.ModClientLink;
import art.arcane.react.mod.network.ReactUiPayload;
import art.arcane.react.mod.network.UiChannel;
import art.arcane.react.mod.network.UiClientInbound;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;

/**
 * Registers {@code react:ui} as a raw event channel that accepts a missing peer. A SimpleChannel would prefix every
 * payload with a discriminator byte that Fabric and Bukkit peers do not expect.
 */
public final class ForgeUiChannel implements UiChannel {
    private static final String PROTOCOL = "1";
    private static volatile ForgeUiChannel registered;

    private final EventNetworkChannel channel;

    private ForgeUiChannel(EventNetworkChannel channel) {
        this.channel = channel;
    }

    /** Builds the channel and hands its server half to {@link ModClientLink}. */
    static void register() {
        EventNetworkChannel channel = NetworkRegistry.newEventChannel(ReactUiPayload.ID, () -> PROTOCOL,
                NetworkRegistry.acceptMissingOr(PROTOCOL), NetworkRegistry.acceptMissingOr(PROTOCOL));
        channel.addListener(ForgeUiChannel::receive);
        registered = new ForgeUiChannel(channel);
        ModClientLink.channel(registered);
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ModClientLink.joined(player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ModClientLink.left(player);
            }
        });
    }

    /** Client side: true when the server on {@code connection} listens on {@code react:ui}. */
    public static boolean remotePresent(Connection connection) {
        ForgeUiChannel current = registered;
        return current != null && current.channel.isRemotePresent(connection);
    }

    /** Client side: sends one payload to the server on {@code connection}. */
    public static void sendToServer(Connection connection, byte[] payload) {
        connection.send(new ServerboundCustomPayloadPacket(ReactUiPayload.ID, new ReactUiPayload(payload).buffer()));
    }

    @Override
    public boolean open(ServerPlayer player) {
        return channel.isRemotePresent(player.connection.connection);
    }

    @Override
    public void send(ServerPlayer player, byte[] payload) {
        player.connection.send(new ClientboundCustomPayloadPacket(ReactUiPayload.ID, new ReactUiPayload(payload).buffer()));
    }

    private static void receive(NetworkEvent event) {
        if (event.getPayload() == null
                || !(event instanceof NetworkEvent.ServerCustomPayloadEvent || event instanceof NetworkEvent.ClientCustomPayloadEvent)
                || event instanceof NetworkEvent.ServerCustomPayloadLoginEvent || event instanceof NetworkEvent.ClientCustomPayloadLoginEvent) {
            return;
        }
        NetworkEvent.Context context = event.getSource().get();
        context.setPacketHandled(true);
        if (context.getDirection().getReceptionSide().isClient()) {
            UiClientInbound.accept(ReactUiPayload.readClientbound(event.getPayload()).data());
            return;
        }
        ServerPlayer sender = context.getSender();
        if (sender != null) {
            ModClientLink.receive(sender, ReactUiPayload.readServerbound(event.getPayload()).data());
        }
    }
}
