package art.arcane.react.client.screen.controls;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.menu.MenuScreen;
import art.arcane.react.client.ui.UiHost;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The client side of {@code Screen} frames: server menus open as {@link MenuScreen}, the map hub opens MAPS,
 * and the monitor command shows or hides the HUD monitor.
 */
public final class ScreenClient {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final ScreenClient DEFAULT = new ScreenClient(ReactClient::send, ReactClient::host);

  private final Predicate<ClientFrame> sender;
  private final Supplier<UiHost> host;
  private MenuScreen open;

  public ScreenClient(Predicate<ClientFrame> sender, Supplier<UiHost> host) {
    this.sender = sender;
    this.host = host;
  }

  public static ScreenClient get() {
    return DEFAULT;
  }

  /** Registers the frame listener; called once from {@code ReactClient.init}. */
  public static void install() {
    ReactClient.listen(ServerFrame.Screen.class, DEFAULT::accept);
    ReactClient.onSession((ClientSession session) -> {
      if (session.state() != ClientSession.State.READY) {
        DEFAULT.closeMenu(0);
      }
    });
  }

  /** The menu screen on display, or null. */
  public MenuScreen menu() {
    return open;
  }

  public void accept(ServerFrame.Screen frame) {
    switch (frame.kind()) {
      case MENU:
        showMenu(MenuModel.parse(frame.screenId(), frame.json()));
        break;
      case CLOSE:
        closeMenu(frame.screenId());
        break;
      case MAPS:
        openMaps(text(frame.json(), "renderer"));
        break;
      case MONITOR:
        ReactClient.hud().monitor(node(frame.json()).path("visible").asBoolean(true));
        break;
      default:
        break;
    }
  }

  private void showMenu(MenuModel model) {
    MenuScreen current = open;
    if (current != null) {
      current.show(model);
      return;
    }
    MenuScreen screen = new MenuScreen(model, sender(), () -> dismissed(model.screenId));
    open = screen;
    host.get().open(screen);
  }

  private void closeMenu(int screenId) {
    MenuScreen current = open;
    if (current == null || (screenId != 0 && current.model().screenId != screenId)) {
      return;
    }
    open = null;
    current.closeSilently();
    host.get().close();
  }

  private MenuScreen.Sender sender() {
    return new MenuScreen.Sender() {
      @Override
      public void click(MenuModel model, int slot, ScreenClickKind kind) {
        sender.test(new ClientFrame.ScreenClick(model.screenId, slot, kind));
      }

      @Override
      public void input(MenuModel model, int slot, String text) {
        sender.test(new ClientFrame.ScreenInput(model.screenId, slot, text));
      }
    };
  }

  private void dismissed(int firstScreenId) {
    MenuScreen current = open;
    open = null;
    sender.test(new ClientFrame.ScreenClosed(current == null ? firstScreenId : current.model().screenId));
  }

  private static void openMaps(String renderer) {
    Route route = Route.of("maps");
    ConsoleScreen.open(renderer == null ? route : route.with("renderer", renderer));
  }

  private static JsonNode node(byte[] json) {
    try {
      JsonNode node = JSON.readTree(json);
      return node == null ? JSON.createObjectNode() : node;
    } catch (IOException exception) {
      return JSON.createObjectNode();
    }
  }

  private static String text(byte[] json, String field) {
    JsonNode value = node(json).path(field);
    return value.isTextual() && !value.asText().isEmpty() ? value.asText() : null;
  }
}
