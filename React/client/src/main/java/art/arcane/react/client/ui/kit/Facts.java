package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;

/**
 * Read-only label and value lines at {@link Tokens#ROW_FACT} pitch: the label at the left in {@code theme.sub}, the
 * value right-aligned. A status colour always comes with its glyph. Set the lines when data arrives.
 */
public final class Facts extends Component {
  private static final int GLYPH = 6;
  private final List<String> labels = new ArrayList<>();
  private final List<String> values = new ArrayList<>();
  private final List<Integer> statuses = new ArrayList<>();
  private final TextFit fit = new TextFit();
  private int reserved;

  public void clear() {
    labels.clear();
    values.clear();
    statuses.clear();
  }

  public void add(String label, String value) {
    add(label, value, 0);
  }

  public void add(String label, String value, int statusArgb) {
    labels.add(label == null ? "" : label);
    values.add(value == null || value.isEmpty() ? Tokens.MISSING : value);
    statuses.add(statusArgb);
  }

  public int size() {
    return labels.size();
  }

  /** Keeps room for {@code rows} lines whether or not they are filled. */
  public void reserve(int rows) {
    reserved = rows;
  }

  public int height() {
    return Math.max(reserved, labels.size()) * Tokens.ROW_FACT;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int rows = Math.min(labels.size(), h / Tokens.ROW_FACT);
    for (int index = 0; index < rows; index++) {
      int top = y + index * Tokens.ROW_FACT;
      int status = statuses.get(index);
      String value = values.get(index);
      int valueW = draw.textWidth(value, UiFont.BODY, context.skin().strongValues());
      int right = x + w - Tokens.GRID;
      draw.text(value, right - valueW, top + (Tokens.ROW_FACT - UiFont.BODY.size()) / 2,
          status != 0 ? status : theme.text(), UiFont.BODY, context.skin().strongValues());
      if (status != 0) {
        Glyph glyph = status == Tokens.BAD ? Glyph.BAD : status == Tokens.WARN ? Glyph.WARN : Glyph.GOOD;
        draw.glyph(glyph, right - valueW - GLYPH - 2, top + (Tokens.ROW_FACT - GLYPH) / 2, GLYPH, status);
      }
      String label = fit.fit(draw, index, labels.get(index), Math.max(0, w - valueW - 4 * Tokens.GRID - GLYPH),
          UiFont.CAPTION, false);
      draw.text(label, x + Tokens.GRID, top + (Tokens.ROW_FACT - UiFont.CAPTION.size()) / 2, theme.sub(),
          UiFont.CAPTION);
    }
  }
}
