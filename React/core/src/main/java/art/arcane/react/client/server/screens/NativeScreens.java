package art.arcane.react.client.server.screens;

import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.MapHubScreenHost;
import art.arcane.react.platform.ReactPlatform;
import art.arcane.react.platform.ReactPlatforms;
import art.arcane.react.platform.ReactPlayer;
import art.arcane.react.platform.SettingsAction;
import art.arcane.react.platform.SettingsClick;
import art.arcane.react.platform.SettingsScreen;
import art.arcane.react.platform.SettingsScreenHost;
import art.arcane.react.platform.SettingsTile;
import art.arcane.react.util.common.scheduling.J;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Routes React's menus to native client screens. A player whose client negotiated {@link ClientCapabilities#SCREENS}
 * gets a {@code Screen} frame where everyone else gets a chest; their clicks come back as {@code ScreenClick} and reach
 * the same click handler the chest would have called, on the player's owner thread.
 */
public final class NativeScreens {
  /** What the screens read from the running client service. */
  public interface Gateway {
    Gateway NONE = new Gateway() {
      @Override
      public boolean ready(UUID playerId, int capability) {
        return false;
      }

      @Override
      public boolean send(UUID playerId, ServerFrame frame) {
        return false;
      }
    };

    /** Whether the player has a negotiated session holding {@code capability}. */
    boolean ready(UUID playerId, int capability);

    /** Queues {@code frame} for the player; false when it cannot go out. */
    boolean send(UUID playerId, ServerFrame frame);

    /** Whether the player's HUD shows its monitor, as the client last said; null when it has not said. */
    default Boolean monitorVisible(UUID playerId) {
      return null;
    }
  }

  private static final NativeScreens SHARED = new NativeScreens(NativeScreens::onOwnerThread);

  private final Map<UUID, OpenMenu> menus = new ConcurrentHashMap<>();
  private final Set<UUID> quiet = ConcurrentHashMap.newKeySet();
  private final AtomicInteger ids = new AtomicInteger();
  private final BiConsumer<UUID, Runnable> ownerThread;
  private volatile Gateway gateway = Gateway.NONE;

  /** {@code ownerThread} runs a task on the player's owner thread, or drops it when the player is gone. */
  public NativeScreens(BiConsumer<UUID, Runnable> ownerThread) {
    this.ownerThread = ownerThread;
  }

  public static NativeScreens shared() {
    return SHARED;
  }

  /** The settings host that opens {@code chest} for players without a native screen client. */
  public static SettingsScreenHost settings(SettingsScreenHost chest) {
    return new NativeSettingsHost(SHARED, chest);
  }

  /** The map hub host that opens the client Maps tab instead of {@code chest} where it can. */
  public static MapHubScreenHost mapHub(MapHubScreenHost chest) {
    return new NativeMapHubHost(SHARED, chest);
  }

  public void install(Gateway next) {
    gateway = next == null ? Gateway.NONE : next;
  }

  /** Forgets the gateway when it is still {@code previous}. Open menus report closed. */
  public void uninstall(Gateway previous) {
    if (gateway == previous) {
      gateway = Gateway.NONE;
      for (UUID playerId : menus.keySet()) {
        left(playerId);
      }
    }
  }

  /** Whether the player's client shows native screens needing {@code capability} as well. */
  public boolean ready(UUID playerId, int capability) {
    Gateway current = gateway;
    return playerId != null && current.ready(playerId, ClientCapabilities.SCREENS)
        && (capability == 0 || current.ready(playerId, capability));
  }

  /** Sends {@code kind} with {@code json}; false when the player has no native screen client. */
  public boolean show(UUID playerId, ScreenKind kind, String json, int capability) {
    return ready(playerId, capability) && gateway.send(playerId,
        new ServerFrame.Screen(0, kind, json.getBytes(StandardCharsets.UTF_8)));
  }

  /**
   * What a monitor command should turn the player's monitor to: the opposite of what their HUD shows, so every command
   * visibly flips it, or the opposite of {@code serverState} when the player has no HUD monitor.
   */
  public boolean monitorToggle(UUID playerId, boolean serverState) {
    Boolean shown = ready(playerId, ClientCapabilities.HUD) ? gateway.monitorVisible(playerId) : null;
    return shown == null ? !serverState : !shown;
  }

  /** Shows the HUD monitor or hides it; false when the player keeps the action bar monitor. */
  public boolean monitor(UUID playerId, boolean visible) {
    return show(playerId, ScreenKind.MONITOR, "{\"visible\":" + visible + "}", ClientCapabilities.HUD);
  }

  /** Opens {@code screen} natively, replacing the player's open menu; false when the chest must open instead. */
  boolean open(UUID playerId, SettingsScreen screen, SettingsScreenHost.ClickHandler handler) {
    if (screen == null || !ready(playerId, 0)) {
      return false;
    }
    if (quiet.contains(playerId)) {
      return true;
    }
    int id = ids.incrementAndGet() & 0x3FFFFFFF;
    if (id == 0) {
      id = ids.incrementAndGet() & 0x3FFFFFFF;
    }
    byte[] json = MenuJson.encode(screen);
    OpenMenu previous = menus.put(playerId, new OpenMenu(id, screen, handler));
    if (!gateway.send(playerId, new ServerFrame.Screen(id, ScreenKind.MENU, json))) {
      menus.remove(playerId);
      if (previous != null) {
        closed(playerId, previous);
      }
      return false;
    }
    return true;
  }

  /** Closes the player's native menu; false when none is open. */
  boolean close(UUID playerId) {
    OpenMenu menu = playerId == null ? null : menus.remove(playerId);
    if (menu == null) {
      return false;
    }
    gateway.send(playerId, new ServerFrame.Screen(menu.id(), ScreenKind.CLOSE, new byte[0]));
    closed(playerId, menu);
    return true;
  }

  /**
   * Another React screen takes the place of the player's menu. The menu reports closed so it can save, but the menu it
   * would step back to stays shut, and the client's close for it is ignored.
   */
  void supersede(UUID playerId) {
    OpenMenu menu = playerId == null ? null : menus.remove(playerId);
    if (menu == null || menu.handler() == null) {
      return;
    }
    ownerThread.accept(playerId, () -> {
      quiet.add(playerId);
      try {
        menu.handler().onClosed(playerId);
      } finally {
        quiet.remove(playerId);
      }
    });
  }

  /** Whether the player has a native menu open. */
  public boolean hasMenu(UUID playerId) {
    return playerId != null && menus.containsKey(playerId);
  }

  /** A {@code ScreenClick}, {@code ScreenInput} or {@code ScreenClosed} of the player; other frames are ignored. Any thread. */
  public void received(UUID playerId, ClientFrame frame) {
    if (frame instanceof ClientFrame.ScreenClick) {
      click(playerId, (ClientFrame.ScreenClick) frame);
    } else if (frame instanceof ClientFrame.ScreenInput) {
      input(playerId, (ClientFrame.ScreenInput) frame);
    } else if (frame instanceof ClientFrame.ScreenClosed) {
      OpenMenu menu = menus.get(playerId);
      if (menu != null && menu.id() == ((ClientFrame.ScreenClosed) frame).screenId() && menus.remove(playerId, menu)) {
        closed(playerId, menu);
      }
    }
  }

  /** The player's session ended; their menu reports closed. */
  public void left(UUID playerId) {
    OpenMenu menu = playerId == null ? null : menus.remove(playerId);
    if (menu != null) {
      closed(playerId, menu);
    }
  }

  private void click(UUID playerId, ClientFrame.ScreenClick click) {
    OpenMenu menu = menus.get(playerId);
    if (menu == null || menu.id() != click.screenId() || menu.handler() == null) {
      return;
    }
    SettingsClick kind = settingsClick(click.click());
    for (SettingsTile tile : menu.screen().tiles()) {
      if (tile.slot(menu.screen().columns()) != click.slot()) {
        continue;
      }
      SettingsAction action = tile.actionFor(kind);
      if (action != null) {
        ownerThread.accept(playerId, () -> {
          if (menus.get(playerId) == menu) {
            menu.handler().onClick(playerId, tile, kind, action);
          }
        });
      }
      return;
    }
  }

  private void input(UUID playerId, ClientFrame.ScreenInput input) {
    OpenMenu menu = menus.get(playerId);
    if (menu == null || menu.id() != input.screenId() || menu.handler() == null) {
      return;
    }
    for (SettingsTile tile : menu.screen().tiles()) {
      if (tile.slot(menu.screen().columns()) == input.slot()) {
        if (!tile.actions().isEmpty()) {
          ownerThread.accept(playerId, () -> {
            if (menus.get(playerId) == menu) {
              menu.handler().onInput(playerId, tile, input.text());
            }
          });
        }
        return;
      }
    }
  }

  private void closed(UUID playerId, OpenMenu menu) {
    if (menu.handler() != null) {
      ownerThread.accept(playerId, () -> menu.handler().onClosed(playerId));
    }
  }

  static SettingsClick settingsClick(ScreenClickKind kind) {
    switch (kind) {
      case RIGHT:
        return SettingsClick.RIGHT;
      case SHIFT_LEFT:
        return SettingsClick.SHIFT_LEFT;
      case SHIFT_RIGHT:
        return SettingsClick.SHIFT_RIGHT;
      default:
        return SettingsClick.LEFT;
    }
  }

  private static void onOwnerThread(UUID playerId, Runnable task) {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    Object handle = platform == null ? null : platform.player(playerId).map(ReactPlayer::handle).orElse(null);
    if (handle != null) {
      J.runEntity(handle, task);
    }
  }

  private record OpenMenu(int id, SettingsScreen screen, SettingsScreenHost.ClickHandler handler) {
  }
}
