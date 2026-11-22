package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Set;

/**
 * The costliest mods or plugins with their share of the measured time: as many rows as the box holds, in more
 * columns when it is wide; narrow columns drop the icons.
 */
public final class OwnersWidget extends BaseWidget {
  private static final int NATURAL_W = 136;
  private static final int ROW = 15;
  private static final int HEADER = 12;
  private static final int NATURAL_ROWS = 5;
  private static final int GAP = 10;
  private static final int COLUMN_W = 115;
  private static final int MAX_COLUMNS = 3;

  private final String unit = Lang.get("react.client.hud.unit.ms_per_second");
  private final String mods = Lang.get("react.client.hud.owners.mod");
  private final String plugins = Lang.get("react.client.hud.owners.plugin");
  private final String[] fitted = new String[OwnerBoard.MAX];
  private long fittedRevision = Long.MIN_VALUE;
  private int fittedWidth = -1;
  private Style fittedStyle;

  public OwnersWidget(HudWidgetSpec spec) {
    super(spec);
  }

  @Override
  protected int naturalWidth(UiDraw draw, HudFrame frame) {
    return NATURAL_W;
  }

  @Override
  protected int naturalHeight(UiDraw draw, HudFrame frame, int width) {
    int rows = Math.max(1, Math.min(NATURAL_ROWS, frame.data().owners().count()));
    return Tokens.PAD * 2 + HEADER + rows * ROW - 3;
  }

  @Override
  public void minimum(Style style, Size out) {
    out.set(64, 24);
  }

  /** Rows that fit a box {@code h} high with padding {@code pad}. */
  static int rows(int h, int pad) {
    return Math.max(0, (h - 2 * pad - HEADER + 3) / ROW);
  }

  /** Columns for {@code count} owners in {@code rows} rows across {@code inner} units, when wide and needed. */
  static int columns(int inner, int rows, int count) {
    if (rows <= 0 || rows >= count) {
      return 1;
    }
    int fit = Math.max(1, Math.min(MAX_COLUMNS, (inner + GAP) / (COLUMN_W + GAP)));
    return Math.min(fit, (count + rows - 1) / rows);
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    OwnerBoard board = data.owners();
    int w = size.width;
    int h = size.height;
    frame.look().style().skin().frame(draw, 0, 0, w, h, theme, FrameRole.HUD);
    int pad = GraphWidget.pad(w, h);
    int inner = w - 2 * pad;
    int top = h - 2 * pad < HEADER + ROW - 3 ? (h - UiFont.CAPTION.size()) / 2 : pad;
    draw.text("Plugin".equals(data.ownerNoun()) ? plugins : mods, pad, top, theme.sub(), UiFont.CAPTION, true);
    int unitW = inner >= 100 ? draw.textWidth(unit, UiFont.CAPTION) + 3 : 0;
    if (unitW > 0) {
      right(draw, unit, w - pad, top, theme.sub(), UiFont.CAPTION, false);
    }
    right(draw, board.total(), w - pad - unitW, top, board.count() > 0 ? theme.text() : theme.dim(),
        UiFont.CAPTION, true);
    int rows = rows(h, pad);
    if (rows == 0) {
      return;
    }
    top = pad + HEADER;
    if (board.count() == 0) {
      draw.text(Tokens.MISSING, pad, top, theme.dim(), UiFont.BODY);
      return;
    }
    int columns = columns(inner, rows, board.count());
    int columnW = (inner - (columns - 1) * GAP) / columns;
    boolean icons = columnW >= 80;
    int nameX = icons ? 12 : 0;
    int shown = Math.min(board.count(), rows * columns);
    refit(draw, board, columnW - nameX - 30, frame.look().style());
    for (int index = 0; index < shown; index++) {
      int x = pad + (index / rows) * (columnW + GAP);
      int y = top + (index % rows) * ROW;
      if (icons) {
        draw.ownerIcon(board.id(index), x, y, 8);
      }
      draw.text(fitted[index], x + nameX, y, theme.text(), UiFont.BODY);
      right(draw, board.value(index), x + columnW, y + 1, theme.sub(), UiFont.CAPTION, false);
      int barY = y + 11;
      int barW = columnW - nameX;
      draw.fill(x + nameX, barY, x + columnW, barY + 1, theme.faint());
      draw.fill(x + nameX, barY, x + nameX + Math.round(barW * board.share(index)), barY + 1,
          frame.fade(Tokens.series(frame.look().theme(), index)));
    }
  }

  @Override
  public Set<String> samplers() {
    return Set.of();
  }

  private void refit(UiDraw draw, OwnerBoard board, int width, Style style) {
    if (board.revision() == fittedRevision && width == fittedWidth && style == fittedStyle) {
      return;
    }
    fittedRevision = board.revision();
    fittedWidth = width;
    fittedStyle = style;
    for (int index = 0; index < board.count(); index++) {
      fitted[index] = fit(draw, board.name(index), width, UiFont.BODY, false);
    }
  }
}
