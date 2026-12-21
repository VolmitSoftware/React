package art.arcane.react.client.testing;

import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A {@link UiDraw} over an ARGB image, {@code scale} physical pixels per GUI unit, with the bundled TTFs through AWT.
 * Game media (items, entities, blocks, owner logos) draw as labelled theme squares.
 */
public final class SoftwareDraw implements UiDraw {
  private static final Map<String, String> FONT_FILES = Map.of(
      "wire", "chakra_petch_regular", "wire_strong", "chakra_petch_semibold", "wire_hero", "chakra_petch_semibold",
      "strip", "saira_semi_condensed_regular", "strip_strong", "saira_semi_condensed_semibold",
      "strip_hero", "saira_semi_condensed_semibold",
      "slab", "rajdhani_medium", "slab_strong", "rajdhani_semibold", "slab_hero", "rajdhani_regular");
  private static final Map<String, Font> FONTS = new HashMap<>();

  private final int width;
  private final int height;
  private final double scale;
  private final BufferedImage image;
  private final Graphics2D graphics;
  private final Deque<AffineTransform> poses = new ArrayDeque<>();
  private final Deque<Shape> clips = new ArrayDeque<>();
  private static final FontRenderContext METRICS = new FontRenderContext(null, true, true);

  public SoftwareDraw(int width, int height, double scale) {
    this.width = width;
    this.height = height;
    this.scale = scale;
    this.image = new BufferedImage((int) Math.ceil(width * scale), (int) Math.ceil(height * scale), BufferedImage.TYPE_INT_ARGB);
    this.graphics = image.createGraphics();
    graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    graphics.scale(scale, scale);
  }

  public BufferedImage image() {
    return image;
  }

  public void dispose() {
    graphics.dispose();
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
    if (right <= left || bottom <= top) {
      return;
    }
    graphics.setColor(new Color(argb, true));
    graphics.fillRect(left, top, right - left, bottom - top);
  }

  @Override
  public void hairlineH(int x0, int x1, int y, int argb) {
    Point2D start = graphics.getTransform().transform(new Point2D.Double(Math.min(x0, x1), y), null);
    Point2D end = graphics.getTransform().transform(new Point2D.Double(Math.max(x0, x1), y), null);
    device(argb, (int) Math.round(start.getX()), (int) Math.round(start.getY()),
        (int) Math.round(end.getX() - start.getX()), 1);
  }

  @Override
  public void hairlineV(int x, int y0, int y1, int argb) {
    Point2D start = graphics.getTransform().transform(new Point2D.Double(x, Math.min(y0, y1)), null);
    Point2D end = graphics.getTransform().transform(new Point2D.Double(x, Math.max(y0, y1)), null);
    device(argb, (int) Math.round(start.getX()), (int) Math.round(start.getY()), 1,
        (int) Math.round(end.getY() - start.getY()));
  }

  @Override
  public void text(String text, int x, int y, int argb, UiFont font, boolean strong) {
    Font face = face(font, strong);
    graphics.setFont(face);
    graphics.setColor(new Color(argb, true));
    graphics.drawString(text, (float) x, (float) (y + face.getLineMetrics(text, METRICS).getAscent()));
  }

  @Override
  public int textWidth(String text, UiFont font, boolean strong) {
    return measureText(text, font, strong);
  }

  /** The same bundled font metrics for layout checks that don't need a backing image. */
  public static int measureText(String text, UiFont font, boolean strong) {
    return (int) Math.ceil(face(font, strong).getStringBounds(text, METRICS).getWidth());
  }

  @Override
  public int lineHeight(UiFont font) {
    return font.size();
  }

  @Override
  public void blit(UiSurface surface, int x, int y, int w, int h, float alpha) {
    BufferedImage pixels = new BufferedImage(surface.pixelWidth(), surface.pixelHeight(), BufferedImage.TYPE_INT_ARGB);
    pixels.setRGB(0, 0, surface.pixelWidth(), surface.pixelHeight(), surface.pixels(), 0, surface.pixelWidth());
    Composite previous = graphics.getComposite();
    graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.0F, Math.min(1.0F, alpha))));
    graphics.drawImage(pixels, x, y, w, h, null);
    graphics.setComposite(previous);
  }

  @Override
  public void pushScissor(int left, int top, int right, int bottom) {
    clips.push(graphics.getClip() == null ? new Rectangle(0, 0, width, height) : graphics.getClip());
    graphics.clipRect(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
  }

  @Override
  public void popScissor() {
    graphics.setClip(clips.isEmpty() ? null : clips.pop());
  }

  @Override
  public void pushPose() {
    poses.push(graphics.getTransform());
  }

  @Override
  public void popPose() {
    if (!poses.isEmpty()) {
      graphics.setTransform(poses.pop());
    }
  }

  @Override
  public void translate(float x, float y) {
    graphics.translate(x, y);
  }

  @Override
  public void scale(float factor) {
    graphics.scale(factor, factor);
  }

  @Override
  public void item(String itemId, int x, int y, int size) {
    labelled(itemId, x, y, size);
  }

  @Override
  public void entity(String entityTypeId, int x, int y, int size) {
    labelled(entityTypeId, x, y, size);
  }

  @Override
  public void block(String blockId, int x, int y, int size) {
    labelled(blockId, x, y, size);
  }

  @Override
  public void ownerIcon(String ownerId, int x, int y, int size) {
    labelled(ownerId, x, y, size);
  }

  private void labelled(String id, int x, int y, int size) {
    Theme theme = Tokens.current().theme();
    fill(x, y, x + size, y + size, theme.dim());
    hairlineH(x, x + size, y, theme.line());
    hairlineH(x, x + size, y + size - 1, theme.line());
    hairlineV(x, y, y + size, theme.line());
    hairlineV(x + size - 1, y, y + size, theme.line());
    String path = id.substring(id.indexOf(':') + 1);
    String label = path.substring(0, Math.min(2, path.length())).toUpperCase(Locale.ROOT);
    int textWidth = textWidth(label, UiFont.CAPTION, true);
    text(label, x + (size - textWidth) / 2, y + (size - UiFont.CAPTION.size()) / 2, theme.text(), UiFont.CAPTION, true);
  }

  private void device(int argb, int x, int y, int w, int h) {
    AffineTransform transform = graphics.getTransform();
    graphics.setTransform(new AffineTransform());
    graphics.setColor(new Color(argb, true));
    graphics.fillRect(x, y, Math.max(1, w), Math.max(1, h));
    graphics.setTransform(transform);
  }

  private static Font face(UiFont font, boolean strong) {
    Style style = Tokens.current().style();
    String id = style.font(font, strong);
    String file = FONT_FILES.get(id.substring(id.indexOf(':') + 1));
    Font base;
    synchronized (FONTS) {
      base = FONTS.computeIfAbsent(file, SoftwareDraw::load);
    }
    return base.deriveFont((float) font.size());
  }

  private static Font load(String file) {
    String resource = "/assets/react/font/" + file + ".ttf";
    try (InputStream stream = SoftwareDraw.class.getResourceAsStream(resource)) {
      if (stream == null) {
        throw new IllegalStateException("missing " + resource);
      }
      return Font.createFont(Font.TRUETYPE_FONT, stream);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    } catch (FontFormatException exception) {
      throw new IllegalStateException("unreadable " + resource, exception);
    }
  }
}
