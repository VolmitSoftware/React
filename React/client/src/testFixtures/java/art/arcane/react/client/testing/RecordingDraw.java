package art.arcane.react.client.testing;

import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws through to another {@link UiDraw} and keeps every string drawn. Text measures {@code widen} times wider than
 * the target, so layouts can be checked against families that draw wider than the software canvas.
 */
public final class RecordingDraw implements UiDraw {
  private final UiDraw target;
  private final double widen;
  private final List<String> texts = new ArrayList<>();

  public RecordingDraw(UiDraw target, double widen) {
    this.target = target;
    this.widen = widen;
  }

  @Override
  public int width() {
    return target.width();
  }

  @Override
  public int height() {
    return target.height();
  }

  @Override
  public double guiScale() {
    return target.guiScale();
  }

  @Override
  public void fill(int left, int top, int right, int bottom, int argb) {
    target.fill(left, top, right, bottom, argb);
  }

  @Override
  public void hairlineH(int x0, int x1, int y, int argb) {
    target.hairlineH(x0, x1, y, argb);
  }

  @Override
  public void hairlineV(int x, int y0, int y1, int argb) {
    target.hairlineV(x, y0, y1, argb);
  }

  @Override
  public void text(String text, int x, int y, int argb, UiFont font, boolean strong) {
    texts.add(text);
    target.text(text, x, y, argb, font, strong);
  }

  @Override
  public int textWidth(String text, UiFont font, boolean strong) {
    return (int) Math.ceil(target.textWidth(text, font, strong) * widen);
  }

  @Override
  public int lineHeight(UiFont font) {
    return target.lineHeight(font);
  }

  @Override
  public void blit(UiSurface surface, int x, int y, int w, int h, float alpha) {
    target.blit(surface, x, y, w, h, alpha);
  }

  @Override
  public void pushScissor(int left, int top, int right, int bottom) {
    target.pushScissor(left, top, right, bottom);
  }

  @Override
  public void popScissor() {
    target.popScissor();
  }

  @Override
  public void pushPose() {
    target.pushPose();
  }

  @Override
  public void popPose() {
    target.popPose();
  }

  @Override
  public void translate(float x, float y) {
    target.translate(x, y);
  }

  @Override
  public void scale(float factor) {
    target.scale(factor);
  }

  @Override
  public void item(String itemId, int x, int y, int size) {
    target.item(itemId, x, y, size);
  }

  @Override
  public void entity(String entityTypeId, int x, int y, int size) {
    target.entity(entityTypeId, x, y, size);
  }

  @Override
  public void block(String blockId, int x, int y, int size) {
    target.block(blockId, x, y, size);
  }

  @Override
  public void ownerIcon(String ownerId, int x, int y, int size) {
    target.ownerIcon(ownerId, x, y, size);
  }

  /** Every string drawn since the last {@link #clear()}. */
  public List<String> texts() {
    return texts;
  }

  public void clear() {
    texts.clear();
  }
}
