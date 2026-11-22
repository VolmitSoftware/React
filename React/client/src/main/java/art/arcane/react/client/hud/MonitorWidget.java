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
 * the server sends. WIRE is a bracketed card with a TPS ruler and a tick-time chart; STRIP is one segmented bar; SLAB
 * is four tiles.
 */
public final class MonitorWidget extends BaseWidget {
  public static final String MONITOR_SET = "*monitor";
  static final int STATS = 4;
  private static final int WIRE_W = 140;
  private static final int SLAB_W = 146;
  private static final int STRIP_H = 28;
  private static final int SLAB_TILES = 4;
  private static final float STRIP_SHARE = 0.62F;
  private static final int ALERT_DETAIL_W = 140;
  private static final int CHART_POINTS = 120;
  private static final int SPARK_POINTS = 60;
  private static final List<String> FALLBACK = List.of(HudStatus.MSPT, HudStatus.MEMORY, "chunks", "entities");
  private static final Set<String> SAMPLERS = Set.of(MONITOR_SET, HudStatus.TPS, HudStatus.MSPT, HudStatus.MEMORY,
      HudStatus.MEMORY_USED, HudStatus.MEMORY_FREE);

  private final HudChart chart = new HudChart();
  private final TextFit serverFit = new TextFit();
  private final String brand = Lang.get("react.client.hud.brand");
  private final String budget = String.format(Locale.ROOT, "%.0f ms", Tokens.MSPT_BUDGET);
  private final String[] stats = new String[STATS];
  private final int[] segments = new int[STATS + 1];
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
    switch (frame.look().style()) {
      case STRIP:
        out.set(strip(draw, frame, false), STRIP_H);
        break;
      case SLAB:
        out.set(width(frame, SLAB_W), slabHeight());
        break;
      default:
        out.set(width(frame, WIRE_W), wireHeight());
        break;
    }
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    switch (frame.look().style()) {
      case STRIP:
        frame.look().style().skin().frame(draw, 0, 0, size.width, size.height, frame.theme(), FrameRole.HUD);
        strip(draw, frame, true);
        break;
      case SLAB:
        slab(draw, frame, size.width);
        break;
      default:
        wire(draw, frame, size.width, size.height);
        break;
    }
  }

  @Override
  public Set<String> samplers() {
    return SAMPLERS;
  }

  @Override
  public boolean widthAdjustable() {
    return Tokens.current().style() != Style.STRIP;
  }

  @Override
  public void close() {
    chart.close();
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

  private void refreshStats(HudData data) {
    List<HudFeed.Group> groups = data.groups();
    if (groups == groupsSeen) {
      return;
    }
    groupsSeen = groups;
    List<String> selected = selectStats(groups, STATS);
    statCount = selected.size();
    for (int index = 0; index < statCount; index++) {
      stats[index] = selected.get(index);
    }
  }

  private int wireHeight() {
    int rows = (statCount + 1) / 2;
    return Tokens.PAD * 2 + 12 + 22 + 14 + 26 + (rows > 0 ? 6 + rows * 18 + (rows - 1) * 5 : 0);
  }

  private int slabHeight() {
    int rows = (Math.min(statCount + 1, SLAB_TILES) + 1) / 2;
    return 8 + rows * 44 + (rows - 1) * 3;
  }

  private void wire(UiDraw draw, HudFrame frame, int w, int h) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    frame.look().style().skin().frame(draw, 0, 0, w, h, theme, FrameRole.HUD);
    int pad = Tokens.PAD;
    int inner = w - 2 * pad;
    int y = pad;
    draw.text(brand, pad, y, theme.line(), UiFont.CAPTION, true);
    String server = data.serverName();
    if (!server.isEmpty()) {
      int room = inner - draw.textWidth(brand, UiFont.CAPTION, true) - 8;
      right(draw, serverFit.fit(draw, 0, server, room, UiFont.CAPTION, false), w - pad, y, theme.sub(), UiFont.CAPTION,
          false);
    }
    y += 12;

    HudFeed.Sample tps = data.sample(HudStatus.TPS);
    int tpsColor = or(frame.fade(HudStatus.of(HudStatus.TPS, tps)), theme.text());
    String tpsText = tps.available ? tps.display : Tokens.MISSING;
    draw.text(tpsText, pad, y, tps.available ? tpsColor : theme.dim(), UiFont.HERO, false);
    int heroWidth = draw.textWidth(tpsText, UiFont.HERO, false);
    String unit = tps.available && !tps.suffix.isEmpty() ? tps.suffix : data.label(HudStatus.TPS);
    draw.text(unit, pad + heroWidth + 4, y + UiFont.HERO.size() - UiFont.BODY.size() - 1, theme.sub(), UiFont.BODY);
    y += 22;

    for (int notch = 0; notch <= 20; notch++) {
      int x = pad + notch * (inner - 1) / 20;
      draw.hairlineV(x, notch % 5 == 0 ? y : y + 4, y + 7, theme.dim());
    }
    draw.fill(pad, y + 7, pad + inner, y + 9, theme.faint());
    float fraction = HudStatus.fraction(HudStatus.TPS, tps, data);
    if (fraction == fraction) {
      draw.fill(pad, y + 7, pad + Math.round(inner * fraction), y + 9, tpsColor);
    }
    y += 14;

    int chartH = 26;
    chart.draw(draw, frame, data.history(HudStatus.MSPT), pad, y, inner, chartH, CHART_POINTS, 0.0F,
        Tokens.MSPT_BUDGET * 1.25F, theme.line(), false);
    int budgetY = Math.round(chart.y(Tokens.MSPT_BUDGET, y, chartH));
    dashed(draw, pad, pad + inner, budgetY, 3, 4, theme.sub());
    right(draw, budget, pad + inner, budgetY - UiFont.CAPTION.size() - 1, theme.sub(), UiFont.CAPTION, false);
    peak(draw, frame, pad, y, inner, chartH);
    y += chartH + 6;

    int column = (inner - 6) / 2;
    for (int index = 0; index < statCount; index++) {
      int x = pad + (index % 2) * (column + 6);
      int top = y + (index / 2) * 23;
      String id = stats[index];
      HudFeed.Sample sample = data.sample(id);
      String label = data.label(id);
      draw.text(label, x, top, theme.sub(), UiFont.CAPTION);
      value(draw, theme, sample, x, top + 9, UiFont.BODY, true, or(frame.fade(HudStatus.of(id, sample)),
          theme.text()), UiFont.CAPTION, label);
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

  private void slab(UiDraw draw, HudFrame frame, int w) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    Skin skin = frame.look().style().skin();
    int tiles = Math.min(statCount + 1, SLAB_TILES);
    int rows = (tiles + 1) / 2;
    int tileW = (w - 8 - 3) / 2;
    int tileH = 44;
    skin.frame(draw, 0, 0, w, 8 + rows * tileH + (rows - 1) * 3, theme, FrameRole.HUD);
    for (int index = 0; index < tiles; index++) {
      String id = index == 0 ? HudStatus.TPS : stats[index - 1];
      HudFeed.Sample sample = data.sample(id);
      int x = 4 + (index % 2) * (tileW + 3);
      int y = 4 + (index / 2) * (tileH + 3);
      int status = frame.fade(HudStatus.of(id, sample));
      skin.tile(draw, x, y, tileW, tileH, theme, status);
      String label = data.label(id);
      draw.text(label, x + 5, y + 5, theme.sub(), UiFont.CAPTION, true);
      value(draw, theme, sample, x + 5, y + 15, UiFont.HERO, false, or(status, theme.text()), UiFont.BODY, label);
      float fraction = HudStatus.fraction(id, sample, data);
      if (fraction == fraction) {
        int barY = y + tileH - 7;
        draw.fill(x + 5, barY, x + tileW - 5, barY + 2, theme.faint());
        draw.fill(x + 5, barY, x + 5 + Math.round((tileW - 10) * fraction), barY + 2, or(status, theme.line()));
      }
    }
  }

  /**
   * Lays out, and when {@code paint} draws, the strip; returns its width. Trailing values drop out so the strip, alert
   * included, stays within {@link #STRIP_SHARE} of the screen.
   */
  private int strip(UiDraw draw, HudFrame frame, boolean paint) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    int h = STRIP_H;
    int blockW = draw.textWidth(brand, UiFont.CAPTION, true) + 14;
    AlertBoard alerts = data.alerts();
    int limit = (int) (draw.width() * STRIP_SHARE / Math.max(HudPlacement.MIN_SCALE, frame.placement().scale()));
    int titleW = alerts.active() ? draw.textWidth(alerts.title(0), UiFont.BODY, true) : 0;
    int alertMin = alerts.active() ? titleW + 21 : 0;
    int total = blockW;
    int shown = 0;
    for (int index = -1; index < statCount; index++) {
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
      if (index >= 0 && total + span + alertMin > limit) {
        break;
      }
      total += span;
      shown = index + 2;
    }
    int alertW = 0;
    if (alerts.active()) {
      int room = Math.max(titleW, Math.min(ALERT_DETAIL_W, limit - total - 21));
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
      draw.text(label, x + 7, 4, theme.sub(), UiFont.CAPTION);
      value(draw, theme, sample, x + 7, lead ? 13 : memory ? 12 : 14, font, true,
          or(frame.fade(HudStatus.of(id, sample)), theme.text()), unit(font), label);
      if (memory) {
        float fraction = HudStatus.fraction(id, sample, data);
        draw.fill(x + 7, h - 5, x + 7 + width, h - 3, theme.dim());
        if (fraction == fraction) {
          draw.fill(x + 7, h - 5, x + 7 + Math.round(width * fraction), h - 3, theme.line());
        }
      }
      if (HudStatus.MSPT.equals(id)) {
        int sparkX = x + 7 + width + 5;
        chart.draw(draw, frame, data.history(id), sparkX, 7, 36, 14, SPARK_POINTS, 0.0F, Tokens.MSPT_BUDGET * 1.25F,
            theme.line(), false);
        dashed(draw, sparkX, sparkX + 36, Math.round(chart.y(Tokens.MSPT_BUDGET, 7, 14)), 2, 3, theme.dim());
        peak(draw, frame, sparkX, 7, 36, 14);
        width += 41;
      }
      x += width + 14;
      draw.hairlineV(x, 4, h - 4, theme.dim());
    }
    if (alertW > 0) {
      int color = frame.fade(or(alerts.color(0), Tokens.WARN));
      draw.fill(x + 1, 0, x + alertW, h, Tokens.alpha(color, 0.14F * frame.opacity()));
      draw.fill(x + 7, h / 2 - 1, x + 10, h / 2 + 2, color);
      draw.text(alerts.title(0), x + 14, 5, color, UiFont.BODY, true);
      draw.text(alertDetail, x + 14, 16, theme.sub(), UiFont.CAPTION);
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
}
