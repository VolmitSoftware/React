package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Set;

/** Open incidents. Shows only while one is open, and not at all when the STRIP monitor carries them inline. */
public final class AlertsWidget extends BaseWidget {
  private static final int NATURAL_W = 120;
  private static final int ROW = 20;

  private final String title = Lang.get("react.client.hud.widget.alerts");
  private final String[] fitted = new String[AlertBoard.MAX];
  private long fittedRevision = Long.MIN_VALUE;
  private int fittedWidth = -1;
  private Style fittedStyle;

  public AlertsWidget(HudWidgetSpec spec) {
    super(spec);
  }

  @Override
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    AlertBoard board = frame.data().alerts();
    if (frame.editing()) {
      out.set(width(frame, NATURAL_W), 8 + Math.max(1, board.count()) * ROW);
    } else if (!board.active() || frame.alertsInline()) {
      out.set(0, 0);
    } else {
      out.set(width(frame, NATURAL_W), 8 + board.count() * ROW);
    }
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    AlertBoard board = frame.data().alerts();
    int edge = board.active() ? frame.fade(or(board.color(0), Tokens.WARN)) : theme.dim();
    draw.fill(0, 0, size.width, size.height, theme.panel());
    draw.hairlineH(0, size.width, 0, edge);
    draw.hairlineH(0, size.width, size.height - 1, edge);
    draw.hairlineV(0, 0, size.height, edge);
    draw.hairlineV(size.width - 1, 0, size.height, edge);
    if (!board.active()) {
      draw.text(title, 8, 4 + (ROW - UiFont.BODY.size()) / 2, theme.dim(), UiFont.BODY, true);
      return;
    }
    refit(draw, board, size.width - 22, frame.look().style());
    for (int index = 0; index < board.count(); index++) {
      int y = 4 + index * ROW;
      int color = frame.fade(or(board.color(index), Tokens.WARN));
      draw.fill(8, y + 4, 11, y + 7, color);
      draw.text(board.title(index), 15, y + 1, color, UiFont.BODY, true);
      draw.text(fitted[index], 15, y + 11, theme.sub(), UiFont.CAPTION);
    }
  }

  @Override
  public Set<String> samplers() {
    return Set.of();
  }

  private void refit(UiDraw draw, AlertBoard board, int width, Style style) {
    if (board.revision() == fittedRevision && width == fittedWidth && style == fittedStyle) {
      return;
    }
    fittedRevision = board.revision();
    fittedWidth = width;
    fittedStyle = style;
    for (int index = 0; index < board.count(); index++) {
      fitted[index] = fit(draw, board.detail(index), width, UiFont.CAPTION, false);
    }
  }
}
