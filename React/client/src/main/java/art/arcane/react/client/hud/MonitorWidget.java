package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The player's monitor, the replacement for the action bar. TPS leads, tick time follows with its trace, and the other
 * values come from the monitor groups the server sends, most important first, as many as the box holds. One layout
 * with three forms picked by the box alone, so every skin shows the same form: a short box is one row that also
 * carries open alerts, a wide box tall enough for tiles is a tile grid, anything else is a card with a ruler and a
 * chart. The skin paints the frame, the tiles and the type.
 */
public final class MonitorWidget extends BaseWidget {
  public static final String MONITOR_SET = "*monitor";
  static final int MAX_STATS = 11;
  /** Stats shown when the box follows the widget. */
  static final int NATURAL_STATS = 3;
  /** Under this height the monitor is a row. */
  static final int ROW_BELOW = 24;
  /** A box this tall, and wider than {@link #TILE_ASPECT} times its height, is a tile grid. */
  static final int TILES_FROM = 44;
  static final float TILE_ASPECT = 2.2F;
  /** A card needs room for its hero and ruler; a shorter box stays a row, as does a wide box short of tiles. */
  static final int CARD_FROM = 40;
  private static final int NATURAL_W = 140;
  private static final int CHART_POINTS = 120;
  private static final int HERO = 22;
  private static final int RULER = 14;
  private static final int TICK_HEAD = 11;
  private static final int GAP = 6;
  private static final int CHART_MIN = 18;
  private static final int CHART_NATURAL = 26;
  private static final int COLUMN_MIN = 56;
  private static final int MAX_COLUMNS = 4;
  private static final int STACKED_ROW = 23;
  private static final int INLINE_ROW = 13;
  private static final int INLINE_MIN = 84;
  private static final int TILE_GAP = 3;
  private static final int TILE_MIN_W = 52;
  private static final int TILE_MIN_H = 30;
  private static final int TILE_CHART_H = 56;
  private static final int SWATCH = 2;
  private static final List<String> FALLBACK = List.of(HudStatus.MEMORY, "chunks", "entities");
  private static final Set<String> SAMPLERS = Set.of(MONITOR_SET, HudStatus.TPS, HudStatus.MSPT, HudStatus.MEMORY,
      HudStatus.MEMORY_USED, HudStatus.MEMORY_FREE);

  private final HudChart chart = new HudChart();
  private final HudChart[] tileCharts = new HudChart[MAX_STATS + 2];
  private final String[] stats = new String[MAX_STATS];
  private final int[] swatches = new int[MAX_STATS];
  private final TextFit labelFit = new TextFit();
  private final String tpsUnit = Lang.get("react.client.hud.unit.tps");
  private final Card card = new Card();
  private final Tiles tiles = new Tiles();
  private int statCount;
  private boolean tick = true;
  private List<HudFeed.Group> groupsSeen;
  private Set<String> elsewhereSeen;
  private long alertsSeen = Long.MIN_VALUE;
  private int alertRoom = -1;
  private int alertWidth;
  private String alertDetail = "";

  public MonitorWidget(HudWidgetSpec spec) {
    super(spec);
  }

  /** The three forms of the monitor. */
  enum Form {
    ROW,
    CARD,
    TILES
  }

  /** The form a {@code w} by {@code h} box takes, in every skin. */
  static Form form(int w, int h) {
    if (h < ROW_BELOW) {
      return Form.ROW;
    }
    if (w > h * TILE_ASPECT) {
      return h >= TILES_FROM ? Form.TILES : Form.ROW;
    }
    return h < CARD_FROM ? Form.ROW : Form.CARD;
  }

  @Override
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    refreshStats(frame.data(), frame.elsewhere());
    super.measure(draw, frame, out);
  }

  @Override
  protected int naturalWidth(UiDraw draw, HudFrame frame) {
    return NATURAL_W;
  }

  @Override
  protected int naturalHeight(UiDraw draw, HudFrame frame, int width) {
    int shown = Math.min(statCount, NATURAL_STATS);
    int pad = GraphWidget.pad(width, 200);
    int inner = width - 2 * pad;
    int columns = Math.min(columns(inner), Math.max(1, shown));
    int rowH = rowHeight(columns, inner);
    int statRows = (shown + columns - 1) / columns;
    int chart = tick ? TICK_HEAD + CHART_NATURAL : 0;
    int stats = statRows > 0 ? block(statRows, rowH) + (tick ? GAP : 0) : 0;
    return 2 * pad + HERO + RULER + chart + stats;
  }

  @Override
  public void minimum(Size out) {
    out.set(48, 14);
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    int w = size.width;
    int h = size.height;
    HudFeed.Sample tps = frame.data().sample(HudStatus.TPS);
    frame(draw, frame, w, h, frame.fade(HudStatus.of(HudStatus.TPS, tps)));
    switch (form(w, h)) {
      case ROW:
        row(draw, frame, w, h);
        break;
      case TILES:
        tiles(draw, frame, w, h);
        break;
      default:
        card(draw, frame, w, h);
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
    for (HudChart tile : tileCharts) {
      if (tile != null) {
        tile.close();
      }
    }
  }

  /**
   * The values beside TPS and tick time, in order: memory, chunks and entities when the monitor holds them, then each
   * group's head, then the rest of the groups' samplers. With no monitor yet, those three. Ids in {@code skip} are left
   * out because another widget shows them.
   */
  static List<String> selectStats(List<HudFeed.Group> groups, int limit, Set<String> skip) {
    Set<String> chosen = new LinkedHashSet<>();
    if (groups.isEmpty()) {
      chosen.addAll(FALLBACK);
    }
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
    chosen.remove(HudStatus.MSPT);
    chosen.removeAll(skip);
    List<String> result = new ArrayList<>(chosen);
    return result.subList(0, Math.min(limit, result.size()));
  }

  /** Card stat columns across {@code inner} units. */
  static int columns(int inner) {
    return Math.max(1, Math.min(MAX_COLUMNS, (inner + GAP) / (COLUMN_MIN + GAP)));
  }

  /**
   * The card split for {@code count} stats in a {@code w} by {@code h} box, with the tick row when {@code withTick}:
   * stats shown, columns, row height and chart height. Every stat that fits shows; the chart keeps at least
   * {@link #CHART_MIN} when a stat row also fits and takes whatever height is left. Columns follow the width, then
   * even out so the last row is not left with one stat.
   */
  static void card(int w, int h, int count, boolean withTick, Card out) {
    int pad = GraphWidget.pad(w, h);
    int inner = w - 2 * pad;
    out.w = w;
    out.h = h;
    out.count = count;
    out.withTick = withTick;
    out.pad = pad;
    int columns = Math.min(columns(inner), Math.max(1, count));
    out.rowH = rowHeight(columns, inner);
    int avail = h - 2 * pad - HERO - RULER;
    out.tick = withTick && avail >= TICK_HEAD;
    if (out.tick) {
      avail -= TICK_HEAD;
    }
    int all = (count + columns - 1) / columns;
    if (count == 0) {
      out.shown = 0;
      out.chartH = out.tick ? Math.max(0, avail) : 0;
    } else if (!out.tick) {
      out.shown = Math.min(count, fitRows(avail, out.rowH) * columns);
      out.chartH = 0;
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
    out.columns = out.shown == 0 ? columns : Math.max(1, (out.shown + rows - 1) / rows);
  }

  /**
   * The tile grid for {@code count} tiles: the column count that shows the most tiles, then the one whose tiles sit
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

  private void refreshStats(HudData data, Set<String> elsewhere) {
    List<HudFeed.Group> groups = data.groups();
    if (groups == groupsSeen && elsewhere == elsewhereSeen) {
      return;
    }
    groupsSeen = groups;
    elsewhereSeen = elsewhere;
    tick = !elsewhere.contains(HudStatus.MSPT);
    List<String> selected = selectStats(groups, MAX_STATS, elsewhere);
    statCount = selected.size();
    for (int index = 0; index < statCount; index++) {
      String id = selected.get(index);
      stats[index] = id;
      swatches[index] = 0;
      for (HudFeed.Group group : groups) {
        if (group.samplerIds().contains(id)) {
          swatches[index] = group.argb() | 0xFF000000;
          break;
        }
      }
    }
    card.w = -1;
    tiles.w = -1;
  }

  private void card(UiDraw draw, HudFrame frame, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    if (card.w != w || card.h != h || card.count != statCount || card.withTick != tick) {
      card(w, h, statCount, tick, card);
    }
    int pad = card.pad;
    int inner = w - 2 * pad;
    int y = pad;
    HudFeed.Sample tps = data.sample(HudStatus.TPS);
    int tpsColor = or(frame.fade(HudStatus.of(HudStatus.TPS, tps)), theme.text());
    hero(draw, frame, tpsColor, pad, y, inner, inner >= 64 ? UiFont.HERO : UiFont.TITLE);
    y += HERO;
    ruler(draw, frame, tps, tpsColor, pad, y, inner);
    y += RULER;

    if (card.tick) {
      draw.text(label(draw, data, -1, HudStatus.MSPT, inner / 2), pad, y + 2, frame.label(), UiFont.CAPTION, true);
      int status = frame.fade(HudStatus.of(HudStatus.MSPT, data.sample(HudStatus.MSPT)));
      int valueW = valueWidth(draw, frame, HudStatus.MSPT, UiFont.BODY);
      value(draw, frame, HudStatus.MSPT, pad + inner - valueW, y, UiFont.BODY, or(status, theme.text()));
      statusMark(draw, status, pad + inner - valueW - GLYPH - 3, y + 1);
      y += TICK_HEAD;
      if (card.chartH >= 8) {
        tickChart(draw, frame, pad, y, inner, card.chartH, CHART_POINTS);
      }
      y += card.chartH + (card.shown > 0 && card.chartH > 0 ? GAP : 0);
    }

    int columns = card.columns;
    int column = (inner - GAP * (columns - 1)) / columns;
    boolean inline = card.rowH == INLINE_ROW;
    for (int index = 0; index < card.shown; index++) {
      int x = pad + (index % columns) * (column + GAP);
      int top = y + (index / columns) * card.rowH;
      String id = stats[index];
      int color = or(frame.fade(HudStatus.of(id, data.sample(id))), theme.text());
      int labelX = swatch(draw, frame, index, x, inline ? top + 2 : top);
      if (inline) {
        int valueW = valueWidth(draw, frame, id, UiFont.BODY);
        draw.text(label(draw, data, index, id, x + column - valueW - 4 - labelX), labelX, top + 2, frame.label(),
            UiFont.CAPTION, true);
        value(draw, frame, id, x + column - valueW, top, UiFont.BODY, color);
      } else {
        draw.text(label(draw, data, index, id, x + column - labelX), labelX, top, frame.label(), UiFont.CAPTION, true);
        value(draw, frame, id, x, top + 9, UiFont.BODY, color);
      }
    }
  }

  /** The group colour of stat {@code index} as a 2-unit swatch at {@code x}; returns where the label starts. */
  private int swatch(UiDraw draw, HudFrame frame, int index, int x, int y) {
    if (index < 0 || swatches[index] == 0) {
      return x;
    }
    draw.fill(x, y, x + SWATCH, y + UiFont.CAPTION.size(), frame.fade(swatches[index]));
    return x + SWATCH + 3;
  }

  /** TPS large with its unit beside it when that fits. Returns the drawn width. */
  private int hero(UiDraw draw, HudFrame frame, int color, int x, int y, int room, UiFont font) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    HudFeed.Sample tps = data.sample(HudStatus.TPS);
    boolean strong = frame.look().style().skin().heroStrong();
    String text = tps.available ? tps.display : Tokens.MISSING;
    draw.text(text, x, y, tps.available ? color : theme.dim(), font, strong);
    int width = draw.textWidth(text, font, strong);
    String unit = data.unit(HudStatus.TPS);
    if (unit.isEmpty()) {
      unit = tpsUnit;
    }
    UiFont unitFont = font == UiFont.HERO ? UiFont.BODY : UiFont.CAPTION;
    int unitW = draw.textWidth(unit, unitFont);
    if (width + 4 + unitW <= room) {
      draw.text(unit, x + width + 4, y + font.size() - unitFont.size() - 1, theme.sub(), unitFont);
      width += 4 + unitW;
    }
    int status = frame.fade(HudStatus.of(HudStatus.TPS, tps));
    if (status != 0 && width + 4 + GLYPH <= room) {
      width += 1 + statusMark(draw, status, x + width + 4, y + font.size() - GLYPH - 1);
    }
    return width;
  }

  /** Notches over a slim track filled to TPS out of 20 in TPS's status colour. */
  private static void ruler(UiDraw draw, HudFrame frame, HudFeed.Sample tps, int color, int x, int y, int w) {
    Theme theme = frame.theme();
    int notches = w >= 100 ? 20 : 10;
    for (int notch = 0; notch <= notches; notch++) {
      int nx = x + notch * (w - 1) / notches;
      draw.hairlineV(nx, notch % (notches / 4) == 0 ? y : y + 4, y + 7, theme.dim());
    }
    draw.fill(x, y + 7, x + w, y + 9, theme.faint());
    float fraction = HudStatus.fraction(HudStatus.TPS, tps, frame.data());
    if (fraction == fraction) {
      draw.fill(x, y + 7, x + Math.round(w * fraction), y + 9, color);
    }
  }

  /** The tick-time trace scaled 0 to the budget, the budget as a dashed hairline, and a mark on a spike over it. */
  private void tickChart(UiDraw draw, HudFrame frame, int x, int y, int w, int h, int points) {
    Theme theme = frame.theme();
    chart.draw(draw, frame, frame.data().history(HudStatus.MSPT), x, y, w, h, points, 0.0F, Tokens.MSPT_BUDGET,
        theme.line(), false);
    dashed(draw, x, x + w, Math.round(chart.y(Tokens.MSPT_BUDGET, y, h)), 3, 4, theme.dim());
    if (chart.peakIndex() >= 0 && chart.peakValue() >= Tokens.MSPT_BUDGET) {
      int px = x + Math.round(chart.peakIndex() * (w - 1) / (float) (chart.points() - 1));
      int py = Math.round(chart.y(chart.peakValue(), y, h));
      draw.fill(px - 1, py - 1, px + 2, py + 2, frame.fade(Tokens.BAD));
    }
  }

  /**
   * The row: TPS, then tick time, then stats while they fit, the tick trace in the spare width, and the first open
   * alert at the right end, which stats give way to.
   */
  private void row(UiDraw draw, HudFrame frame, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    int padX = GraphWidget.pad(w, h);
    UiFont font = h >= 34 ? UiFont.HERO : h >= 20 ? UiFont.TITLE : UiFont.BODY;
    boolean rule = h >= font.size() + 10;
    int contentH = font.size() + (rule ? 5 : 0);
    int top = (h - contentH) / 2;
    HudFeed.Sample tps = data.sample(HudStatus.TPS);
    int tpsColor = or(frame.fade(HudStatus.of(HudStatus.TPS, tps)), theme.text());
    int heroW = hero(draw, frame, tpsColor, padX, top, w - 2 * padX, font);
    if (rule) {
      int barY = top + font.size() + 3;
      draw.fill(padX, barY, padX + heroW, barY + 2, theme.faint());
      float fraction = HudStatus.fraction(HudStatus.TPS, tps, data);
      if (fraction == fraction) {
        draw.fill(padX, barY, padX + Math.round(heroW * fraction), barY + 2, tpsColor);
      }
    }
    int right = w - padX;
    AlertBoard alerts = data.alerts();
    int titleW = alerts.active() ? draw.textWidth(alerts.title(0), UiFont.BODY, true) : 0;
    int alertMin = alerts.active() ? 14 + titleW + 4 : 0;
    int reserve = tick && w - 2 * padX >= 220 ? 56 : 0;
    boolean stacked = h >= 26;
    int start = padX + heroW + 8;
    int end = start;
    int shown = 0;
    for (int index = -1; index < statCount; index++) {
      if (index < 0 && !tick) {
        continue;
      }
      int segment = segment(draw, frame, index < 0 ? HudStatus.MSPT : stats[index], stacked);
      if (end + 8 + segment > right - alertMin - (index < 0 ? 0 : reserve)) {
        break;
      }
      end += segment + 16;
      shown++;
    }
    int chartRight = right;
    if (alerts.active()) {
      int room = right - end - alertMin - 6;
      int detailW = room >= 24 ? alertDetail(draw, alerts, Math.min(room, 140)) : 0;
      int alertLeft = Math.max(start, right - alertMin - (detailW > 0 ? 6 + detailW : 0));
      int color = frame.fade(or(alerts.color(0), Tokens.WARN));
      int y = (h - UiFont.BODY.size()) / 2;
      draw.hairlineV(alertLeft, top, top + contentH, theme.dim());
      draw.glyph(Glyph.WARN, alertLeft + 4, (h - 7) / 2, 7, color);
      draw.text(alerts.title(0), alertLeft + 14, y, color, UiFont.BODY, true);
      if (detailW > 0) {
        draw.text(alertDetail, alertLeft + 14 + titleW + 6, y + 2, frame.label(), UiFont.CAPTION);
      }
      chartRight = alertLeft - 4;
    }
    int labelY = (h - (stacked ? 9 + UiFont.BODY.size() : UiFont.BODY.size())) / 2;
    int x = start;
    for (int index = -1, drawn = 0; index < statCount && drawn < shown; index++) {
      if (index < 0 && !tick) {
        continue;
      }
      String id = index < 0 ? HudStatus.MSPT : stats[index];
      String label = data.label(id);
      int segment = segment(draw, frame, id, stacked);
      draw.hairlineV(x, top, top + contentH, theme.dim());
      x += 8;
      int color = or(frame.fade(HudStatus.of(id, data.sample(id))), theme.text());
      if (stacked) {
        draw.text(label, x, labelY, frame.label(), UiFont.CAPTION, true);
        value(draw, frame, id, x, labelY + 9, UiFont.BODY, color);
      } else {
        draw.text(label, x, labelY + 2, frame.label(), UiFont.CAPTION, true);
        value(draw, frame, id, x + draw.textWidth(label, UiFont.CAPTION, true) + 4, labelY, UiFont.BODY, color);
      }
      x += segment + 8;
      drawn++;
    }
    int chartW = chartRight - x - 4;
    int chartTop = Math.max(3, padX / 2);
    int chartH = h - 2 * chartTop;
    if (tick && chartW >= 32 && chartH >= 8) {
      tickChart(draw, frame, chartRight - chartW, chartTop, chartW, chartH, CHART_POINTS);
    }
  }

  /** The width of one row segment: label over value when stacked, else label then value. */
  private static int segment(UiDraw draw, HudFrame frame, String id, boolean stacked) {
    int labelW = draw.textWidth(frame.data().label(id), UiFont.CAPTION, true);
    int valueW = valueWidth(draw, frame, id, UiFont.BODY);
    return stacked ? Math.max(labelW, valueW) : labelW + 4 + valueW;
  }

  /** The tile grid: TPS, tick time, then the stats, each on a skin tile. */
  private void tiles(UiDraw draw, HudFrame frame, int w, int h) {
    Skin skin = frame.look().style().skin();
    int lead = tick ? 2 : 1;
    if (tiles.w != w || tiles.h != h || tiles.count != statCount + lead) {
      tiles(w, h, statCount + lead, tiles);
    }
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
      int stat = index - lead;
      String id = index == 0 ? HudStatus.TPS : stat < 0 ? HudStatus.MSPT : stats[stat];
      tile(draw, frame, skin, index, stat, id, x, y, tileW, tileH);
    }
  }

  private void tile(UiDraw draw, HudFrame frame, Skin skin, int index, int stat, String id, int x, int y, int w,
      int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    HudFeed.Sample sample = data.sample(id);
    int status = frame.fade(HudStatus.of(id, sample));
    skin.tile(draw, x, y, w, h, theme, status);
    int inset = h >= 40 ? 5 : 4;
    int labelX = swatch(draw, frame, stat, x + inset, y + inset);
    draw.text(label(draw, data, MAX_STATS + index, id, x + w - inset - labelX), labelX, y + inset, frame.label(),
        UiFont.CAPTION, true);
    if (status != 0 && w >= 40) {
      statusMark(draw, status, x + w - inset - GLYPH, y + inset);
    }
    UiFont font = h >= 40 ? UiFont.HERO : h >= 30 ? UiFont.TITLE : UiFont.BODY;
    while (font != UiFont.BODY && valueWidth(draw, frame, id, font) > w - 2 * inset) {
      font = font == UiFont.HERO ? UiFont.TITLE : UiFont.BODY;
    }
    int valueY = y + inset + 10;
    value(draw, frame, id, x + inset, valueY, font, or(status, theme.text()));
    float fraction = HudStatus.fraction(id, sample, data);
    boolean bar = fraction == fraction && h >= 34;
    int barY = y + h - 7;
    if (h >= TILE_CHART_H && data.history(id).size() > 1) {
      int chartTop = valueY + font.size() + 6;
      int chartBottom = bar ? barY - 5 : y + h - inset;
      if (chartBottom - chartTop >= 12) {
        HudChart spark = tileCharts[index];
        if (spark == null) {
          spark = new HudChart();
          tileCharts[index] = spark;
        }
        boolean tickTile = HudStatus.MSPT.equals(id);
        boolean tps = HudStatus.TPS.equals(id);
        spark.draw(draw, frame, data.history(id), x + inset, chartTop, w - 2 * inset, chartBottom - chartTop,
            GraphWidget.points(w - 2 * inset), tickTile || tps ? 0.0F : Float.NaN,
            tickTile ? Tokens.MSPT_BUDGET : tps ? Tokens.TPS_MAX : Float.NaN, theme.line(), true);
      }
    }
    if (bar) {
      draw.fill(x + inset, barY, x + w - inset, barY + 2, theme.faint());
      draw.fill(x + inset, barY, x + inset + Math.round((w - 2 * inset) * fraction), barY + 2,
          or(status, theme.line()));
    }
  }

  private int alertDetail(UiDraw draw, AlertBoard alerts, int room) {
    if (alerts.revision() != alertsSeen || room != alertRoom) {
      alertsSeen = alerts.revision();
      alertRoom = room;
      alertDetail = fit(draw, alerts.detail(0), room, UiFont.CAPTION, false);
      alertWidth = draw.textWidth(alertDetail, UiFont.CAPTION);
    }
    return alertWidth;
  }

  /** Sampler {@code id}'s label cut to {@code width}, cached under {@code slot}. */
  private String label(UiDraw draw, HudData data, int slot, String id, int width) {
    String full = data.label(id);
    String text = draw.textWidth(full, UiFont.CAPTION, true) > width ? data.compactLabel(id) : full;
    return labelFit.fit(draw, slot + 1, text, Math.max(0, width), UiFont.CAPTION, true);
  }

  /** The card split; see {@link #card(int, int, int, boolean, Card)}. */
  static final class Card {
    int w = -1;
    int h;
    int count;
    boolean withTick;
    boolean tick;
    int pad;
    int shown;
    int columns;
    int rowH;
    int chartH;
  }

  /** The tile grid; see {@link #tiles(int, int, int, Tiles)}. */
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
