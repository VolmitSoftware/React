package art.arcane.react.client.screen.controls;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.DeepLink;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Motion;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The client side of {@code Screen} frames. Server menus open in CONTROLS as a {@link MenuSession}: the settings menu
 * serves the server sections for players without the API role (an admin's copy is closed at once and the API used),
 * the monitor and language menus serve their panes. The map hub opens MAPS; the monitor command shows or hides the
 * HUD monitor.
 */
public final class ScreenClient {
  private static final ObjectMapper JSON = new ObjectMapper();
  /**
   * After the player leaves a menu the server steps back through its parents, as a chest menu does. Menus of the same
   * kind that arrive this soon after the last close are those steps: each is closed in turn and none reopens the
   * console.
   */
  static final long CLOSE_GRACE_MS = 1500L;
  private static final ScreenClient DEFAULT = new ScreenClient(ReactClient::send, () -> ReactClient.session().role(),
      ConsoleScreen::open);

  /** The console as the client sees it while it is open. */
  public interface Console {
    void go(Route route);

    Route route();
  }

  private final Predicate<ClientFrame> sender;
  private final Supplier<ClientRole> role;
  private final Consumer<Route> opener;
  private final MenuSession session;
  private Console console;
  private long closingUntilMs = Long.MIN_VALUE;
  private MenuSession.Kind closing = MenuSession.Kind.OTHER;

  public ScreenClient(Predicate<ClientFrame> sender, Supplier<ClientRole> role, Consumer<Route> opener) {
    this.sender = sender;
    this.role = role;
    this.opener = opener;
    this.session = new MenuSession(new MenuSession.Sender() {
      @Override
      public void click(int screenId, int slot, ScreenClickKind kind) {
        sender.test(new ClientFrame.ScreenClick(screenId, slot, kind));
      }

      @Override
      public void input(int screenId, int slot, String text) {
        sender.test(new ClientFrame.ScreenInput(screenId, slot, text));
      }

      @Override
      public void closed(int screenId) {
        sender.test(new ClientFrame.ScreenClosed(screenId));
      }
    });
  }

  public static ScreenClient get() {
    return DEFAULT;
  }

  /** Registers the frame listener; called once through {@code ControlsPlace.install}. */
  public static void install() {
    ReactClient.listen(ServerFrame.Screen.class, DEFAULT::accept);
    ReactClient.onSession((ClientSession state) -> {
      if (state.state() != ClientSession.State.READY) {
        DEFAULT.session.detach();
      }
    });
  }

  public MenuSession session() {
    return session;
  }

  /** The player left the menu panes: closes the server menu and the parents it steps back to. */
  public void close() {
    if (session.open()) {
      closing = session.kind();
      closingUntilMs = Motion.now() + CLOSE_GRACE_MS;
    }
    session.close();
  }

  /** The console opened; menus that arrive now route inside it. */
  public void attach(Console value) {
    console = value;
  }

  public void detach(Console value) {
    if (console == value) {
      console = null;
    }
  }

  public void accept(ServerFrame.Screen frame) {
    switch (frame.kind()) {
      case MENU:
        menu(MenuModel.parse(frame.screenId(), frame.json()));
        break;
      case CLOSE:
        if (session.current() != null && (frame.screenId() == 0 || session.current().screenId == frame.screenId())) {
          session.detach();
        }
        break;
      case MAPS: {
        String renderer = text(frame.json(), "renderer");
        go(renderer == null ? Route.of("maps") : Route.of("maps").with("renderer", renderer));
        break;
      }
      case MONITOR:
        ReactClient.hud().monitor(node(frame.json()).path("visible").asBoolean(true));
        break;
      default:
        break;
    }
  }

  private void menu(MenuModel model) {
    MenuSession.Kind kind = MenuSession.Kind.of(model.view);
    long now = Motion.now();
    if (now < closingUntilMs && kind == closing) {
      closingUntilMs = now + CLOSE_GRACE_MS;
      sender.test(new ClientFrame.ScreenClosed(model.screenId));
      return;
    }
    if (kind == MenuSession.Kind.SETTINGS && Access.admin(role.get())) {
      sender.test(new ClientFrame.ScreenClosed(model.screenId));
      go(target(model).prefix(2));
      return;
    }
    session.accept(model);
    Route target = target(model);
    Route shown = console == null ? null : console.route();
    if (shown == null || !inside(shown, target)) {
      go(target);
    }
  }

  /** Where a menu shows: the console's deep link for its view, path and scope. */
  static Route target(MenuModel model) {
    return DeepLink.menu(model.view, model.text("path"), model.text("scope"));
  }

  /** True when {@code shown} already sits in the area of {@code target}. */
  private static boolean inside(Route shown, Route target) {
    if (!"controls".equals(shown.place())) {
      return false;
    }
    if ("language".equals(target.segment(2))) {
      return "language".equals(shown.segment(2))
          && "server".equals(target.param("scope")) == "server".equals(shown.segment(1));
    }
    if ("features".equals(target.segment(1)) || "server".equals(target.segment(1)) && target.depth() == 2) {
      return "features".equals(shown.segment(1)) || "server".equals(shown.segment(1));
    }
    for (int index = 0; index < target.depth(); index++) {
      if (!target.segment(index).equals(shown.segment(index))) {
        return false;
      }
    }
    return true;
  }

  private void go(Route route) {
    Console open = console;
    if (open != null) {
      open.go(route);
    } else {
      opener.accept(route);
    }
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
