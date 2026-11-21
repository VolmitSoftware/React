package art.arcane.react.client.ui;

/** A draw that records counts and nothing else, so allocation tests see only the code under test. */
public final class NullDraw implements UiDraw {
  private final int width;
  private final int height;
  private final double scale;
  public int fills;
  public int blits;
  public int texts;
  public int scissorDepth;
  public int maxScissorDepth;
  public int poseDepth;

  public NullDraw(int width, int height, double scale) {
    this.width = width;
    this.height = height;
    this.scale = scale;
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
    return scale;
  }

  @Override
  public void fill(int left, int top, int right, int bottom, int argb) {
    fills++;
  }

  @Override
  public void hairlineH(int x0, int x1, int y, int argb) {
    fills++;
  }

  @Override
  public void hairlineV(int x, int y0, int y1, int argb) {
    fills++;
  }

  @Override
  public void text(String text, int x, int y, int argb, UiFont font, boolean strong) {
    texts++;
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
    blits++;
  }

  @Override
  public void pushScissor(int left, int top, int right, int bottom) {
    scissorDepth++;
    maxScissorDepth = Math.max(maxScissorDepth, scissorDepth);
  }

  @Override
  public void popScissor() {
    scissorDepth--;
  }

  @Override
  public void pushPose() {
    poseDepth++;
  }

  @Override
  public void popPose() {
    poseDepth--;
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
