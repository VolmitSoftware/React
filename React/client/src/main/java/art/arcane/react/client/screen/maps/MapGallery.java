package art.arcane.react.client.screen.maps;

import art.arcane.react.client.maps.MapEntry;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The gallery's cells and category heads in content coordinates. Columns fit the width and are evened so no row ends
 * with a straggler; every cell is a plate with a two-line label under it. Rebuilt only when the listing, the category
 * or the width changes.
 */
final class MapGallery {
  static final int THUMB = 64;
  static final int INSET = 2;
  static final int PLATE = THUMB + 2 * INSET;
  static final int GAP = Tokens.GUTTER;
  static final int LABEL = 20;
  static final int ROW_GAP = Tokens.GRID;
  static final int PITCH_X = PLATE + GAP;
  static final int PITCH_Y = PLATE + LABEL + ROW_GAP;
  static final int HEAD = Tokens.ROW;

  final List<Cell> cells = new ArrayList<>();
  final List<Head> heads = new ArrayList<>();
  int columns = 1;
  int height;

  /** How many plates fit across {@code width}. */
  static int fit(int width) {
    return Math.max(1, (width + GAP) / PITCH_X);
  }

  /** The column count for {@code count} cells when {@code fit} fit: the fewest rows, filled as evenly as can be. */
  static int even(int count, int fit) {
    if (count <= 0) {
      return Math.max(1, fit);
    }
    int rows = (count + fit - 1) / fit;
    return Math.max(1, (count + rows - 1) / rows);
  }

  /**
   * Lays out {@code entries} across {@code width}. With {@code grouped}, each category opens under its own head and all
   * groups share the fitted column count; otherwise the one group is evened.
   */
  void layout(UiDraw draw, List<MapEntry> entries, int width, boolean grouped) {
    cells.clear();
    heads.clear();
    int fit = fit(width);
    columns = grouped ? fit : even(entries.size(), fit);
    int top = 0;
    int column = 0;
    String category = null;
    for (MapEntry entry : entries) {
      if (grouped && !entry.category().equals(category)) {
        if (column > 0) {
          top += PITCH_Y;
          column = 0;
        }
        category = entry.category();
        heads.add(new Head(category.toUpperCase(Locale.ROOT), top));
        top += HEAD;
      }
      String[] lines = wrap(draw, entry.name(), PLATE);
      cells.add(new Cell(entry, column * PITCH_X, top, lines[0], lines[1]));
      column++;
      if (column == columns) {
        column = 0;
        top += PITCH_Y;
      }
    }
    height = column > 0 ? top + PLATE + LABEL : Math.max(0, top - ROW_GAP);
  }

  /** The index of the cell under content point {@code (px, py)}, or -1. */
  int at(double px, double py) {
    for (int index = 0; index < cells.size(); index++) {
      Cell cell = cells.get(index);
      if (px >= cell.x && px < cell.x + PLATE && py >= cell.y && py < cell.y + PLATE + LABEL) {
        return index;
      }
    }
    return -1;
  }

  /** The cell a grid step from {@code index}: {@code dx} columns and {@code dy} rows, staying on the nearest cell. */
  int step(int index, int dx, int dy) {
    if (cells.isEmpty()) {
      return -1;
    }
    if (index < 0 || index >= cells.size()) {
      return 0;
    }
    if (dx != 0) {
      return Math.max(0, Math.min(cells.size() - 1, index + dx));
    }
    Cell from = cells.get(index);
    int best = index;
    int bestScore = Integer.MAX_VALUE;
    for (int other = 0; other < cells.size(); other++) {
      Cell cell = cells.get(other);
      int rowDelta = cell.y - from.y;
      if (dy > 0 ? rowDelta <= 0 : rowDelta >= 0) {
        continue;
      }
      int score = Math.abs(rowDelta) * 4 + Math.abs(cell.x - from.x);
      if (score < bestScore) {
        bestScore = score;
        best = other;
      }
    }
    return best;
  }

  int indexOf(String rendererId) {
    for (int index = 0; index < cells.size(); index++) {
      if (cells.get(index).entry.id().equals(rendererId)) {
        return index;
      }
    }
    return -1;
  }

  /** {@code text} broken into two lines of at most {@code width}; the second is cut with an ellipsis. */
  static String[] wrap(UiDraw draw, String text, int width) {
    if (draw.textWidth(text, UiFont.CAPTION) <= width) {
      return new String[] {text, ""};
    }
    String[] words = text.split(" ");
    StringBuilder first = new StringBuilder();
    int used = 0;
    for (; used < words.length; used++) {
      String next = first.length() == 0 ? words[used] : first + " " + words[used];
      if (draw.textWidth(next, UiFont.CAPTION) > width) {
        break;
      }
      first.setLength(0);
      first.append(next);
    }
    if (first.length() == 0) {
      String cut = TextFit.cut(draw, text, width, UiFont.CAPTION, false);
      return new String[] {cut, ""};
    }
    StringBuilder rest = new StringBuilder();
    for (int index = used; index < words.length; index++) {
      if (rest.length() > 0) {
        rest.append(' ');
      }
      rest.append(words[index]);
    }
    return new String[] {first.toString(), TextFit.cut(draw, rest.toString(), width, UiFont.CAPTION, false)};
  }

  static final class Cell {
    final MapEntry entry;
    final int x;
    final int y;
    final String line1;
    final String line2;

    Cell(MapEntry entry, int x, int y, String line1, String line2) {
      this.entry = entry;
      this.x = x;
      this.y = y;
      this.line1 = line1;
      this.line2 = line2;
    }
  }

  static final class Head {
    final String text;
    final int y;

    Head(String text, int y) {
      this.text = text;
      this.y = y;
    }
  }
}
