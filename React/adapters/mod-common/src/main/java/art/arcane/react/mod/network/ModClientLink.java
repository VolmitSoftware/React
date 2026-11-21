package art.arcane.react.mod.network;

import art.arcane.react.client.link.ClientInbound;
import art.arcane.react.client.link.ClientLink;
import art.arcane.react.client.link.ClientLinks;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The {@code react:ui} transport on mod servers, integrated ones included. The loader supplies its {@link UiChannel} at
 * mod construction and reports joins, channel registrations, payloads and quits; this class forwards them to
 * {@link ClientLinks#inbound()}.
 */
public final class ModClientLink implements ClientLink {
    public static final ModClientLink LINK = new ModClientLink();

    private static final Map<UUID, ServerPlayer> PLAYERS = new ConcurrentHashMap<>();
    private static final Set<UUID> ANNOUNCED = ConcurrentHashMap.newKeySet();
    private static volatile UiChannel channel = UiChannel.NONE;

    private ModClientLink() {
    }

    /** Called once by the loader entry point with its payload registration. */
    public static void channel(UiChannel loaderChannel) {
        channel = Objects.requireNonNull(loaderChannel, "loaderChannel");
    }

    /** Binds the transport; called when the React runtime starts. */
    public void start() {
        ClientLinks.link(this);
    }

    /** Unbinds the transport and forgets every connection; called when the React runtime stops. */
    public void stop() {
        if (ClientLinks.link() == this) {
            ClientLinks.link(ClientLink.NONE);
        }
        PLAYERS.clear();
        ANNOUNCED.clear();
    }

    /** The player entered play; reports the channel when the client already announced it. */
    public static void joined(ServerPlayer player) {
        PLAYERS.put(player.getUUID(), player);
        if (channel.open(player)) {
            announce(player);
        }
    }

    /** The player's client registered {@code react:ui} after joining. */
    public static void registered(ServerPlayer player) {
        PLAYERS.put(player.getUUID(), player);
        announce(player);
    }

    public static void left(ServerPlayer player) {
        if (PLAYERS.remove(player.getUUID(), player)) {
            ANNOUNCED.remove(player.getUUID());
            inbound().left(player.getUUID());
        }
    }

    /** Reports the channel once per connection; the join and the registration can both see it. */
    private static void announce(ServerPlayer player) {
        if (ANNOUNCED.add(player.getUUID())) {
            inbound().registered(player.getUUID());
        }
    }

    /** One serverbound payload from {@code player}; any thread. */
    public static void receive(ServerPlayer player, byte[] payload) {
        inbound().received(player.getUUID(), payload);
    }

    @Override
    public boolean open(UUID playerId) {
        ServerPlayer player = player(playerId);
        return player != null && channel.open(player);
    }

    @Override
    public void send(UUID playerId, byte[] payload) {
        ServerPlayer player = player(playerId);
        if (player != null) {
            channel.send(player, payload);
        }
    }

    private static ClientInbound inbound() {
        return ClientLinks.inbound();
    }

    private static ServerPlayer player(UUID playerId) {
        ServerPlayer player = PLAYERS.get(playerId);
        return player == null || player.hasDisconnected() ? null : player;
    }
}
