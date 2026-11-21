package art.arcane.react.client.testing;

import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

/** A {@link UiDraw} that draws nothing and measures text by length, for logic and allocation tests. */
public final class NullDraw implements UiDraw {
  private final int width;
  private final int height;

  public NullDraw(int width, int height) {
    this.width = width;
    this.height = height;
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
    return 2.0;
  }

  @Override
  public void fill(int left, int top, int right, int bottom, int argb) {
  }

  @Override
  public void hairlineH(int x0, int x1, int y, int argb) {
  }

  @Override
  public void hairlineV(int x, int y0, int y1, int argb) {
  }

  @Override
  public void text(String text, int x, int y, int argb, UiFont font, boolean strong) {
  }

  @Override
  public int textWidth(String text, UiFont font, boolean strong) {
    return text.length() * (font.size() / 2 + 1);
  }

  @Override
  public int lineHeight(UiFont font) {
    return font.size();
  }

  @Override
  public void blit(UiSurface surface, int x, int y, int w, int h, float alpha) {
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
  }

  @Override
  public void entity(String entityTypeId, int x, int y, int size) {
  }

  @Override
  public void block(String blockId, int x, int y, int size) {
  }

  @Override
  public void ownerIcon(String ownerId, int x, int y, int size) {
  }
}
