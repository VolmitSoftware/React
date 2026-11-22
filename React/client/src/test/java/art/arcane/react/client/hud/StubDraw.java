package art.arcane.react.client.hud;

import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

/** A draw that records nothing but call counts; text is five units per character. */
final class StubDraw implements UiDraw {
  private final int width;
  private final int height;
  private final double guiScale;
  long calls;

  StubDraw(int width, int height) {
    this(width, height, 2.0);
  }

  StubDraw(int width, int height, double guiScale) {
    this.width = width;
    this.height = height;
    this.guiScale = guiScale;
  }

  @Override
  public int width() {
    return width;
  }

  @Override
  public int height() {
    return height;
  }

  @Override
  public double guiScale() {
    return guiScale;
  }

  @Override
  public void fill(int left, int top, int right, int bottom, int argb) {
    calls++;
  }

  @Override
  public void hairlineH(int x0, int x1, int y, int argb) {
    calls++;
  }

  @Override
  public void hairlineV(int x, int y0, int y1, int argb) {
    calls++;
  }

  @Override
  public void text(String text, int x, int y, int argb, UiFont font, boolean strong) {
    calls++;
  }

  @Override
  public int textWidth(String text, UiFont font, boolean strong) {
    return text.length() * 5;
  }

  @Override
  public int lineHeight(UiFont font) {
    return font.size();
  }

  @Override
  public void blit(UiSurface surface, int x, int y, int w, int h, float alpha) {
    calls++;
  }

  @Override
  public void pushScissor(int left, int top, int right, int bottom) {
  }

  @Override
  public void popScissor() {
  }

  @Override
  public void pushPose() {
  }

  @Override
  public void popPose() {
  }

  @Override
  public void translate(float x, float y) {
  }

  @Override
  public void scale(float factor) {
  }

  @Override
  public void item(String itemId, int x, int y, int size) {
    calls++;
  }

  @Override
  public void entity(String entityTypeId, int x, int y, int size) {
    calls++;
  }

  @Override
  public void block(String blockId, int x, int y, int size) {
    calls++;
  }

  @Override
  public void ownerIcon(String ownerId, int x, int y, int size) {
    calls++;
  }
}
