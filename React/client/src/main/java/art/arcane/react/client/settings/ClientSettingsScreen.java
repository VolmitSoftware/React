package art.arcane.react.client.settings;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiScreen;

/** Style, theme, reduced motion, vanilla monitor replacement, HUD period and widget defaults. */
public final class ClientSettingsScreen implements UiScreen {
  public static void open() {
    ReactClient.host().open(new ClientSettingsScreen());
  }

  @Override
  public void init(int width, int height) {
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
  }
}
