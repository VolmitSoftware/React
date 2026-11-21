package art.arcane.react.client.ui;

/**
 * Immediate drawing in GUI units. Text uses the family of {@link Tokens#current()}'s style. Platforms implement it over
 * the game's GUI renderer; tests use {@code SoftwareDraw}.
 */
public interface UiDraw {
  int width();

  int height();

  /** Physical pixels per GUI unit. */
  double guiScale();

  void fill(int left, int top, int right, int bottom, int argb);

  /** A line one physical pixel tall along the top of GUI row {@code y}. */
  void hairlineH(int x0, int x1, int y, int argb);

  /** A line one physical pixel wide along the left of GUI column {@code x}. */
  void hairlineV(int x, int y0, int y1, int argb);

  /** Draws {@code text} with its top-left corner at {@code x}, {@code y}. */
  void text(String text, int x, int y, int argb, UiFont font, boolean strong);

  default void text(String text, int x, int y, int argb, UiFont font) {
    text(text, x, y, argb, font, false);
  }

  int textWidth(String text, UiFont font, boolean strong);

  default int textWidth(String text, UiFont font) {
    return textWidth(text, font, false);
  }

  int lineHeight(UiFont font);

  /** Draws the whole surface stretched over the GUI rectangle. */
  void blit(UiSurface surface, int x, int y, int w, int h, float alpha);

  void pushScissor(int left, int top, int right, int bottom);

  void popScissor();

  void pushPose();

  void popPose();

  void translate(float x, float y);

  void scale(float factor);

  /** The item's real rendering, {@code size} GUI units square. */
  void item(String itemId, int x, int y, int size);

  /** The entity's spawn egg, a small live render, or a glyph, in that order of preference. */
  void entity(String entityTypeId, int x, int y, int size);

  /** The block's item rendering. */
  void block(String blockId, int x, int y, int size);

  /** The installed mod's logo, else a monogram tile in the active theme. */
  void ownerIcon(String ownerId, int x, int y, int size);

  default void glyph(Glyph glyph, int x, int y, int size, int argb) {
    GlyphPainter.paint(this, glyph, x, y, size, argb);
  }

  default void icon(Icon icon, int x, int y, int size, int argb) {
    switch (icon.kind()) {
      case ITEM:
        item(icon.id(), x, y, size);
        break;
      case ENTITY:
        entity(icon.id(), x, y, size);
        break;
      case BLOCK:
        block(icon.id(), x, y, size);
        break;
      case OWNER:
        ownerIcon(icon.id(), x, y, size);
        break;
      default:
        glyph(icon.glyph(), x, y, size, argb);
        break;
    }
  }
}
