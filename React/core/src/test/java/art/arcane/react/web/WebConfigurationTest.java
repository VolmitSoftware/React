package art.arcane.react.web;

import art.arcane.react.api.web.WebConfiguration;
import art.arcane.react.util.project.config.TomlCodec;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class WebConfigurationTest {

  @Test
  void defaultsOpenAuthenticatedLoopbackListener() {
    WebConfiguration c = new WebConfiguration();
    assertTrue(c.isListenerEnabled());
    assertEquals("127.0.0.1", c.getListenAddress());
    assertEquals(9696, c.getPort());
    assertEquals("", c.getAdvertisedUrl());
    assertTrue(c.isRequireTokenForReads());
  }

  @Test
  void theRelayIsOnWithTheCommonAddress() {
    WebConfiguration.Relay relay = new WebConfiguration().getRelay();
    assertTrue(relay.isEnabled());
    assertEquals(WebConfiguration.DEFAULT_RELAY_URL, relay.getUrl());
    URI address = URI.create(WebConfiguration.DEFAULT_RELAY_URL);
    assertEquals("wss", address.getScheme());
    assertEquals("/react", address.getPath());
  }

  @Test
  void theFileHasOneRelayTableAndNoneOfTheOldKeys() throws Exception {
    JsonObject written = TomlCodec.toJsonElement(TomlCodec.toToml(new WebConfiguration(), "web-config")).getAsJsonObject();
    assertEquals(Set.of("enabled", "url"), written.getAsJsonObject("relay").keySet());
    assertFalse(written.has("relayEnabled"));
    assertFalse(written.has("relayUrl"));
  }

  @Test
  void aFileWithTheOldKeysGetsTheRelay() throws Exception {
    WebConfiguration old = TomlCodec.fromToml("""
        listenerEnabled = true
        listenAddress = "127.0.0.1"
        relayEnabled = false
        relayUrl = "wss://relay.example"
        """, WebConfiguration.class);
    assertTrue(old.getRelay().isEnabled());
    assertEquals(WebConfiguration.DEFAULT_RELAY_URL, old.getRelay().getUrl());
  }

  @Test
  void theRelayCanBeSwitchedOffOrReplaced() throws Exception {
    assertFalse(TomlCodec.fromToml("[relay]\nenabled = false\n", WebConfiguration.class).getRelay().isEnabled());
    WebConfiguration.Relay own = TomlCodec.fromToml("[relay]\nurl = \"wss://relay.example/react\"\n", WebConfiguration.class).getRelay();
    assertTrue(own.isEnabled());
    assertEquals("wss://relay.example/react", own.getUrl());
  }

  @Test
  void advertisedUrlSetterRoundTrip() {
    WebConfiguration c = new WebConfiguration();
    c.setAdvertisedUrl("https://react.example.net");
    assertEquals("https://react.example.net", c.getAdvertisedUrl());
  }
}
