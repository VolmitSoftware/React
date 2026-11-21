package art.arcane.react.client.server.screens;

import art.arcane.react.platform.SettingsScreen;
import art.arcane.react.platform.SettingsScreenHost;

import java.util.Objects;
import java.util.UUID;

/**
 * Opens settings menus as native screens for clients that show them, and as chests for everyone else. A screen built
 * for a native client that can no longer be sent is dropped as closed, never squeezed into a chest.
 */
final class NativeSettingsHost implements SettingsScreenHost {
  private final NativeScreens screens;
  private final SettingsScreenHost chest;

  NativeSettingsHost(NativeScreens screens, SettingsScreenHost chest) {
    this.screens = Objects.requireNonNull(screens, "screens");
    this.chest = Objects.requireNonNull(chest, "chest");
  }

  @Override
  public void open(UUID viewerId, SettingsScreen screen, ClickHandler handler) {
    if (screens.open(viewerId, screen, handler)) {
      return;
    }
    if (MenuJson.rich(screen)) {
      if (handler != null) {
        handler.onClosed(viewerId);
      }
      return;
    }
    chest.open(viewerId, screen, handler);
  }

  @Override
  public boolean rich(UUID viewerId) {
    return screens.ready(viewerId, 0);
  }

  @Override
  public void close(UUID viewerId) {
    if (!screens.close(viewerId)) {
      chest.close(viewerId);
    }
  }

  @Override
  public void playPageTurn(UUID viewerId) {
    chest.playPageTurn(viewerId);
  }
}
