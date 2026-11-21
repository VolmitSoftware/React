package art.arcane.react.client.screen.observe;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

public final class TimingsTab implements ConsoleTab {
  private int x;
  private int y;
  private int w;
  private int h;

  @Override
  public String id() {
    return "timings";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.timings";
  }

  @Override
  public Glyph glyph() {
    return Glyph.MSPT;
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
