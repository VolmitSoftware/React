package art.arcane.react.client.screen.observe;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

public final class HeatmapTab implements ConsoleTab {
  private int x;
  private int y;
  private int w;
  private int h;

  @Override
  public String id() {
    return "heatmap";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.heatmap";
  }

  @Override
  public Glyph glyph() {
    return Glyph.HEATMAP;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
