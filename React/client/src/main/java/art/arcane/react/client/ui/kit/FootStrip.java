package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;

/**
 * The inspector of a NAV and STAGE split: three {@link Tokens#ROW_FACT} rows across the stage foot, its height reserved
 * whether or not anything is hovered. Facts flow left to right in equal cells, then down.
 */
public final class FootStrip extends Component {
  public static final int ROWS = 3;
  public static final int HEIGHT = ROWS * Tokens.ROW_FACT;
  private static final int CELLS = 4;
  private final List<String> labels = new ArrayList<>();
  private final List<String> values = new ArrayList<>();
  private final TextFit fit = new TextFit();

  public void clear() {
    labels.clear();
    values.clear();
  }

  public void add(String label, String value) {
    labels.add(label == null ? "" : label);
    values.add(value == null || value.isEmpty() ? Tokens.MISSING : value);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    context.skin().pane(draw, x, y, w, h, theme, PaneRole.STRIP);
    int cellW = Math.max(1, w / CELLS);
    int count = Math.min(labels.size(), ROWS * CELLS);
    for (int index = 0; index < count; index++) {
      int cellX = x + (index % CELLS) * cellW;
      int top = y + (index / CELLS) * Tokens.ROW_FACT;
      String label = fit.fit(draw, index * 2, labels.get(index), cellW / 2 - Tokens.GRID, UiFont.CAPTION, false);
      draw.text(label, cellX + Tokens.GRID, top + (Tokens.ROW_FACT - UiFont.CAPTION.size()) / 2, theme.sub(),
          UiFont.CAPTION);
      String value = fit.fit(draw, index * 2 + 1, values.get(index), cellW / 2 - Tokens.GRID, UiFont.BODY, true);
      int valueW = draw.textWidth(value, UiFont.BODY, true);
      draw.text(value, cellX + cellW - Tokens.GRID - valueW, top + (Tokens.ROW_FACT - UiFont.BODY.size()) / 2,
          theme.text(), UiFont.BODY, true);
    }
  }
}
