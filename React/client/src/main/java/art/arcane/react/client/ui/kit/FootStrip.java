package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;

/**
 * The inspector of a NAV and STAGE split: up to three {@link Tokens#ROW_FACT} rows across the stage foot, its height
 * reserved whether or not anything is hovered. Facts flow left to right in equal cells, then down. Values are never
 * cut: the strip uses fewer cells per row until every value fits beside at least a few letters of its label, and drops
 * the trailing facts that no longer have a row. Labels give way first to their compact form, then to an ellipsis.
 */
public final class FootStrip extends Component {
  public static final int ROWS = 3;
  public static final int HEIGHT = ROWS * Tokens.ROW_FACT;
  private static final int CELLS = 4;
  /** Letters of a label kept before the ellipsis when a cell is tight. */
  private static final int LABEL_LETTERS = 3;
  private final List<String> labels = new ArrayList<>();
  private final List<String> compacts = new ArrayList<>();
  private final List<String> values = new ArrayList<>();
  private final TextFit fit = new TextFit();
  private int factRows = ROWS;
  private boolean dirty = true;
  private int laidW = -1;
  private ClientLook laidLook;
  private UiDraw laidDraw;
  private int cells = CELLS;
  private int[] valueW = new int[0];
  private String[] shownLabels = new String[0];

  public void clear() {
    labels.clear();
    compacts.clear();
    values.clear();
    dirty = true;
  }

  public void add(String label, String value) {
    add(label, label, value);
  }

  /** A fact whose label has a shorter form for tight cells. */
  public void add(String label, String compact, String value) {
    labels.add(label == null ? "" : label);
    compacts.add(compact == null || compact.isEmpty() ? label == null ? "" : label : compact);
    values.add(value == null || value.isEmpty() ? Tokens.MISSING : value);
    dirty = true;
  }

  /** The rows facts may use from the top of the strip; the rest belongs to the caller. */
  public void factRows(int rows) {
    int next = Math.max(1, Math.min(ROWS, rows));
    if (next != factRows) {
      factRows = next;
      dirty = true;
    }
  }

  /** Facts per row in the last layout. */
  public int cells() {
    return cells;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    context.skin().pane(draw, x, y, w, h, theme, PaneRole.STRIP);
    layout(draw);
    int cellW = Math.max(1, w / cells);
    int count = Math.min(labels.size(), rows() * cells);
    for (int index = 0; index < count; index++) {
      int cellX = x + (index % cells) * cellW;
      int top = y + (index / cells) * Tokens.ROW_FACT;
      draw.text(shownLabels[index], cellX + Tokens.GRID, top + (Tokens.ROW_FACT - UiFont.CAPTION.size()) / 2,
          theme.sub(), UiFont.CAPTION);
      draw.text(values.get(index), cellX + cellW - Tokens.GRID - valueW[index],
          top + (Tokens.ROW_FACT - UiFont.BODY.size()) / 2, theme.text(), UiFont.BODY, true);
    }
  }

  private int rows() {
    return Math.max(1, Math.min(factRows, h / Tokens.ROW_FACT));
  }

  /** Picks the cell count and each label's shown form when the facts, the width or the look changed. */
  private void layout(UiDraw draw) {
    ClientLook look = Tokens.current();
    if (!dirty && laidW == w && laidLook == look && laidDraw == draw) {
      return;
    }
    dirty = false;
    laidW = w;
    laidLook = look;
    laidDraw = draw;
    int count = labels.size();
    if (valueW.length < count) {
      valueW = new int[count];
      shownLabels = new String[count];
    }
    for (int index = 0; index < count; index++) {
      valueW[index] = draw.textWidth(values.get(index), UiFont.BODY, true);
    }
    int rows = rows();
    cells = cells(draw, rows, count);
    int cellW = Math.max(1, w / cells);
    for (int index = 0; index < Math.min(count, rows * cells); index++) {
      int room = Math.max(0, cellW - valueW[index] - 3 * Tokens.GRID);
      String label = labels.get(index);
      String compact = compacts.get(index);
      String chosen = draw.textWidth(label, UiFont.CAPTION, false) <= room ? label : compact;
      shownLabels[index] = fit.fit(draw, index, chosen, room, UiFont.CAPTION, false);
    }
  }

  /**
   * The most cells per row that still shows every fact with its full label, else with its compact label, else with a
   * few letters of it. When no count shows every fact, the most cells that keep a few letters, dropping trailing facts.
   */
  private int cells(UiDraw draw, int rows, int count) {
    for (int tier = 0; tier < 3; tier++) {
      for (int candidate = CELLS; candidate >= 1; candidate--) {
        if (rows * candidate >= count && fits(draw, candidate, rows, count, tier)) {
          return candidate;
        }
      }
    }
    for (int candidate = CELLS; candidate > 1; candidate--) {
      if (fits(draw, candidate, rows, count, 2)) {
        return candidate;
      }
    }
    return 1;
  }

  /**
   * True when every fact shown at {@code candidate} cells per row keeps its whole value beside its full label (tier 0),
   * its compact label (tier 1) or a few letters of that (tier 2).
   */
  private boolean fits(UiDraw draw, int candidate, int rows, int count, int tier) {
    int cellW = w / candidate;
    for (int index = 0; index < Math.min(count, rows * candidate); index++) {
      String label = tier == 0 ? labels.get(index) : compacts.get(index);
      int labelW = label.isEmpty() ? 0 : draw.textWidth(label, UiFont.CAPTION, false);
      if (tier == 2 && !label.isEmpty()) {
        labelW = Math.min(labelW, draw.textWidth(label.substring(0, Math.min(LABEL_LETTERS, label.length()))
            + TextFit.ELLIPSIS, UiFont.CAPTION, false));
      }
      if (valueW[index] + labelW + 3 * Tokens.GRID > cellW) {
        return false;
      }
    }
    return true;
  }
}
