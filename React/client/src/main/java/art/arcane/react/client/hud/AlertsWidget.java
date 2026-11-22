package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Open incidents. Shows only while one is open, and not at all when the STRIP monitor carries them inline. Each alert
 * takes a title and a detail line; spare height wraps the details onto more lines, and alerts that do not fit drop
 * from the bottom. A one-line box runs title and detail together.
 */
public final class AlertsWidget extends BaseWidget {
  private static final int NATURAL_W = 120;
  private static final int ROW = 20;
  private static final int TITLE = 10;
  private static final int LINE = 8;
  private static final int GAP = 2;
  private static final int EDGE = 4;
  private static final int TEXT_X = 15;

  private final String title = Lang.get("react.client.hud.widget.alerts");
  private final List<String> lines = new ArrayList<>();
  private final String[] titles = new String[AlertBoard.MAX];
  private final int[] firstLine = new int[AlertBoard.MAX + 1];
  private int shown;
  private long laidRevision = Long.MIN_VALUE;
  private int laidW = -1;
  private int laidH = -1;
  private Style laidStyle;

  public AlertsWidget(HudWidgetSpec spec) {
    super(spec);
  }

  @Override
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    AlertBoard board = frame.data().alerts();
    if (!frame.editing() && (!board.active() || frame.alertsInline())) {
      out.set(0, 0);
      return;
    }
    super.measure(draw, frame, out);
  }

  @Override
  protected int naturalWidth(UiDraw draw, HudFrame frame) {
    return NATURAL_W;
  }

  @Override
  protected int naturalHeight(UiDraw draw, HudFrame frame, int width) {
    return 2 * EDGE + Math.max(1, frame.data().alerts().count()) * ROW;
  }

  @Override
  public void minimum(Style style, Size out) {
    out.set(64, 14);
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    AlertBoard board = frame.data().alerts();
    int w = size.width;
    int h = size.height;
    int edge = board.active() ? frame.fade(or(board.color(0), Tokens.WARN)) : theme.dim();
    draw.fill(0, 0, w, h, theme.panel());
    draw.hairlineH(0, w, 0, edge);
    draw.hairlineH(0, w, h - 1, edge);
    draw.hairlineV(0, 0, h, edge);
    draw.hairlineV(w - 1, 0, h, edge);
    if (!board.active()) {
      draw.text(title, 8, (h - UiFont.BODY.size()) / 2, theme.dim(), UiFont.BODY, true);
      return;
    }
    layout(draw, board, w, h, frame.look().style());
    if (h < 2 * EDGE + TITLE + LINE) {
      int color = frame.fade(or(board.color(0), Tokens.WARN));
      int y = (h - UiFont.BODY.size()) / 2;
      draw.fill(8, y + 3, 11, y + 6, color);
      draw.text(titles[0], TEXT_X, y, color, UiFont.BODY, true);
      if (firstLine[1] > firstLine[0]) {
        int x = TEXT_X + draw.textWidth(titles[0], UiFont.BODY, true) + 6;
        draw.text(lines.get(firstLine[0]), x, y + 2, theme.sub(), UiFont.CAPTION);
      }
      return;
    }
    int y = EDGE;
    for (int index = 0; index < shown; index++) {
      int color = frame.fade(or(board.color(index), Tokens.WARN));
      draw.fill(8, y + 4, 11, y + 7, color);
      draw.text(titles[index], TEXT_X, y + 1, color, UiFont.BODY, true);
      y += TITLE + 1;
      for (int line = firstLine[index]; line < firstLine[index + 1]; line++) {
        draw.text(lines.get(line), TEXT_X, y, theme.sub(), UiFont.CAPTION);
        y += LINE;
      }
      y += GAP;
    }
  }

  @Override
  public Set<String> samplers() {
    return Set.of();
  }

  /**
   * Splits the box between the alerts when the board, the size or the style changes: every alert that fits gets its
   * title and one detail line first, then spare lines go to the details in order.
   */
  private void layout(UiDraw draw, AlertBoard board, int w, int h, Style style) {
    if (board.revision() == laidRevision && w == laidW && h == laidH && style == laidStyle) {
      return;
    }
    laidRevision = board.revision();
    laidW = w;
    laidH = h;
    laidStyle = style;
    lines.clear();
    int width = w - TEXT_X - 6;
    if (h < 2 * EDGE + TITLE + LINE) {
      shown = 1;
      titles[0] = fit(draw, board.title(0), width, UiFont.BODY, true);
      int rest = width - draw.textWidth(titles[0], UiFont.BODY, true) - 6;
      firstLine[0] = 0;
      if (rest >= 24) {
        lines.add(fit(draw, board.detail(0), rest, UiFont.CAPTION, false));
      }
      firstLine[1] = lines.size();
      return;
    }
    int budget = h - 2 * EDGE;
    int count = Math.max(1, Math.min(board.count(), (budget + GAP) / (TITLE + 1 + LINE + GAP)));
    int spare = (budget - count * (TITLE + 1 + GAP) + GAP) / LINE;
    int[] wanted = new int[count];
    List<List<String>> wrapped = new ArrayList<>(count);
    for (int index = 0; index < count; index++) {
      titles[index] = fit(draw, board.title(index), width, UiFont.BODY, true);
      List<String> detail = wrap(draw, board.detail(index), width, UiFont.CAPTION);
      wrapped.add(detail);
      wanted[index] = Math.min(1, detail.size());
      spare -= wanted[index];
    }
    for (int index = 0; index < count && spare > 0; index++) {
      int more = Math.min(spare, wrapped.get(index).size() - wanted[index]);
      wanted[index] += more;
      spare -= more;
    }
    for (int index = 0; index < count; index++) {
      firstLine[index] = lines.size();
      List<String> detail = wrapped.get(index);
      for (int line = 0; line < wanted[index]; line++) {
        boolean cut = line == wanted[index] - 1 && wanted[index] < detail.size();
        lines.add(cut ? fit(draw, detail.get(line) + " " + detail.get(line + 1), width, UiFont.CAPTION, false)
            : detail.get(line));
      }
    }
    firstLine[count] = lines.size();
    shown = count;
  }
}
