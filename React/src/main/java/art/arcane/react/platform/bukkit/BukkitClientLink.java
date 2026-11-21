package art.arcane.react.platform.bukkit;

import art.arcane.react.client.link.ClientInbound;
import art.arcane.react.client.link.ClientLink;
import art.arcane.react.client.link.ClientLinks;
import art.arcane.react.client.protocol.ClientProtocol;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.util.UUID;

/**
 * {@code react:ui} over Bukkit plugin messages. Clients register the channel on join (and again through a proxy on
 * every server switch); inbound payloads arrive on the server thread and are handed to {@link ClientLinks#inbound()}
 * at once.
 */
public final class BukkitClientLink implements ClientLink, PluginMessageListener, Listener {
  private final Plugin plugin;
  private volatile boolean open;

  public BukkitClientLink(Plugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, ClientProtocol.CHANNEL);
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, ClientProtocol.CHANNEL, this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    ClientLinks.link(this);
    open = true;
    for (Player player : Bukkit.getOnlinePlayers()) {
      if (player.getListeningPluginChannels().contains(ClientProtocol.CHANNEL)) {
        ClientLinks.inbound().registered(player.getUniqueId());
      }
    }
  }

  public void stop() {
    open = false;
    if (ClientLinks.link() == this) {
      ClientLinks.link(ClientLink.NONE);
    }
    HandlerList.unregisterAll(this);
    Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, ClientProtocol.CHANNEL, this);
    Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin, ClientProtocol.CHANNEL);
  }

  @Override
  public boolean open(UUID playerId) {
    if (!open) {
      return false;
    }
    Player player = Bukkit.getPlayer(playerId);
    return player != null && player.isOnline() && player.getListeningPluginChannels().contains(ClientProtocol.CHANNEL);
  }

  @Override
  public void send(UUID playerId, byte[] payload) {
    Player player = Bukkit.getPlayer(playerId);
    if (player == null) {
      throw new IllegalStateException("player " + playerId + " is offline");
    }
    player.sendPluginMessage(plugin, ClientProtocol.CHANNEL, payload);
  }

  @Override
  public void onPluginMessageReceived(String channel, Player player, byte[] message) {
    if (open && ClientProtocol.CHANNEL.equals(channel)) {
      ClientLinks.inbound().received(player.getUniqueId(), message);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void on(PlayerRegisterChannelEvent event) {
    if (ClientProtocol.CHANNEL.equals(event.getChannel())) {
      ClientLinks.inbound().registered(event.getPlayer().getUniqueId());
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void on(PlayerUnregisterChannelEvent event) {
    if (ClientProtocol.CHANNEL.equals(event.getChannel())) {
      ClientInbound inbound = ClientLinks.inbound();
      inbound.left(event.getPlayer().getUniqueId());
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void on(PlayerQuitEvent event) {
    ClientLinks.inbound().left(event.getPlayer().getUniqueId());
  }
}
