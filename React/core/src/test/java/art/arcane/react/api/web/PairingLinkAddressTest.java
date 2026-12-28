package art.arcane.react.api.web;

import art.arcane.react.api.web.network.NetworkProtocol;
import art.arcane.react.api.web.pairing.PairingLink;
import art.arcane.react.api.web.pairing.WebTokens;
import art.arcane.react.platform.ReactPlayer;
import art.arcane.react.platform.WebHost;
import art.arcane.react.platform.WebMetricsSource;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.UnixDomainSocketAddress;
import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which addresses a pairing link carries. Nothing binds a port and the relay is never dialled. */
class PairingLinkAddressTest {
  private static final String LOOPBACK = "http://127.0.0.1:9696";

  @TempDir
  private File dataFolder;
  private int dials;

  @Test
  void aLinkNamesLoopbackOnlyForSomebodyAtThisComputer() {
    ReactWebServer server = server(new WebConfiguration());

    PairingLink far = link(server, false);
    assertEquals(Optional.empty(), far.directUrl());
    assertEquals(Optional.of(WebConfiguration.DEFAULT_RELAY_URL), far.relayUrl());

    PairingLink near = link(server, true);
    assertEquals(Optional.of(LOOPBACK), near.directUrl());
    assertEquals(Optional.of(WebConfiguration.DEFAULT_RELAY_URL), near.relayUrl());
    assertEquals(2, dials, "every link asks for the relay");
  }

  @Test
  void withoutARelayTheListenerIsTheOnlyWay() {
    WebConfiguration off = new WebConfiguration();
    off.getRelay().setEnabled(false);
    assertEquals(Optional.of(LOOPBACK), link(server(off), false).directUrl());
    assertEquals(Optional.empty(), link(server(off), false).relayUrl());

    WebConfiguration blank = new WebConfiguration();
    blank.getRelay().setUrl("");
    assertEquals(Optional.of(LOOPBACK), link(server(blank), false).directUrl());
    assertEquals(Optional.empty(), link(server(blank), false).relayUrl());
  }

  @Test
  void anAdvertisedAddressIsInEveryLink() {
    WebConfiguration advertised = new WebConfiguration();
    advertised.setAdvertisedUrl("https://react.example.net/direct");

    assertEquals(Optional.of("https://react.example.net/direct"), link(server(advertised), false).directUrl());
    assertEquals(Optional.of("https://react.example.net/direct"), link(server(advertised), true).directUrl());
  }

  @Test
  void theTokenOfTheNetworkDoesNotCallForTheRelay() throws Exception {
    ReactWebServer server = server(new WebConfiguration());
    server.loadAuth();
    WebTokens tokens = server.getTokens();
    WebTokens.Link network = tokens.pair(new WebTokens.Grant(NetworkProtocol.TOKEN_LABEL, WebRole.ADMIN.scopes(), Duration.ofDays(7),
        NetworkProtocol.TOKEN_ISSUER, Optional.empty()));
    assertFalse(tokens.wanted());
    tokens.redeem(network.tokenId(), network.secret(), Optional.empty());
    assertFalse(tokens.wanted());

    link(server, false);
    assertTrue(tokens.wanted());
  }

  @Test
  void onlyALoopbackAddressIsThisComputer() throws Exception {
    assertTrue(ReactPlayer.atLoopback(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 50000)));
    assertTrue(ReactPlayer.atLoopback(new InetSocketAddress(InetAddress.getByName("::1"), 50000)));
    assertFalse(ReactPlayer.atLoopback(new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 5}), 50000)));
    SocketAddress unresolved = InetSocketAddress.createUnresolved("localhost", 50000);
    assertFalse(ReactPlayer.atLoopback(unresolved));
    assertFalse(ReactPlayer.atLoopback(UnixDomainSocketAddress.of("/run/server.sock")));
    assertFalse(ReactPlayer.atLoopback(null));
  }

  private ReactWebServer server(WebConfiguration configuration) {
    ReactWebServer server = new ReactWebServer(new MinimalHost()) {
      @Override
      public synchronized void ensureRelay() {
        dials++;
      }
    };
    server.setConfig(configuration);
    server.setDataFolder(dataFolder);
    server.setApp(Javalin.create());
    server.setBoundPort(9696);
    return server;
  }

  private static PairingLink link(ReactWebServer server, boolean nearby) {
    String url = server.createLink(new WebTokens.Grant("", WebRole.OPERATOR.scopes(), Duration.ofDays(7), "console", Optional.empty()), nearby).url();
    return PairingLink.decode(url.substring(url.indexOf('#') + 1));
  }

  private record MinimalHost() implements WebHost {
    @Override
    public Optional<WebConfiguration> loadConfiguration() {
      return Optional.empty();
    }

    @Override
    public WebMetricsSource metrics() {
      return WebMetricsSource.empty();
    }
  }
}
