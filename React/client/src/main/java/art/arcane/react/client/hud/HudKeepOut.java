package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.List;

/**
 * Where the game draws its own HUD, in GUI units: crosshair, hotbar with the status bars above it, boss bars and
 * chat. HUD edit hatches these and snaps widgets to their edges; its own dock, strip and popovers never cover the
 * crosshair.
 */
final class HudKeepOut {
  /** Half the vanilla hotbar width. */
  private static final int BAR_HALF = 91;
  /** Hotbar plus hearts, food, armour and experience. */
  private static final int BARS_H = 49;
  private static final int BOSS_H = 24;
  private static final int CHAT_MAX_W = 320;
  private static final int CHAT_MAX_H = 90;
  /** Chat sits this far above the bottom edge. */
  private static final int CHAT_BOTTOM = 40;
  private static final int CROSSHAIR = 16;
  private static final int DOT = 4;

  final HudRect crosshair = new HudRect();
  final HudRect bars = new HudRect();
  final HudRect boss = new HudRect();
  final HudRect chat = new HudRect();
  private final List<HudRect> all = List.of(crosshair, bars, boss, chat);
  private final String barsLabel = Lang.get("react.client.hud.zone.bars");
  private final String bossLabel = Lang.get("react.client.hud.zone.boss");
  private final String chatLabel = Lang.get("react.client.hud.zone.chat");
  private int width = -1;
  private int height = -1;

  void layout(int screenW, int screenH) {
    if (screenW == width && screenH == height) {
      return;
    }
    width = screenW;
    height = screenH;
    int middle = screenW / 2;
    crosshair.set(middle - CROSSHAIR / 2, screenH / 2 - CROSSHAIR / 2, CROSSHAIR, CROSSHAIR);
    bars.set(middle - BAR_HALF, screenH - BARS_H, 2 * BAR_HALF, BARS_H);
    boss.set(middle - BAR_HALF, 0, 2 * BAR_HALF, BOSS_H);
    int chatW = Math.min(CHAT_MAX_W, Math.max(0, middle - BAR_HALF - 4));
    int chatH = Math.min(CHAT_MAX_H, Math.max(0, screenH / 3));
    chat.set(0, screenH - CHAT_BOTTOM - chatH, chatW, chatH);
  }

  List<HudRect> rects() {
    return all;
  }

  /** True when {@code rect} overlaps the crosshair zone. */
  boolean onCrosshair(HudRect rect) {
    return overlaps(rect, crosshair);
  }

  static boolean overlaps(HudRect a, HudRect b) {
    return a.w > 0 && b.w > 0 && a.x < b.right() && b.x < a.right() && a.y < b.bottom() && b.y < a.bottom();
  }

  int width() {
    return width;
  }

  int height() {
    return height;
  }

  /**
   * Puts a {@code w} by {@code h} surface beside {@code anchor}: below it, above it, at the screen's left or right
   * edge level with it, then at the top or bottom edge. It takes the first spot on screen that leaves the anchor, the
   * crosshair and {@code avoid} clear; failing that, the first clear of the anchor and the crosshair, then the first
   * clear of the crosshair, then the first on screen.
   */
  void place(int w, int h, HudRect anchor, HudRect avoid, int gap, HudRect out) {
    int x = clamp(anchor.x + anchor.w / 2 - w / 2, 4, width - w - 4);
    int[][] spots = {
        {clamp(anchor.x, 4, width - w - 4), anchor.bottom() + gap},
        {clamp(anchor.x, 4, width - w - 4), anchor.y - gap - h},
        {x, anchor.bottom() + gap},
        {x, anchor.y - gap - h},
        {4, clamp(anchor.y + anchor.h / 2 - h / 2, 4, height - h - 4)},
        {width - w - 4, clamp(anchor.y + anchor.h / 2 - h / 2, 4, height - h - 4)},
        {x, 4},
        {x, height - h - 4}};
    int fallback = -1;
    for (int pass = 0; pass < 3; pass++) {
      for (int index = 0; index < spots.length; index++) {
        out.set(spots[index][0], spots[index][1], w, h);
        boolean onScreen = out.x >= 0 && out.y >= 0 && out.right() <= width && out.bottom() <= height;
        if (!onScreen || onCrosshair(out)) {
          continue;
        }
        if (fallback < 0) {
          fallback = index;
        }
        boolean clearOfAnchor = !overlaps(out, anchor);
        boolean clearOfAvoid = avoid == null || !overlaps(out, avoid);
        if (pass == 2 || clearOfAnchor && (pass == 1 || clearOfAvoid)) {
          return;
        }
      }
    }
    int index = fallback < 0 ? 0 : fallback;
    out.set(spots[index][0], clamp(spots[index][1], 0, height - h), w, h);
  }

  /** Dots on a 4-unit screen grid with a dashed edge and the zone's name, in the theme's faint and dim. */
  void render(UiDraw draw, Theme theme) {
    hatch(draw, bars, barsLabel, theme);
    hatch(draw, boss, bossLabel, theme);
    hatch(draw, chat, chatLabel, theme);
    hatch(draw, crosshair, null, theme);
  }

  private static void hatch(UiDraw draw, HudRect zone, String label, Theme theme) {
    if (zone.w <= 0 || zone.h <= 0) {
      return;
    }
    int startX = (zone.x + DOT - 1) / DOT * DOT;
    int startY = (zone.y + DOT - 1) / DOT * DOT;
    for (int y = startY; y < zone.bottom(); y += DOT) {
      for (int x = startX; x < zone.right(); x += DOT) {
        draw.fill(x, y, x + 1, y + 1, theme.faint());
      }
    }
    BaseWidget.dashed(draw, zone.x, zone.right(), zone.y, 2, 2, theme.dim());
    BaseWidget.dashed(draw, zone.x, zone.right(), zone.bottom() - 1, 2, 2, theme.dim());
    for (int y = zone.y; y < zone.bottom(); y += 4) {
      draw.hairlineV(zone.x, y, Math.min(zone.bottom(), y + 2), theme.dim());
      draw.hairlineV(zone.right() - 1, y, Math.min(zone.bottom(), y + 2), theme.dim());
    }
    if (label != null && zone.h >= UiFont.CAPTION.size() + 4
        && draw.textWidth(label, UiFont.CAPTION) + 8 <= zone.w) {
      draw.text(label, zone.x + (zone.w - draw.textWidth(label, UiFont.CAPTION)) / 2,
          zone.y + (zone.h - UiFont.CAPTION.size()) / 2, theme.dim(), UiFont.CAPTION);
    }
  }

  private static int clamp(int value, int min, int max) {
    return Math.max(min, Math.min(Math.max(min, max), value));
  }
}
