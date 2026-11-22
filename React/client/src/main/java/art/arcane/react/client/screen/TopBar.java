package art.arcane.react.client.screen;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Digits;
import art.arcane.react.client.ui.kit.Fade;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.Sparkline;

import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * The console's top bar: {@code REACT}, the place names, the vitals strip (TPS, tick time and its trace), the role and
 * the theme chip. Every slot is sized by {@link Reserve}, so the bar lays out the same in every skin and never moves
 * with its values. A narrow frame keeps the chip, then TPS, then the role, the tick time and last the trace; a compact
 * frame shows the places as glyphs with only the open one labelled.
 */
public final class TopBar extends Component {
  public static final String TPS = "ticks-per-second";
  public static final String TICK = "tick-time";
  private static final int PLACE_PAD = 6;
  private static final int GLYPH = 8;
  private static final int SWATCH = 10;
  private static final int SPARK_W = 40;
  private static final int VALUE_CELLS = 5;

  private final String titleText = Lang.get("react.client.console.title");
  private final String tpsUnit = Lang.get("react.client.console.unit.tps");
  private final String msUnit = Lang.get("react.client.console.unit.ms");
  private final String[] titles;
  private final Glyph[] glyphs;
  private final boolean[] locked;
  private final Fade[] hover;
  private final Fade chipHover = new Fade(Tokens.HOVER_MS);
  private final IntConsumer onPlace;
  private final Runnable onChip;
  private final Sparkline spark = new Sparkline();
  private final int[] placeX;
  private final int[] placeW;
  private final int titleW;
  private final int[] slotW;
  private final int roleW;
  private final int themeW;
  private final int valueW;
  private HudFeed feed;
  private boolean compact;
  private int selected = -1;
  private String roleText = "";
  private String themeText = "";
  private Theme chipTheme;
  private String tpsText = Tokens.MISSING;
  private String tickText = Tokens.MISSING;
  private int tpsArgb;
  private long tpsAt = Long.MIN_VALUE;
  private long tickAt = Long.MIN_VALUE;
  private boolean showTps;
  private boolean showTick;
  private boolean showSpark;
  private boolean showRole;
  private int tpsX;
  private int tickX;
  private int sparkX;
  private int roleX;
  private int chipX;
  private int chipW;
  private int laidW = -1;

  public TopBar(List<String> placeTitles, List<Glyph> placeGlyphs, IntConsumer onPlace, Runnable onChip) {
    int count = placeTitles.size();
    titles = new String[count];
    glyphs = placeGlyphs.toArray(new Glyph[0]);
    locked = new boolean[count];
    hover = new Fade[count];
    placeX = new int[count];
    placeW = new int[count];
    slotW = new int[count];
    for (int index = 0; index < count; index++) {
      titles[index] = placeTitles.get(index).toUpperCase(Locale.ROOT);
      hover[index] = new Fade(Tokens.HOVER_MS);
      slotW[index] = Reserve.text(titles[index]) + 2 * PLACE_PAD;
    }
    titleW = Reserve.text(titleText);
    int roles = 0;
    for (String role : new String[] {"viewer", "operator", "admin"}) {
      roles = Math.max(roles, Reserve.text(Lang.get("react.client.console.role." + role), UiFont.CAPTION));
    }
    roleW = roles;
    int themes = 0;
    for (Theme theme : Theme.ALL) {
      themes = Math.max(themes, Reserve.text(Lang.get("react.client.theme." + theme.id()), UiFont.CAPTION));
    }
    themeW = themes;
    valueW = Reserve.digits(VALUE_CELLS);
    this.onPlace = onPlace;
    this.onChip = onChip;
    spark.range(0.0F, Float.NaN);
    spark.rank(2);
  }

  /** The vitals source; null shows {@code --}. */
  public void feed(HudFeed value) {
    feed = value;
    spark.data(value == null ? null : value.history(TICK));
  }

  public void compact(boolean value) {
    if (value != compact) {
      compact = value;
      laidW = -1;
    }
  }

  public boolean compact() {
    return compact;
  }

  public void selected(int index) {
    if (index != selected) {
      selected = index;
      laidW = compact ? -1 : laidW;
    }
  }

  public void locked(int index, boolean value) {
    locked[index] = value;
  }

  public void role(String text) {
    roleText = text == null ? "" : text.toUpperCase(Locale.ROOT);
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    laidW = -1;
  }

  /** The hit rectangle of place {@code index}: x and width. */
  public int placeX(int index) {
    return placeX[index];
  }

  public int placeW(int index) {
    return placeW[index];
  }

  /** Which items fit, then where they go. */
  private void layout() {
    laidW = w;
    int cursor = x + Tokens.PAD + titleW + 2 * Tokens.PAD;
    for (int index = 0; index < titles.length; index++) {
      placeX[index] = cursor;
      placeW[index] = compact ? Tokens.TARGET + (index == selected ? Reserve.text(titles[index]) + PLACE_PAD : 0)
          : slotW[index];
      cursor += placeW[index] + (compact ? Tokens.GRID : 0);
    }
    int right = x + w - Tokens.PAD;
    chipW = SWATCH + Tokens.GRID + themeW;
    chipX = right - chipW;
    int room = chipX - Tokens.PAD - cursor;
    int tpsW = valueW + Tokens.GRID + Reserve.text(tpsUnit, UiFont.CAPTION);
    int tickW = valueW + Tokens.GRID + Reserve.text(msUnit, UiFont.CAPTION);
    showTps = room >= tpsW;
    room -= showTps ? tpsW + Tokens.PAD : 0;
    showRole = showTps && room >= roleW;
    room -= showRole ? roleW + Tokens.PAD : 0;
    showTick = showRole && !compact && room >= tickW;
    room -= showTick ? tickW + Tokens.PAD : 0;
    showSpark = showTick && room >= SPARK_W;
    int at = chipX - Tokens.PAD;
    if (showRole) {
      roleX = at - roleW;
      at = roleX - Tokens.PAD;
    }
    if (showSpark) {
      sparkX = at - SPARK_W;
      spark.bounds(sparkX, y + Tokens.GRID, SPARK_W, h - 2 * Tokens.GRID);
      at = sparkX - Tokens.PAD;
    }
    if (showTick) {
      tickX = at - tickW;
      at = tickX - Tokens.PAD;
    }
    if (showTps) {
      tpsX = at - tpsW;
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (laidW != w) {
      layout();
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    long now = context.nowMs();
    int bodyY = Chrome.middle(draw, y, h, UiFont.BODY);
    int captionY = Chrome.middle(draw, y, h, UiFont.CAPTION);
    draw.text(titleText, x + Tokens.PAD, bodyY, theme.text(), UiFont.BODY, true);
    for (int index = 0; index < titles.length; index++) {
      boolean isLocked = locked[index];
      boolean isSelected = index == selected;
      float lift = hover[index].update(now, !isLocked && inside(context.mouseX(), context.mouseY(), index));
      skin.place(draw, placeX[index], y, placeW[index], h, theme, lift, isSelected ? 1.0F : 0.0F, isLocked);
      int ink = isLocked ? theme.dim() : isSelected || lift > 0.5F ? theme.text() : theme.sub();
      if (compact) {
        Glyph glyph = isLocked ? Glyph.LOCK : glyphs[index];
        draw.glyph(glyph, placeX[index] + (Tokens.TARGET - GLYPH) / 2, y + (h - GLYPH) / 2, GLYPH, ink);
        if (isSelected) {
          draw.text(titles[index], placeX[index] + Tokens.TARGET, bodyY, ink, UiFont.BODY, true);
        }
        continue;
      }
      int labelX = placeX[index] + PLACE_PAD;
      if (isLocked) {
        draw.glyph(Glyph.LOCK, labelX - PLACE_PAD / 2, y + (h - GLYPH) / 2, GLYPH, ink);
        labelX += GLYPH;
      }
      draw.text(titles[index], labelX, bodyY, ink, UiFont.BODY, isSelected);
    }
    refreshVitals();
    if (showTps) {
      Digits.draw(draw, tpsText, tpsX + valueW, bodyY, tpsArgb == 0 ? theme.text() : tpsArgb, UiFont.BODY, true);
      draw.text(tpsUnit, tpsX + valueW + Tokens.GRID, captionY, theme.sub(), UiFont.CAPTION);
    }
    if (showTick) {
      Digits.draw(draw, tickText, tickX + valueW, bodyY, theme.text(), UiFont.BODY, false);
      draw.text(msUnit, tickX + valueW + Tokens.GRID, captionY, theme.sub(), UiFont.CAPTION);
    }
    if (showSpark) {
      spark.render(draw, context);
    }
    if (showRole) {
      draw.text(roleText, roleX + roleW - draw.textWidth(roleText, UiFont.CAPTION), captionY, theme.sub(),
          UiFont.CAPTION);
    }
    Theme look = Tokens.current().theme();
    if (look != chipTheme) {
      chipTheme = look;
      themeText = Lang.get("react.client.theme." + look.id()).toUpperCase(Locale.ROOT);
    }
    float chipLift = chipHover.update(now, context.mouseX() >= chipX && context.mouseX() < chipX + chipW
        && context.mouseY() >= y && context.mouseY() < y + h);
    if (chipLift > 0.0F) {
      draw.fill(chipX - Tokens.GRID / 2, y + 2, chipX + chipW + Tokens.GRID / 2, y + h - 2,
          Chrome.fade(theme.faint(), chipLift));
    }
    int swatchY = y + (h - SWATCH) / 2;
    draw.fill(chipX, swatchY, chipX + SWATCH, swatchY + SWATCH, theme.line());
    Chrome.outline(draw, chipX, swatchY, SWATCH, SWATCH, theme.dim());
    draw.text(themeText, chipX + SWATCH + Tokens.GRID, captionY, chipLift > 0.5F ? theme.text() : theme.sub(),
        UiFont.CAPTION);
  }

  /** Reformats the vitals only when a new sample arrived, so a steady frame allocates nothing. */
  private void refreshVitals() {
    if (feed == null) {
      return;
    }
    HudFeed.Sample tps = feed.value(TPS);
    if (tps.atMs != tpsAt) {
      tpsAt = tps.atMs;
      tpsText = tps.available ? String.format(Locale.ROOT, "%.1f", tps.value) : Tokens.MISSING;
      tpsArgb = !tps.available ? 0 : tps.value >= Tokens.TPS_WARN ? Tokens.GOOD
          : tps.value >= Tokens.TPS_BAD ? Tokens.WARN : Tokens.BAD;
    }
    HudFeed.Sample tick = feed.value(TICK);
    if (tick.atMs != tickAt) {
      tickAt = tick.atMs;
      tickText = tick.available ? millis(tick.value) : Tokens.MISSING;
    }
  }

  static String millis(float value) {
    if (value < 10.0F) {
      return String.format(Locale.ROOT, "%.2f", value);
    }
    return value < 100.0F ? String.format(Locale.ROOT, "%.1f", value) : String.format(Locale.ROOT, "%.0f", value);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!pressedInside(event)) {
      return false;
    }
    for (int index = 0; index < titles.length; index++) {
      if (inside(event.x(), event.y(), index)) {
        if (!locked[index]) {
          onPlace.accept(index);
        }
        return true;
      }
    }
    if (event.x() >= chipX - Tokens.GRID && event.x() < chipX + Math.max(chipW, Tokens.TARGET)) {
      onChip.run();
    }
    return true;
  }

  @Override
  public void close() {
    spark.close();
  }

  private boolean inside(double px, double py, int index) {
    return index < placeX.length && px >= placeX[index] && px < placeX[index] + placeW[index] && py >= y
        && py < y + h;
  }
}
