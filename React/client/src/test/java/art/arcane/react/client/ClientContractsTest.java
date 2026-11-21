package art.arcane.react.client;

import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocol;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.FrameFragments;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.screen.ConsoleTabs;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.UiSurfaces;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientContractsTest {
  @TempDir
  Path settings;

  @Test
  void tabsAreListedInOrderWithTitles() {
    List<String> ids = new ArrayList<>();
    Map<String, String> strings = Lang.bundledStrings();
    for (Supplier<ConsoleTab> factory : ConsoleTabs.ALL) {
      ConsoleTab tab = factory.get();
      ids.add(tab.id());
      assertTrue(strings.containsKey(tab.titleKey()), tab.titleKey());
    }
    assertEquals(List.of("overview", "timings", "memory", "world", "owners", "heatmap", "maps", "profiler", "snapshots",
        "controls", "config"), ids);
    assertEquals(ClientRole.ADMIN, ConsoleTabs.ALL.get(10).get().minRole());
  }

  @Test
  void keybindsHaveNames() {
    Map<String, String> strings = Lang.bundledStrings();
    assertTrue(strings.containsKey(ClientKeyBind.CATEGORY));
    for (ClientKeyBind bind : ClientKeyBind.values()) {
      assertTrue(strings.containsKey(bind.translationKey()), bind.translationKey());
    }
    assertEquals("Overview", Lang.get("react.client.tab.overview"));
  }

  @Test
  void langParserReadsEscapes() {
    assertEquals(Map.of("a", "x\"y", "b", "é\n"), Lang.parse("{ \"a\" : \"x\\\"y\", \"b\":\"\\u00e9\\n\" }"));
    assertEquals(Map.of(), Lang.parse(" {} "));
  }

  @Test
  void floatRingKeepsTheNewest() {
    FloatRing ring = new FloatRing(3);
    assertTrue(Float.isNaN(ring.latest()));
    for (int value = 1; value <= 5; value++) {
      ring.push(value);
    }
    assertEquals(3, ring.size());
    assertEquals(3.0F, ring.get(0));
    assertEquals(5.0F, ring.latest());
    assertEquals(3.0F, ring.min());
    assertEquals(5.0F, ring.max());
    assertEquals(5L, ring.revision());
  }

  @Test
  void handshakeNegotiatesAndDispatches() throws ClientProtocolException {
    FakePlatform platform = new FakePlatform(settings);
    ReactClient.init(platform);
    List<ServerFrame.Hud> huds = new ArrayList<>();
    Set<ClientSession.State> states = new HashSet<>();
    ReactClient.listen(ServerFrame.Hud.class, huds::add);
    ReactClient.onSession((ClientSession session) -> states.add(session.state()));

    ReactClient.joined();
    ClientFrame.Hello hello = assertInstanceOf(ClientFrame.Hello.class, platform.last());
    assertEquals(ClientProtocol.VERSION, hello.version());
    assertEquals(ReactClient.CLIENT_MASK, hello.mask());

    platform.sent.clear();
    ReactClient.received(FrameCodec.encode(new ServerFrame.Offer(1, 63)));
    assertInstanceOf(ClientFrame.Hello.class, platform.last());
    assertEquals(ClientSession.State.OFFERED, ReactClient.session().state());

    ReactClient.received(FrameCodec.encode(new ServerFrame.Accept(1, 7, "Lobby", "fabric", "Mod", "4.0.0", ClientRole.VIEWER)));
    assertEquals(ClientSession.State.READY, ReactClient.session().state());
    assertEquals("Mod", ReactClient.session().ownerNoun());
    assertTrue(ReactClient.session().has(1));
    assertFalse(ReactClient.session().has(8));

    List<ServerFrame.HudEntry> entries = new ArrayList<>();
    for (int index = 0; index < 400; index++) {
      entries.add(new ServerFrame.HudEntry(index, index, "value " + index, "ms", true));
    }
    for (byte[] payload : new FrameFragments().split(FrameCodec.encode(new ServerFrame.Hud(1, 5L, 1, entries)), 2048)) {
      ReactClient.received(payload);
    }
    assertEquals(1, huds.size());
    assertEquals(400, huds.get(0).entries().size());

    ReactClient.received(new byte[] {0x33});
    assertEquals(1, platform.warnings.size());

    ReactClient.received(FrameCodec.encode(new ServerFrame.Reset("bye")));
    assertEquals(ClientSession.State.OFFLINE, ReactClient.session().state());
    assertTrue(states.containsAll(Set.of(ClientSession.State.OFFERED, ClientSession.State.READY, ClientSession.State.OFFLINE)));

    platform.open = false;
    assertFalse(ReactClient.send(new ClientFrame.MapList()));
    platform.keys = 2;
    ReactClient.tick(0L);
    assertEquals(0, platform.keys);
    assertEquals(Theme.CYAN, Tokens.current().theme());
    Tokens.look(ClientLook.DEFAULT);
  }

  private static final class FakePlatform implements ClientPlatform, ClientTransport {
    private final List<byte[]> sent = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Path directory;
    private boolean open = true;
    private int keys;

    FakePlatform(Path directory) {
      this.directory = directory;
    }

    ClientFrame last() throws ClientProtocolException {
      return FrameCodec.decodeClient(sent.get(sent.size() - 1));
    }

    @Override
    public UiHost host() {
      return new UiHost() {
        @Override
        public void open(UiScreen screen) {
        }

        @Override
        public void close() {
        }

        @Override
        public Path configDirectory() {
          return directory;
        }

        @Override
        public void clipboard(String text) {
        }

        @Override
        public String clipboard() {
          return "";
        }

        @Override
        public String translate(String key, Object... args) {
          return key;
        }
      };
    }

    @Override
    public ClientTransport transport() {
      return this;
    }

    @Override
    public UiSurfaces surfaces() {
      return UiSurfaces.ARRAY;
    }

    @Override
    public ClientKey registerKey(ClientKeyBind bind) {
      return () -> {
        if (bind == ClientKeyBind.THEME && keys > 0) {
          keys--;
          return true;
        }
        return false;
      };
    }

    @Override
    public String loader() {
      return "test";
    }

    @Override
    public String minecraftVersion() {
      return "26.3";
    }

    @Override
    public void warn(String message) {
      warnings.add(message);
    }

    @Override
    public boolean open() {
      return open;
    }

    @Override
    public void send(byte[] payload) {
      sent.add(payload);
    }
  }
}
