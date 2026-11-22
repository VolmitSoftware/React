package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The player's monitor, the replacement for the action bar. TPS leads; the other values come from the monitor groups
 * the server sends, most important first, and as many show as the box holds. WIRE is a bracketed card with a TPS
 * ruler, a tick-time chart that takes the spare height and a stats grid whose columns follow the width; a short box
 * turns it into one row. STRIP is a segmented bar, or a stack of segments in a tall box. SLAB is tiles, their columns
 * picked by the box's shape.
 */
public final class MonitorWidget extends BaseWidget {
  public static final String MONITOR_SET = "*monitor";
  static final int MAX_STATS = 11;
  /** Stats shown when the box follows the widget. */
  static final int NATURAL_STATS = 4;
  private static final int WIRE_W = 140;
  private static final int SLAB_W = 146;
  private static final int STRIP_H = 28;
  private static final float STRIP_SHARE = 0.62F;
  private static final int ALERT_DETAIL_W = 140;
  private static final int CHART_POINTS = 120;
  private static final int SPARK_POINTS = 60;
  private static final int HEAD = 12;
  private static final int HERO = 22;
  private static final int RULER = 14;
  private static final int GAP = 6;
  private static final int CHART_MIN = 18;
  private static final int CHART_NATURAL = 26;
  private static final int COLUMN_MIN = 56;
  private static final int MAX_COLUMNS = 4;
  private static final int STACKED_ROW = 23;
  private static final int INLINE_ROW = 13;
  private static final int INLINE_MIN = 84;
  private static final int SEGMENT_H = 26;
  private static final int STRIP_HEAD = 16;
  private static final int TILE_GAP = 3;
  private static final int TILE_MIN_W = 52;
  private static final int TILE_MIN_H = 30;
  private static final int TILE_CHART_H = 56;
  private static final List<String> FALLBACK = List.of(HudStatus.MSPT, HudStatus.MEMORY, "chunks", "entities");
  private static final Set<String> SAMPLERS = Set.of(MONITOR_SET, HudStatus.TPS, HudStatus.MSPT, HudStatus.MEMORY,
      HudStatus.MEMORY_USED, HudStatus.MEMORY_FREE);

  private final HudChart chart = new HudChart();
  private final HudChart spark = new HudChart();
  private final TextFit serverFit = new TextFit();
  private final HudChart[] tileCharts = new HudChart[MAX_STATS + 1];
  private final String brand = Lang.get("react.client.hud.brand");
  private final String budget = String.format(Locale.ROOT, "%.0f ms", Tokens.MSPT_BUDGET);
  private final String[] stats = new String[MAX_STATS];
  private final int[] segments = new int[MAX_STATS + 1];
  private final TextFit labelFit = new TextFit();
  private final Card card = new Card();
  private final Tiles tiles = new Tiles();
  private int statCount;
  private List<HudFeed.Group> groupsSeen;
  private long alertsSeen = Long.MIN_VALUE;
  private int alertsWidth = -1;
  private int alertRoom = -1;
  private String alertDetail = "";

  public MonitorWidget(HudWidgetSpec spec) {
    super(spec);
  }

  @Override
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    refreshStats(frame.data());
    super.measure(draw, frame, out);
  }

  @Override
  protected int naturalWidth(UiDraw draw, HudFrame frame) {
    switch (frame.look().style()) {
      case STRIP:
        return strip(draw, frame, Math.round(frame.maxW() * STRIP_SHARE), Math.min(statCount, NATURAL_STATS), STRIP_H,
            false);
      case SLAB:
        return SLAB_W;
      default:
        return WIRE_W;
    }
  }

  @Override
  protected int naturalHeight(UiDraw draw, HudFrame frame, int width) {
    int shown = Math.min(statCount, NATURAL_STATS);
    switch (frame.look().style()) {
      case STRIP:
        return STRIP_H;
      case SLAB:
        int rows = (Math.min(shown + 1, NATURAL_STATS) + 1) / 2;
        return 8 + rows * 44 + (rows - 1) * TILE_GAP;
      default:
        int pad = GraphWidget.pad(width, 200);
        int inner = width - 2 * pad;
        int columns = columns(inner);
        int rowH = rowHeight(columns, inner);
        int statRows = (shown + columns - 1) / columns;
        return 2 * pad + HEAD + HERO + RULER + CHART_NATURAL + (statRows > 0 ? GAP + block(statRows, rowH) : 0);
    }
  }

  @Override
  public void minimum(Style style, Size out) {
    switch (style) {
      case STRIP:
        out.set(64, 20);
        break;
      case SLAB:
        out.set(60, 38);
        break;
      default:
        out.set(56, 24);
        break;
    }
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    int w = size.width;
    int h = size.height;
    switch (frame.look().style()) {
      case STRIP:
        frame.look().style().skin().frame(draw, 0, 0, w, h, frame.theme(), FrameRole.HUD);
        if (vertical(w, h)) {
          stack(draw, frame, w, h);
        } else if (frame.boxW() > 0) {
          strip(draw, frame, w, statCount, h, true);
        } else {
          strip(draw, frame, Math.round(frame.maxW() * STRIP_SHARE), Math.min(statCount, NATURAL_STATS), h, true);
        }
        break;
      case SLAB:
        slab(draw, frame, w, h);
        break;
      default:
        frame.look().style().skin().frame(draw, 0, 0, w, h, frame.theme(), FrameRole.HUD);
        if (rowMode(w, h)) {
          row(draw, frame, w, h);
        } else {
          wire(draw, frame, w, h);
        }
        break;
    }
  }

  @Override
  public Set<String> samplers() {
    return SAMPLERS;
  }

  @Override
  public void close() {
    chart.close();
    spark.close();
    for (HudChart tile : tileCharts) {
      if (tile != null) {
        tile.close();
      }
    }
  }

  /**
   * The values beside TPS, in order: tick time, memory, chunks and entities when the monitor holds them, then each
   * group's head, then the rest of the groups' samplers. With no monitor yet, those four.
   */
  static List<String> selectStats(List<HudFeed.Group> groups, int limit) {
    if (groups.isEmpty()) {
      return FALLBACK.subList(0, Math.min(limit, FALLBACK.size()));
    }
    Set<String> chosen = new LinkedHashSet<>();
    for (String preferred : FALLBACK) {
      for (HudFeed.Group group : groups) {
        if (group.samplerIds().contains(preferred)) {
          chosen.add(preferred);
        }
      }
    }
    for (HudFeed.Group group : groups) {
      if (!group.samplerIds().isEmpty()) {
        chosen.add(group.samplerIds().get(0));
      }
    }
    for (HudFeed.Group group : groups) {
      chosen.addAll(group.samplerIds());
    }
    chosen.remove(HudStatus.TPS);
    List<String> result = new ArrayList<>(chosen);
    return result.subList(0, Math.min(limit, result.size()));
  }

  /** WIRE stat columns across {@code inner} units. */
  static int columns(int inner) {
    return Math.max(1, Math.min(MAX_COLUMNS, (inner + GAP) / (COLUMN_MIN + GAP)));
  }

  /** WIRE turns into one row when the box is too short for the card's hero and ruler, or far wider than tall. */
  static boolean rowMode(int w, int h) {
    int pad = GraphWidget.pad(w, h);
    return h < 2 * pad + HERO + RULER || w >= h * 4.5F;
  }

  /** STRIP stacks its segments when the box is taller than a bar. */
  static boolean vertical(int w, int h) {
    return h >= 40 && w < h * 2.4F;
  }

  /**
   * The WIRE card split for {@code count} stats in a {@code w} by {@code h} box: whether the brand line shows, stats
   * shown, columns, row height and chart height. Every stat that fits shows; the chart keeps at least
   * {@link #CHART_MIN} when a stat row also fits and takes whatever height is left. The brand line drops when keeping
   * it would cost a stat. Columns follow the width, then even out so the last row is not left with one stat.
   */
  static void card(int w, int h, int count, Card out) {
    split(w, h, count, HEAD, out);
    int shown = out.shown;
    split(w, h, count, 0, out);
    if (out.shown <= shown) {
      split(w, h, count, HEAD, out);
    }
    out.w = w;
    out.h = h;
    out.count = count;
  }

  private static void split(int w, int h, int count, int head, Card out) {
    int pad = GraphWidget.pad(w, h);
    int inner = w - 2 * pad;
    out.pad = pad;
    out.head = head;
    int columns = Math.min(columns(inner), Math.max(1, count));
    out.rowH = rowHeight(columns, inner);
    int avail = h - 2 * pad - head - HERO - RULER;
    int all = (count + columns - 1) / columns;
    if (count == 0) {
      out.shown = 0;
      out.chartH = Math.max(0, avail);
    } else if (avail >= CHART_MIN + GAP + block(all, out.rowH)) {
      out.shown = count;
      out.chartH = avail - GAP - block(all, out.rowH);
    } else {
      int rows = fitRows(avail - CHART_MIN - GAP, out.rowH);
      if (rows >= 1) {
        out.shown = Math.min(count, rows * columns);
        out.chartH = avail - GAP - block((out.shown + columns - 1) / columns, out.rowH);
      } else {
        out.shown = Math.min(count, fitRows(avail, out.rowH) * columns);
        out.chartH = out.shown == 0 && avail >= 12 ? avail : 0;
      }
    }
    int rows = Math.max(1, (out.shown + columns - 1) / columns);
    out.columns = Math.max(1, (out.shown + rows - 1) / rows);
    if (out.shown == 0) {
      out.columns = columns;
    }
  }

  /**
   * The SLAB grid for {@code count} tiles: the column count that shows the most tiles, then the one whose tiles sit
   * closest to the natural tile shape. The last row's tiles widen to fill it.
   */
  static void tiles(int w, int h, int count, Tiles out) {
    int bestShown = 0;
    double bestShape = Double.MAX_VALUE;
    out.columns = 1;
    out.rows = 0;
    for (int columns = 1; columns <= count; columns++) {
      int tileW = (w - 8 - TILE_GAP * (columns - 1)) / columns;
      if (tileW < TILE_MIN_W && columns > 1) {
        break;
      }
      int maxRows = Math.max(0, (h - 8 + TILE_GAP) / (TILE_MIN_H + TILE_GAP));
      int shown = Math.min(count, columns * maxRows);
      if (shown == 0) {
        continue;
      }
      int rows = (shown + columns - 1) / columns;
      int tileH = (h - 8 - TILE_GAP * (rows - 1)) / rows;
      double shape = Math.abs(Math.log(tileW / (double) Math.max(1, tileH) / 1.6));
      if (shown > bestShown || (shown == bestShown && shape < bestShape)) {
        bestShown = shown;
        bestShape = shape;
        out.columns = columns;
        out.rows = rows;
      }
    }
    out.shown = bestShown;
    out.tileH = out.rows == 0 ? 0 : (h - 8 - TILE_GAP * (out.rows - 1)) / out.rows;
    out.w = w;
    out.h = h;
    out.count = count;
  }

  private static int rowHeight(int columns, int inner) {
    return columns == 1 && inner >= INLINE_MIN ? INLINE_ROW : STACKED_ROW;
  }

  /** Height of {@code rows} stat rows; the last row needs no gap below it. */
  private static int block(int rows, int rowH) {
    return rows <= 0 ? 0 : rows * rowH - (rowH == STACKED_ROW ? 5 : 1);
  }

  private static int fitRows(int height, int rowH) {
    int rows = 0;
    while (block(rows + 1, rowH) <= height) {
      rows++;
    }
    return rows;
  }

  private void refreshStats(HudData data) {
    List<HudFeed.Group> groups = data.groups();
    if (groups == groupsSeen) {
      return;
    }
    groupsSeen = groups;
    List<String> selected = selectStats(groups, MAX_STATS);
    statCount = selected.size();
    for (int index = 0; index < statCount; index++) {
      stats[index] = selected.get(index);
    }
    card.w = -1;
    tiles.w = -1;
  }

  private void wire(UiDraw draw, HudFrame frame, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    if (card.w != w || card.h != h || card.count != statCount) {
      card(w, h, statCount, card);
    }
    int pad = card.pad;
    int inner = w - 2 * pad;
    int y = pad;
    if (card.head > 0) {
      draw.text(brand, pad, y, theme.line(), UiFont.CAPTION, true);
      String server = data.serverName();
      int room = inner - draw.textWidth(brand, UiFont.CAPTION, true) - 8;
      if (!server.isEmpty() && room >= 16) {
        right(draw, serverFit.fit(draw, 0, server, room, UiFont.CAPTION, false), w - pad, y, theme.sub(),
            UiFont.CAPTION, false);
      }
      y += card.head;
    }

    HudFeed.Sample tps = data.sample(HudStatus.TPS);
    int tpsColor = or(frame.fade(HudStatus.of(HudStatus.TPS, tps)), theme.text());
    hero(draw, frame, tps, tpsColor, pad, y, inner, inner >= 64 ? UiFont.HERO : UiFont.TITLE);
    y += HERO;

    ruler(draw, theme, tps, data, tpsColor, pad, y, inner);
    y += RULER;

    if (card.chartH > 0) {
      int chartH = card.chartH;
      chart.draw(draw, frame, data.history(HudStatus.MSPT), pad, y, inner, chartH, CHART_POINTS, 0.0F,
          Tokens.MSPT_BUDGET * 1.25F, theme.line(), false);
      int budgetY = Math.round(chart.y(Tokens.MSPT_BUDGET, y, chartH));
      dashed(draw, pad, pad + inner, budgetY, 3, 4, theme.sub());
      if (chartH >= 20 && inner >= 70) {
        right(draw, budget, pad + inner, budgetY - UiFont.CAPTION.size() - 1, theme.sub(), UiFont.CAPTION, false);
      }
      peak(draw, frame, pad, y, inner, chartH);
      y += chartH + GAP;
    }

    int columns = card.columns;
    int column = (inner - GAP * (columns - 1)) / columns;
    boolean inline = card.rowH == INLINE_ROW;
    for (int index = 0; index < card.shown; index++) {
      int x = pad + (index % columns) * (column + GAP);
      int top = y + (index / columns) * card.rowH;
      String id = stats[index];
      HudFeed.Sample sample = data.sample(id);
      String label = data.label(id);
      int color = or(frame.fade(HudStatus.of(id, sample)), theme.text());
      if (inline) {
        int valueW = valueWidth(draw, sample, UiFont.BODY, true, UiFont.CAPTION, label);
        draw.text(label(draw, data, index + 1, column - valueW - 4), x, top + 2, theme.sub(), UiFont.CAPTION);
        value(draw, theme, sample, x + column - valueW, top, UiFont.BODY, true, color, UiFont.CAPTION, label);
      } else {
        draw.text(label(draw, data, index + 1, column), x, top, theme.sub(), UiFont.CAPTION);
        value(draw, theme, sample, x, top + 9, UiFont.BODY, true, color, UiFont.CAPTION, label);
      }
    }
  }

  /** TPS large with its unit beside it when that fits. Returns the drawn width. */
  private int hero(UiDraw draw, HudFrame frame, HudFeed.Sample tps, int color, int x, int y, int room, UiFont font) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    String text = tps.available ? tps.display : Tokens.MISSING;
    draw.text(text, x, y, tps.available ? color : theme.dim(), font, false);
    int width = draw.textWidth(text, font, false);
    String unit = tps.available && !tps.suffix.isEmpty() ? tps.suffix : data.label(HudStatus.TPS);
    UiFont unitFont = font == UiFont.HERO ? UiFont.BODY : UiFont.CAPTION;
    int unitW = draw.textWidth(unit, unitFont);
    if (width + 4 + unitW <= room) {
      draw.text(unit, x + width + 4, y + font.size() - unitFont.size() - 1, theme.sub(), unitFont);
      width += 4 + unitW;
    }
    return width;
  }

  private static void ruler(UiDraw draw, Theme theme, HudFeed.Sample tps, HudData data, int color, int x, int y,
      int w) {
    int notches = w >= 100 ? 20 : 10;
    for (int notch = 0; notch <= notches; notch++) {
      int nx = x + notch * (w - 1) / notches;
      draw.hairlineV(nx, notch % (notches / 4) == 0 ? y : y + 4, y + 7, theme.dim());
    }
    draw.fill(x, y + 7, x + w, y + 9, theme.faint());
    float fraction = HudStatus.fraction(HudStatus.TPS, tps, data);
    if (fraction == fraction) {
      draw.fill(x, y + 7, x + Math.round(w * fraction), y + 9, color);
    }
  }

  /**
   * WIRE in a short box: TPS over a thin ruler, then stats as columns while they fit, then the tick-time chart in the
   * rest of the width.
   */
  private void row(UiDraw draw, HudFrame frame, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    int padX = GraphWidget.pad(w, h);
    UiFont font = h >= 34 ? UiFont.HERO : h >= 22 ? UiFont.TITLE : UiFont.BODY;
    boolean rule = h >= font.size() + 10;
    int contentH = font.size() + (rule ? 5 : 0);
    int top = (h - contentH) / 2;
    HudFeed.Sample tps = data.sample(HudStatus.TPS);
    int tpsColor = or(frame.fade(HudStatus.of(HudStatus.TPS, tps)), theme.text());
    int heroW = hero(draw, frame, tps, tpsColor, padX, top, w - 2 * padX, font);
    if (rule) {
      int barY = top + font.size() + 3;
      draw.fill(padX, barY, padX + heroW, barY + 2, theme.faint());
      float fraction = HudStatus.fraction(HudStatus.TPS, tps, data);
      if (fraction == fraction) {
        draw.fill(padX, barY, padX + Math.round(heroW * fraction), barY + 2, tpsColor);
      }
    }
    int x = padX + heroW + 8;
    int right = w - padX;
    int reserve = w - 2 * padX >= 220 ? 56 : 0;
    boolean stacked = h >= 26;
    int labelY = (h - (stacked ? 9 + UiFont.BODY.size() : UiFont.BODY.size())) / 2;
    for (int index = 0; index < statCount; index++) {
      String id = stats[index];
      HudFeed.Sample sample = data.sample(id);
      String label = data.label(id);
      int labelW = draw.textWidth(label, UiFont.CAPTION);
      int valueW = valueWidth(draw, sample, UiFont.BODY, true, UiFont.CAPTION, label);
      int segment = stacked ? Math.max(labelW, valueW) : labelW + 4 + valueW;
      if (x + 8 + segment > right - reserve) {
        break;
      }
      draw.hairlineV(x, top, top + contentH, theme.dim());
      x += 8;
      int color = or(frame.fade(HudStatus.of(id, sample)), theme.text());
      if (stacked) {
        draw.text(label, x, labelY, theme.sub(), UiFont.CAPTION);
        value(draw, theme, sample, x, labelY + 9, UiFont.BODY, true, color, UiFont.CAPTION, label);
      } else {
        draw.text(label, x, labelY + 2, theme.sub(), UiFont.CAPTION);
        value(draw, theme, sample, x + labelW + 4, labelY, UiFont.BODY, true, color, UiFont.CAPTION, label);
      }
      x += segment + 8;
    }
    int chartW = right - x - 4;
    int chartTop = Math.max(3, padX / 2);
    int chartH = h - 2 * chartTop;
    if (chartW >= 32 && chartH >= 8) {
      int chartX = right - chartW;
      chart.draw(draw, frame, data.history(HudStatus.MSPT), chartX, chartTop, chartW, chartH, CHART_POINTS, 0.0F,
          Tokens.MSPT_BUDGET * 1.25F, theme.line(), false);
      dashed(draw, chartX, right, Math.round(chart.y(Tokens.MSPT_BUDGET, chartTop, chartH)), 3, 4, theme.dim());
      peak(draw, frame, chartX, chartTop, chartW, chartH);
    }
  }

  private void peak(UiDraw draw, HudFrame frame, int x, int y, int w, int h) {
    if (chart.peakIndex() < 0 || !(chart.peakValue() >= Tokens.MSPT_BUDGET)) {
      return;
    }
    int px = x + Math.round(chart.peakIndex() * (w - 1) / (float) (chart.points() - 1));
    int py = Math.round(chart.y(chart.peakValue(), y, h));
    draw.fill(px - 1, py - 1, px + 2, py + 2, frame.fade(Tokens.BAD));
  }

  private void slab(UiDraw draw, HudFrame frame, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    Skin skin = frame.look().style().skin();
    if (tiles.w != w || tiles.h != h || tiles.count != statCount + 1) {
      tiles(w, h, statCount + 1, tiles);
    }
    skin.frame(draw, 0, 0, w, h, theme, FrameRole.HUD);
    int columns = tiles.columns;
    int tileH = tiles.tileH;
    int lastRow = tiles.rows - 1;
    int lastColumns = tiles.shown - lastRow * columns;
    for (int index = 0; index < tiles.shown; index++) {
      int row = index / columns;
      int across = row == lastRow ? lastColumns : columns;
      int column = index - row * columns;
      int tileW = (w - 8 - TILE_GAP * (across - 1)) / across;
      int x = 4 + column * (tileW + TILE_GAP);
      if (column == across - 1) {
        tileW = w - 4 - x;
      }
      int y = 4 + row * (tileH + TILE_GAP);
      String id = index == 0 ? HudStatus.TPS : stats[index - 1];
      tile(draw, frame, skin, index, id, x, y, tileW, tileH);
    }
  }

  private void tile(UiDraw draw, HudFrame frame, Skin skin, int index, String id, int x, int y, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    HudFeed.Sample sample = data.sample(id);
    int status = frame.fade(HudStatus.of(id, sample));
    skin.tile(draw, x, y, w, h, theme, status);
    String label = data.label(id);
    int inset = h >= 40 ? 5 : 4;
    draw.text(label(draw, data, index, w - 2 * inset), x + inset, y + inset, theme.sub(),
        UiFont.CAPTION, true);
    UiFont font = h >= 40 ? UiFont.HERO : h >= 30 ? UiFont.TITLE : UiFont.BODY;
    while (font != UiFont.BODY && valueWidth(draw, sample, font, false, unit(font), label) > w - 2 * inset) {
      font = font == UiFont.HERO ? UiFont.TITLE : UiFont.BODY;
    }
    int valueY = y + inset + 10;
    value(draw, theme, sample, x + inset, valueY, font, false, or(status, theme.text()), unit(font), label);
    float fraction = HudStatus.fraction(id, sample, data);
    boolean bar = fraction == fraction && h >= 34;
    int barY = y + h - 7;
    if (h >= TILE_CHART_H && data.history(id).size() > 1) {
      HudChart spark = tileCharts[index];
      if (spark == null) {
        spark = new HudChart();
        tileCharts[index] = spark;
      }
      int chartTop = valueY + font.size() + 6;
      int chartBottom = bar ? barY - 5 : y + h - inset;
      if (chartBottom - chartTop >= 12) {
        boolean tick = HudStatus.MSPT.equals(id);
        boolean tps = HudStatus.TPS.equals(id);
        spark.draw(draw, frame, data.history(id), x + inset, chartTop, w - 2 * inset, chartBottom - chartTop,
            GraphWidget.points(w - 2 * inset), tick || tps ? 0.0F : Float.NaN,
            tick ? Tokens.MSPT_BUDGET * 1.25F : tps ? Tokens.TPS_MAX : Float.NaN, or(status, theme.line()), true);
      }
    }
    if (bar) {
      draw.fill(x + inset, barY, x + w - inset, barY + 2, theme.faint());
      draw.fill(x + inset, barY, x + inset + Math.round((w - 2 * inset) * fraction), barY + 2,
          or(status, theme.line()));
    }
  }

  /**
   * STRIP in a tall box: the brand block on top, one segment per stat down the box, the tick-time chart in the spare
   * height and the first alert at the bottom.
   */
  private void stack(UiDraw draw, HudFrame frame, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    frame.look().style().skin().header(draw, 0, 0, w, STRIP_HEAD, theme, brand);
    AlertBoard alerts = data.alerts();
    int alertH = alerts.active() ? 26 : 0;
    int bottom = h - alertH;
    int y = STRIP_HEAD;
    int inner = w - 14;
    for (int index = -1; index < statCount; index++) {
      if (y + SEGMENT_H > bottom) {
        break;
      }
      String id = index < 0 ? HudStatus.TPS : stats[index];
      HudFeed.Sample sample = data.sample(id);
      boolean lead = index < 0 || HudStatus.MSPT.equals(id);
      UiFont font = lead ? UiFont.TITLE : UiFont.BODY;
      String label = data.label(id);
      int color = or(frame.fade(HudStatus.of(id, sample)), theme.text());
      draw.text(label(draw, data, index + 1, w - 14), 7, y + 4, theme.sub(), UiFont.CAPTION);
      int valueW = value(draw, theme, sample, 7, y + (lead || HudStatus.MEMORY.equals(id) ? 12 : 13), font, true,
          color, unit(font), label);
      int sparkX = 7 + valueW + 6;
      if (HudStatus.MSPT.equals(id) && w - 7 - sparkX >= 24) {
        spark.draw(draw, frame, data.history(id), sparkX, y + 7, w - 7 - sparkX, 14, SPARK_POINTS, 0.0F,
            Tokens.MSPT_BUDGET * 1.25F, theme.line(), false);
        dashed(draw, sparkX, w - 7, Math.round(spark.y(Tokens.MSPT_BUDGET, y + 7, 14)), 2, 3, theme.dim());
      }
      if (HudStatus.MEMORY.equals(id)) {
        float fraction = HudStatus.fraction(id, sample, data);
        draw.fill(7, y + SEGMENT_H - 3, 7 + inner, y + SEGMENT_H - 1, theme.dim());
        if (fraction == fraction) {
          draw.fill(7, y + SEGMENT_H - 3, 7 + Math.round(inner * fraction), y + SEGMENT_H - 1, theme.line());
        }
      }
      y += SEGMENT_H;
      draw.hairlineH(4, w - 4, y, theme.dim());
    }
    int spare = bottom - y - 6;
    if (spare >= 24) {
      chart.draw(draw, frame, data.history(HudStatus.MSPT), 7, y + 4, w - 14, spare - 2, CHART_POINTS, 0.0F,
          Tokens.MSPT_BUDGET * 1.25F, theme.line(), true);
      dashed(draw, 7, w - 7, Math.round(chart.y(Tokens.MSPT_BUDGET, y + 4, spare - 2)), 3, 4, theme.dim());
    }
    if (alertH > 0) {
      int color = frame.fade(or(alerts.color(0), Tokens.WARN));
      int top = h - alertH;
      draw.fill(0, top, w, h, Tokens.alpha(color, 0.14F * frame.opacity()));
      draw.fill(7, top + 7, 10, top + 10, color);
      draw.text(alerts.title(0), 14, top + 4, color, UiFont.BODY, true);
      alertDetail(draw, alerts, w - 20);
      draw.text(alertDetail, 14, top + 15, theme.sub(), UiFont.CAPTION);
    }
  }

  /**
   * Lays out, and when {@code paint} draws, the bar {@code h} high with at most {@code limit} units and {@code count}
   * stats; returns its width. Trailing values drop out so the bar, alert included, fits.
   */
  private int strip(UiDraw draw, HudFrame frame, int limit, int count, int h, boolean paint) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    int dy = (h - STRIP_H) / 2;
    int blockW = draw.textWidth(brand, UiFont.CAPTION, true) + 14;
    AlertBoard alerts = data.alerts();
    int titleW = alerts.active() ? draw.textWidth(alerts.title(0), UiFont.BODY, true) : 0;
    int alertMin = alerts.active() ? titleW + 21 : 0;
    int total = blockW;
    int shown = 0;
    for (int index = -1; index < count; index++) {
      String id = index < 0 ? HudStatus.TPS : stats[index];
      HudFeed.Sample sample = data.sample(id);
      UiFont font = index < 0 || HudStatus.MSPT.equals(id) ? UiFont.TITLE : UiFont.BODY;
      String label = data.label(id);
      int width = Math.max(draw.textWidth(label, UiFont.CAPTION), valueWidth(draw, sample, font, true, unit(font),
          label));
      if (HudStatus.MEMORY.equals(id)) {
        width = Math.max(width, 44);
      }
      segments[index + 1] = width;
      int span = width + 14 + (HudStatus.MSPT.equals(id) ? 41 : 0);
      if (total + span + (index >= 0 ? alertMin : 0) > limit) {
        break;
      }
      total += span;
      shown = index + 2;
    }
    int alertW = 0;
    if (alerts.active() && total + alertMin <= limit) {
      int room = Math.max(titleW, Math.min(frame.boxW() > 0 ? Integer.MAX_VALUE : ALERT_DETAIL_W, limit - total - 21));
      alertW = Math.max(titleW, alertDetail(draw, alerts, room)) + 21;
      total += alertW;
    }
    if (!paint) {
      return total;
    }
    frame.look().style().skin().header(draw, 0, 0, blockW, h, theme, brand);
    int x = blockW;
    for (int slot = 0; slot < shown; slot++) {
      String id = slot == 0 ? HudStatus.TPS : stats[slot - 1];
      HudFeed.Sample sample = data.sample(id);
      boolean lead = slot == 0 || HudStatus.MSPT.equals(id);
      boolean memory = HudStatus.MEMORY.equals(id);
      UiFont font = lead ? UiFont.TITLE : UiFont.BODY;
      String label = data.label(id);
      int width = segments[slot];
      draw.text(label, x + 7, dy + 4, theme.sub(), UiFont.CAPTION);
      value(draw, theme, sample, x + 7, dy + (lead ? 13 : memory ? 12 : 14), font, true,
          or(frame.fade(HudStatus.of(id, sample)), theme.text()), unit(font), label);
      if (memory) {
        float fraction = HudStatus.fraction(id, sample, data);
        draw.fill(x + 7, dy + STRIP_H - 5, x + 7 + width, dy + STRIP_H - 3, theme.dim());
        if (fraction == fraction) {
          draw.fill(x + 7, dy + STRIP_H - 5, x + 7 + Math.round(width * fraction), dy + STRIP_H - 3, theme.line());
        }
      }
      if (HudStatus.MSPT.equals(id)) {
        int sparkX = x + 7 + width + 5;
        chart.draw(draw, frame, data.history(id), sparkX, dy + 7, 36, 14, SPARK_POINTS, 0.0F,
            Tokens.MSPT_BUDGET * 1.25F, theme.line(), false);
        dashed(draw, sparkX, sparkX + 36, Math.round(chart.y(Tokens.MSPT_BUDGET, dy + 7, 14)), 2, 3, theme.dim());
        peak(draw, frame, sparkX, dy + 7, 36, 14);
        width += 41;
      }
      x += width + 14;
      draw.hairlineV(x, 4, h - 4, theme.dim());
    }
    if (alertW > 0) {
      int color = frame.fade(or(alerts.color(0), Tokens.WARN));
      int end = frame.boxW() > 0 ? Math.max(x + alertW, limit) : x + alertW;
      draw.fill(x + 1, 0, end, h, Tokens.alpha(color, 0.14F * frame.opacity()));
      draw.fill(x + 7, h / 2 - 1, x + 10, h / 2 + 2, color);
      draw.text(alerts.title(0), x + 14, dy + 5, color, UiFont.BODY, true);
      draw.text(alertDetail, x + 14, dy + 16, theme.sub(), UiFont.CAPTION);
    }
    return total;
  }

  private int alertDetail(UiDraw draw, AlertBoard alerts, int room) {
    if (alerts.revision() != alertsSeen || room != alertRoom) {
      alertsSeen = alerts.revision();
      alertRoom = room;
      alertDetail = fit(draw, alerts.detail(0), room, UiFont.CAPTION, false);
      alertsWidth = draw.textWidth(alertDetail, UiFont.CAPTION);
    }
    return alertsWidth;
  }

  /** The label of slot {@code slot} (0 is TPS, then the stats) cut to {@code width}. */
  private String label(UiDraw draw, HudData data, int slot, int width) {
    return labelFit.fit(draw, slot, data.label(slot == 0 ? HudStatus.TPS : stats[slot - 1]), width, UiFont.CAPTION,
        true);
  }

  /** The WIRE card split; see {@link #card}. */
  static final class Card {
    int w = -1;
    int h;
    int count;
    int pad;
    int head;
    int shown;
    int columns;
    int rowH;
    int chartH;
  }

  /** The SLAB grid; see {@link #tiles}. */
  static final class Tiles {
    int w = -1;
    int h;
    int count;
    int shown;
    int columns;
    int rows;
    int tileH;
  }
}
