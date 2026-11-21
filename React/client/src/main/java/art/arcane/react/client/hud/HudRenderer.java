package art.arcane.react.client.hud;

import art.arcane.react.client.ui.UiDraw;

/** Lays out and draws the visible widgets over the game. */
public final class HudRenderer {
  private boolean visible = true;

  /** Loads the layout and registers listeners; called once from {@code ReactClient.init}. */
  public void install() {
  }

  public void tick(long nowMs) {
  }

  public void render(UiDraw draw, long nowMs) {
  }

  public boolean visible() {
    return visible;
  }

  public void toggle() {
    visible = !visible;
  }

  public void openEditor() {
  }
}
