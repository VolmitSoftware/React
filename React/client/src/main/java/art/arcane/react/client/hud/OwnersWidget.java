package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Set;

/** The five costliest mods or plugins, with their share of the measured time. */
public final class OwnersWidget extends BaseWidget {
  private static final int NATURAL_W = 136;
  private static final int ROW = 15;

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
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    int rows = Math.max(1, frame.data().owners().count());
    out.set(width(frame, NATURAL_W), Tokens.PAD * 2 + 12 + rows * ROW - 3);
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    OwnerBoard board = data.owners();
    frame.look().style().skin().frame(draw, 0, 0, size.width, size.height, theme, FrameRole.HUD);
    int pad = Tokens.PAD;
    int inner = size.width - 2 * pad;
    draw.text("Plugin".equals(data.ownerNoun()) ? plugins : mods, pad, pad, theme.sub(), UiFont.CAPTION, true);
    int unitW = draw.textWidth(unit, UiFont.CAPTION);
    right(draw, unit, size.width - pad, pad, theme.sub(), UiFont.CAPTION, false);
    right(draw, board.total(), size.width - pad - unitW - 3, pad, board.count() > 0 ? theme.text() : theme.dim(),
        UiFont.CAPTION, true);
    int top = pad + 12;
    if (board.count() == 0) {
      draw.text(Tokens.MISSING, pad, top, theme.dim(), UiFont.BODY);
      return;
    }
    int nameW = inner - 12 - 30;
    refit(draw, board, nameW, frame.look().style());
    for (int index = 0; index < board.count(); index++) {
      int y = top + index * ROW;
      draw.ownerIcon(board.id(index), pad, y, 8);
      draw.text(fitted[index], pad + 12, y, theme.text(), UiFont.BODY);
      right(draw, board.value(index), size.width - pad, y + 1, theme.sub(), UiFont.CAPTION, false);
      int barY = y + 11;
      draw.fill(pad + 12, barY, pad + inner, barY + 1, theme.faint());
      draw.fill(pad + 12, barY, pad + 12 + Math.round((inner - 12) * board.share(index)), barY + 1,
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
