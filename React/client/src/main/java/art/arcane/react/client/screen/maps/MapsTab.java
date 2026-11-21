package art.arcane.react.client.screen.maps;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

public final class MapsTab implements ConsoleTab {
  private int x;
  private int y;
  private int w;
  private int h;

  @Override
  public String id() {
    return "maps";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.maps";
  }

  @Override
  public Glyph glyph() {
    return Glyph.MAP;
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
