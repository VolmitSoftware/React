package art.arcane.react.client.screen;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiScreen;

/** The single console frame: tabs along the top, the selected tab below. */
public final class ConsoleScreen implements UiScreen {
  public static void open() {
    ReactClient.host().open(new ConsoleScreen());
  }

  @Override
  public void init(int width, int height) {
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
  }
}
