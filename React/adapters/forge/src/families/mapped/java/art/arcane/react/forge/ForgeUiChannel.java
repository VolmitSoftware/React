package art.arcane.react.forge;

import art.arcane.react.mod.network.ModClientLink;
import art.arcane.react.mod.network.ReactUiPayload;
import art.arcane.react.mod.network.UiChannel;
import art.arcane.react.mod.network.UiClientInbound;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;

/** Registers {@code react:ui} as an optional Forge payload channel, so either side may lack it. */
public final class ForgeUiChannel implements UiChannel {
    private static volatile ForgeUiChannel registered;

    private final Channel<CustomPacketPayload> channel;

    private ForgeUiChannel(Channel<CustomPacketPayload> channel) {
        this.channel = channel;
    }

    /** Builds the channel and hands its server half to {@link ModClientLink}. */
    static void register() {
        Channel<CustomPacketPayload> channel = ChannelBuilder.named(ReactUiPayload.ID).optional().payloadChannel().play()
                .bidirectional().add(ReactUiPayload.TYPE, ReactUiPayload.CLIENTBOUND_CODEC.cast(), ForgeUiChannel::receive)
                .build();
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
        ForgeUiChannel current = registered;
        if (current != null) {
            current.channel.send(new ReactUiPayload(payload), connection);
        }
    }

    @Override
    public boolean open(ServerPlayer player) {
        return channel.isRemotePresent(player.connection.getConnection());
    }

    @Override
    public void send(ServerPlayer player, byte[] payload) {
        channel.send(new ReactUiPayload(payload), player.connection.getConnection());
    }

    private static void receive(ReactUiPayload payload, CustomPayloadEvent.Context context) {
        context.setPacketHandled(true);
        if (context.isClientSide()) {
            UiClientInbound.accept(payload.data());
            return;
        }
        ServerPlayer sender = context.getSender();
        if (sender != null) {
            ModClientLink.receive(sender, payload.data());
        }
    }
}
