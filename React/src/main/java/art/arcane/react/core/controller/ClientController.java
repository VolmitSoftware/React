package art.arcane.react.core.controller;

import art.arcane.react.React;
import art.arcane.react.api.monitor.configuration.MonitorConfiguration;
import art.arcane.react.client.server.ClientUiService;
import art.arcane.react.client.server.PlatformClientHost;
import art.arcane.react.model.ReactPlayer;
import art.arcane.react.platform.bukkit.BukkitClientLink;
import art.arcane.react.util.plugin.IController;

import java.util.UUID;

/** The React client mod on Bukkit: the {@code react:ui} plugin channel and the client service behind it. */
public class ClientController implements IController {
  private transient BukkitClientLink link;
  private transient ClientUiService service;

  @Override
  public String getId() {
    return "client";
  }

  @Override
  public String getName() {
    return "Client";
  }

  @Override
  public void loadConfiguration() {
  }

  @Override
  public void start() {
  }

  @Override
  public void postStart() {
    WebController web = React.controller(WebController.class);
    if (web == null) {
      return;
    }
    service = new ClientUiService(new PlatformClientHost(web, ClientController::monitor, React.instance.getDescription().getVersion()));
    service.start();
    link = new BukkitClientLink(React.instance);
    link.start();
  }

  @Override
  public void stop() {
    if (service != null) {
      service.stop();
      service = null;
    }
    if (link != null) {
      link.stop();
      link = null;
    }
  }

  private static MonitorConfiguration monitor(UUID playerId) {
    PlayerController players = React.controller(PlayerController.class);
    ReactPlayer player = players == null ? null : players.getPlayers().get(playerId);
    return player == null ? null : player.getSettings().getMonitorConfiguration();
  }
}
