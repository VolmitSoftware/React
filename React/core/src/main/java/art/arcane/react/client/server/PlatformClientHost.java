package art.arcane.react.client.server;

import art.arcane.react.api.monitor.MonitoringSettings;
import art.arcane.react.api.monitor.configuration.MonitorConfiguration;
import art.arcane.react.api.web.ReactWebServer;
import art.arcane.react.api.web.WebConfiguration;
import art.arcane.react.api.web.dto.IncidentSummaryDto;
import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.link.ApiTunnel;
import art.arcane.react.platform.PlayerHost;
import art.arcane.react.platform.ReactPlatform;
import art.arcane.react.platform.ReactPlatforms;
import art.arcane.react.platform.ReactPlayer;
import art.arcane.react.platform.Subscription;
import art.arcane.react.platform.WebMetricsSource;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** The client host of a running React: its web server, the bound platform and the platform's monitor lookup. */
public final class PlatformClientHost implements ClientServerHost {
  private final ReactWebServer web;
  private final Function<UUID, MonitorConfiguration> monitors;
  private final String reactVersion;

  public PlatformClientHost(ReactWebServer web, Function<UUID, MonitorConfiguration> monitors, String reactVersion) {
    this.web = Objects.requireNonNull(web, "web");
    this.monitors = Objects.requireNonNull(monitors, "monitors");
    this.reactVersion = reactVersion == null ? "" : reactVersion;
  }

  @Override
  public WebConfiguration.Client config() {
    return web.getConfig().getClient();
  }

  @Override
  public String serverName() {
    return web.serverName();
  }

  @Override
  public String platform() {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    return platform == null ? "" : platform.platformName();
  }

  @Override
  public String ownerNoun() {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    return platform == null ? "Plugin" : platform.ownerNounTitle();
  }

  @Override
  public String reactVersion() {
    return reactVersion;
  }

  @Override
  public WebMetricsSource metrics() {
    return web.metricsSource();
  }

  @Override
  public ApiTunnel tunnel() {
    return web.clientTunnel();
  }

  @Override
  public Optional<ReactPlayer> player(UUID playerId) {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    return platform == null ? Optional.empty() : platform.player(playerId);
  }

  @Override
  public MonitorConfiguration monitor(UUID playerId) {
    MonitorConfiguration configuration = monitors.apply(playerId);
    return configuration == null ? MonitoringSettings.active().getMonitorConfiguration() : configuration;
  }

  @Override
  public IncidentSummaryDto incidents() {
    return web.incidentSummary();
  }

  @Override
  public ProfileDtos.State profiler() {
    return web.profiler().state();
  }

  @Override
  public Subscription quits(Consumer<UUID> quit) {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    Optional<PlayerHost> players = platform == null ? Optional.empty() : platform.playerHost();
    return players.map((PlayerHost host) -> host.onQuit((ReactPlayer player) -> quit.accept(player.id())))
        .orElse(Subscription.NONE);
  }
}
