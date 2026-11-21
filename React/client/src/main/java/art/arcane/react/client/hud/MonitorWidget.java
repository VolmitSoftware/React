package art.arcane.react.client.hud;

import art.arcane.react.client.ui.UiDraw;

import java.util.Set;

public final class MonitorWidget implements HudWidget {
  @Override
  public String id() {
    return "monitor";
  }

  @Override
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    out.set(0, 0);
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
  }

  @Override
  public Set<String> samplers() {
    return Set.of();
  }
}
