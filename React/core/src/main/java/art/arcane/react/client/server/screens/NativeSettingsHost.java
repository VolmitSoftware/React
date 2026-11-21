package art.arcane.react.client.server.screens;

import art.arcane.react.platform.SettingsScreen;
import art.arcane.react.platform.SettingsScreenHost;

import java.util.Objects;
import java.util.UUID;

/** Opens settings menus as native screens for clients that show them, and as chests for everyone else. */
final class NativeSettingsHost implements SettingsScreenHost {
  private final NativeScreens screens;
  private final SettingsScreenHost chest;

  NativeSettingsHost(NativeScreens screens, SettingsScreenHost chest) {
    this.screens = Objects.requireNonNull(screens, "screens");
    this.chest = Objects.requireNonNull(chest, "chest");
  }

  @Override
  public void open(UUID viewerId, SettingsScreen screen, ClickHandler handler) {
    if (!screens.open(viewerId, screen, handler)) {
      chest.open(viewerId, screen, handler);
    }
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
