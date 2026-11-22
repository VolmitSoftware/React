package art.arcane.react.client.server.screens;

import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.MapHubAction;
import art.arcane.react.platform.MapHubIcon;
import art.arcane.react.platform.MapHubScreen;
import art.arcane.react.platform.MapHubScreenHost;
import art.arcane.react.platform.SettingsAction;
import art.arcane.react.platform.SettingsClick;
import art.arcane.react.platform.SettingsScreen;
import art.arcane.react.platform.SettingsScreenHost;
import art.arcane.react.platform.SettingsTile;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeScreensTest {
  private static final UUID PLAYER = UUID.randomUUID();
  private static final SettingsAction OPEN = new SettingsAction.Open("feature", 1);
  private static final SettingsAction PRESET = new SettingsAction.Preset("light");

  private final List<ServerFrame> sent = new ArrayList<>();
  private final List<String> events = new ArrayList<>();
  private final List<Runnable> owner = new ArrayList<>();
  private final NativeScreens screens = new NativeScreens((UUID id, Runnable task) -> owner.add(task));
  private final ChestSettings chest = new ChestSettings();
  private final ChestHub hub = new ChestHub();
  private int mask;
  private boolean deliver = true;

  @BeforeEach
  void install() {
    screens.install(new NativeScreens.Gateway() {
      @Override
      public boolean ready(UUID playerId, int capability) {
        return PLAYER.equals(playerId) && ClientCapabilities.has(mask, capability);
      }

      @Override
      public boolean send(UUID playerId, ServerFrame frame) {
        sent.add(frame);
        return deliver;
      }
    });
  }

  @Test
  void withoutANativeClientTheChestOpens() {
    mask = ClientCapabilities.HUD | ClientCapabilities.MAPS;
    SettingsScreenHost host = new NativeSettingsHost(screens, chest);

    host.open(PLAYER, screen(), handler());

    assertEquals(List.of("chest"), events);
    assertTrue(sent.isEmpty());
    assertFalse(screens.hasMenu(PLAYER));
  }

  @Test
  void aNativeClientGetsTheMenuInsteadOfTheChest() throws IOException {
    mask = ClientCapabilities.SCREENS;
    new NativeSettingsHost(screens, chest).open(PLAYER, screen(), handler());

    assertTrue(events.isEmpty());
    ServerFrame.Screen frame = assertInstanceOf(ServerFrame.Screen.class, sent.get(0));
    assertEquals(ScreenKind.MENU, frame.kind());
    JsonNode json = new ObjectMapper().readTree(frame.json());
    assertEquals("Settings", json.get("title").asText());
    assertEquals(17, json.get("tiles").get(0).get("slot").asInt());
    assertEquals("open", json.get("tiles").get(0).get("actions").get("LEFT").asText());
    assertEquals("preset", json.get("tiles").get(0).get("actions").get("SHIFT_RIGHT").asText());
  }

  @Test
  void aClickReachesTheHandlerWithTheTilesActionOnTheOwnerThread() {
    mask = ClientCapabilities.SCREENS;
    new NativeSettingsHost(screens, chest).open(PLAYER, screen(), handler());
    int id = ((ServerFrame.Screen) sent.get(0)).screenId();

    screens.received(PLAYER, new ClientFrame.ScreenClick(id, 17, ScreenClickKind.SHIFT_RIGHT));
    assertTrue(events.isEmpty());
    owner.remove(0).run();

    assertEquals(List.of("click tile SHIFT_RIGHT " + PRESET), events);
  }

  @Test
  void clicksOnAReplacedScreenOrAnEmptySlotAreDropped() {
    mask = ClientCapabilities.SCREENS;
    SettingsScreenHost host = new NativeSettingsHost(screens, chest);
    host.open(PLAYER, screen(), handler());
    int first = ((ServerFrame.Screen) sent.get(0)).screenId();
    host.open(PLAYER, screen(), handler());

    screens.received(PLAYER, new ClientFrame.ScreenClick(first, 17, ScreenClickKind.LEFT));
    int second = ((ServerFrame.Screen) sent.get(1)).screenId();
    screens.received(PLAYER, new ClientFrame.ScreenClick(second, 0, ScreenClickKind.LEFT));
    screens.received(PLAYER, new ClientFrame.ScreenClick(second, 17, ScreenClickKind.RIGHT));

    assertTrue(owner.isEmpty());
    assertTrue(events.isEmpty());
  }

  @Test
  void closingSendsCloseAndReportsTheHandlerClosed() {
    mask = ClientCapabilities.SCREENS;
    SettingsScreenHost host = new NativeSettingsHost(screens, chest);
    host.open(PLAYER, screen(), handler());
    int id = ((ServerFrame.Screen) sent.get(0)).screenId();

    host.close(PLAYER);
    owner.forEach(Runnable::run);

    ServerFrame.Screen close = assertInstanceOf(ServerFrame.Screen.class, sent.get(1));
    assertEquals(ScreenKind.CLOSE, close.kind());
    assertEquals(id, close.screenId());
    assertEquals(List.of("closed"), events);
    host.close(PLAYER);
    assertEquals(List.of("closed", "chest close"), events);
  }

  @Test
  void thePlayerClosingTheScreenReportsClosedOnce() {
    mask = ClientCapabilities.SCREENS;
    new NativeSettingsHost(screens, chest).open(PLAYER, screen(), handler());
    int id = ((ServerFrame.Screen) sent.get(0)).screenId();

    screens.received(PLAYER, new ClientFrame.ScreenClosed(id + 1));
    screens.received(PLAYER, new ClientFrame.ScreenClosed(id));
    screens.received(PLAYER, new ClientFrame.ScreenClosed(id));
    owner.forEach(Runnable::run);

    assertEquals(List.of("closed"), events);
    assertFalse(screens.hasMenu(PLAYER));
  }

  @Test
  void aFailedSendFallsBackToTheChest() {
    mask = ClientCapabilities.SCREENS;
    deliver = false;
    new NativeSettingsHost(screens, chest).open(PLAYER, screen(), handler());

    assertEquals(List.of("chest"), events);
    assertFalse(screens.hasMenu(PLAYER));
  }

  @Test
  void typedTextReachesTheHandlerOnTheOwnerThread() {
    mask = ClientCapabilities.SCREENS;
    new NativeSettingsHost(screens, chest).open(PLAYER, screen(), handler());
    int id = ((ServerFrame.Screen) sent.get(0)).screenId();

    screens.received(PLAYER, new ClientFrame.ScreenInput(id + 1, 17, "stale"));
    screens.received(PLAYER, new ClientFrame.ScreenInput(id, 3, "empty slot"));
    screens.received(PLAYER, new ClientFrame.ScreenInput(id, 17, "42"));
    owner.forEach(Runnable::run);

    assertEquals(List.of("input tile 42"), events);
  }

  @Test
  void aNativeOnlyScreenThatCannotBeSentClosesInsteadOfOpeningAChest() {
    mask = ClientCapabilities.SCREENS;
    deliver = false;
    SettingsScreenHost host = new NativeSettingsHost(screens, chest);

    assertTrue(host.rich(PLAYER));
    host.open(PLAYER, screen().withData(Map.of("view", "settings.fields", "rich", true)), handler());

    assertEquals(List.of("closed"), events);
    mask = 0;
    assertFalse(host.rich(PLAYER));
  }

  @Test
  void eachActionIsNamedForWhatItDoes() throws IOException {
    mask = ClientCapabilities.SCREENS;
    Map<SettingsClick, SettingsAction> actions = new EnumMap<>(SettingsClick.class);
    actions.put(SettingsClick.LEFT, new SettingsAction.Custom("set-head", "tps"));
    actions.put(SettingsClick.SHIFT_RIGHT, new SettingsAction.Custom("remove-sampler", "tps"));
    actions.put(SettingsClick.RIGHT, new SettingsAction.Apply("main", 0, "main.mode", "A"));
    SettingsTile tile = new SettingsTile("tps", 0, 0, "clock", "stone", "TPS", List.of(), false, actions, null,
        Map.of("role", "sampler", "ops", Map.of("previous", "RIGHT")));
    new NativeSettingsHost(screens, chest).open(PLAYER, new SettingsScreen("Group", 1, "", List.of(tile))
        .withData(Map.of("view", "monitor.group")), handler());

    JsonNode json = new ObjectMapper().readTree(((ServerFrame.Screen) sent.get(0)).json());
    assertEquals("monitor.group", json.get("data").get("view").asText());
    JsonNode ops = json.get("tiles").get(0).get("ops");
    assertEquals("LEFT", ops.get("set-head").asText());
    assertEquals("SHIFT_RIGHT", ops.get("remove-sampler").asText());
    assertEquals("RIGHT", ops.get("previous").asText());
    assertNull(ops.get("apply"));
    assertEquals("sampler", json.get("tiles").get(0).get("data").get("role").asText());
    assertNull(json.get("tiles").get(0).get("data").get("ops"));
  }

  @Test
  void theMapHubOpensTheMapsTabOnlyWithMapsAndScreens() {
    MapHubScreenHost host = new NativeMapHubHost(screens, hub);
    MapHubScreen screen = new MapHubScreen("Maps", 1, MapHubIcon.BACKGROUND, List.of());

    mask = ClientCapabilities.SCREENS;
    host.open(PLAYER, screen, (UUID id, art.arcane.react.platform.MapHubTile tile,
        art.arcane.react.platform.MapHubClick click, MapHubAction action) -> {
    });
    assertEquals(List.of("hub"), events);

    mask = ClientCapabilities.SCREENS | ClientCapabilities.MAPS;
    host.open(PLAYER, screen, null);
    assertEquals(List.of("hub"), events);
    assertEquals(ScreenKind.MAPS, ((ServerFrame.Screen) sent.get(sent.size() - 1)).kind());
  }

  @Test
  void theMapsTabTakingTheMenusPlaceClosesItWithoutSteppingBack() {
    mask = ClientCapabilities.SCREENS | ClientCapabilities.MAPS;
    NativeSettingsHost settings = new NativeSettingsHost(screens, chest);
    settings.open(PLAYER, screen(), new SettingsScreenHost.ClickHandler() {
      @Override
      public void onClick(UUID viewerId, SettingsTile tile, SettingsClick click, SettingsAction action) {
      }

      @Override
      public void onClosed(UUID viewerId) {
        events.add("closed");
        settings.open(viewerId, screen(), handler());
      }
    });
    int menuId = ((ServerFrame.Screen) sent.get(0)).screenId();

    new NativeMapHubHost(screens, hub).open(PLAYER, new MapHubScreen("Maps", 1, MapHubIcon.BACKGROUND, List.of()), null);
    screens.received(PLAYER, new ClientFrame.ScreenClosed(menuId));
    owner.forEach(Runnable::run);

    assertEquals(List.of("closed"), events);
    assertFalse(screens.hasMenu(PLAYER));
    assertEquals(2, sent.size());
    assertEquals(ScreenKind.MAPS, ((ServerFrame.Screen) sent.get(1)).kind());
  }

  @Test
  void theMonitorNeedsTheHudCapability() {
    mask = ClientCapabilities.SCREENS;
    assertFalse(screens.monitor(PLAYER, true));
    mask = ClientCapabilities.SCREENS | ClientCapabilities.HUD;
    assertTrue(screens.monitor(PLAYER, false));
    ServerFrame.Screen frame = (ServerFrame.Screen) sent.get(0);
    assertEquals(ScreenKind.MONITOR, frame.kind());
    assertEquals("{\"visible\":false}", new String(frame.json(), java.nio.charset.StandardCharsets.UTF_8));
  }

  @Test
  void endingTheSessionReportsTheOpenMenuClosed() {
    mask = ClientCapabilities.SCREENS;
    new NativeSettingsHost(screens, chest).open(PLAYER, screen(), handler());
    screens.left(PLAYER);
    owner.forEach(Runnable::run);
    assertEquals(List.of("closed"), events);
  }

  private static SettingsScreen screen() {
    Map<SettingsClick, SettingsAction> actions = new EnumMap<>(SettingsClick.class);
    actions.put(SettingsClick.LEFT, OPEN);
    actions.put(SettingsClick.SHIFT_RIGHT, PRESET);
    SettingsTile tile = new SettingsTile("tile", 4, 1, "comparator", "stone", "§aFeatures", List.of("§7Open"), true,
        actions);
    return new SettingsScreen("Settings", 3, "black_stained_glass_pane", List.of(tile));
  }

  private SettingsScreenHost.ClickHandler handler() {
    return new SettingsScreenHost.ClickHandler() {
      @Override
      public void onClick(UUID viewerId, SettingsTile tile, SettingsClick click, SettingsAction action) {
        events.add("click " + tile.key() + " " + click + " " + action);
      }

      @Override
      public void onClosed(UUID viewerId) {
        events.add("closed");
      }

      @Override
      public void onInput(UUID viewerId, SettingsTile tile, String text) {
        events.add("input " + tile.key() + " " + text);
      }
    };
  }

  private final class ChestSettings implements SettingsScreenHost {
    @Override
    public void open(UUID viewerId, SettingsScreen screen, ClickHandler handler) {
      events.add("chest");
    }

    @Override
    public void close(UUID viewerId) {
      events.add("chest close");
    }

    @Override
    public void playPageTurn(UUID viewerId) {
    }
  }

  private final class ChestHub implements MapHubScreenHost {
    @Override
    public void open(UUID viewerId, MapHubScreen screen, ClickHandler handler) {
      events.add("hub");
    }

    @Override
    public void close(UUID viewerId) {
    }

    @Override
    public void playPageTurn(UUID viewerId) {
    }
  }
}
