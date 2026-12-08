package art.arcane.react.client.screen.maps;

import art.arcane.react.client.Lang;
import art.arcane.react.client.hud.MapProjectionChart;
import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.maps.MapEntry;
import art.arcane.react.client.maps.MapView;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiSurface;

/**
 * One renderer opened large: its live view at a wall size, drawn at the largest whole physical-pixel zoom that fits,
 * moved by zoom steps and panned by drag when it overflows.
 */
final class MapLarge {
  static final int MAX_ZOOM_STEPS = 8;
  static final int MAX_WALL_TILES = 32;

  private final MapClient client;
  private MapEntry entry;
  private MapView view;
  private int gridW = 1;
  private int gridH = 1;
  private int zoomSteps;
  private int factor = Integer.MIN_VALUE;
  private double panX;
  private double panY;
  private String wallText = Tokens.MISSING;
  private String zoomText = Tokens.MISSING;

  MapLarge(MapClient client) {
    this.client = client;
  }

  /** The renderer shown, or null. */
  MapEntry entry() {
    return entry;
  }

  int gridW() {
    return gridW;
  }

  int gridH() {
    return gridH;
  }

  String wallText() {
    return wallText;
  }

  String zoomText() {
    return zoomText;
  }

  int factor() {
    return factor;
  }

  /** Opens {@code next} at {@code w} by {@code h} tiles; a second open of the shown renderer keeps it. */
  void open(MapEntry next, int w, int h) {
    if (entry != null && entry.id().equals(next.id()) && view != null) {
      return;
    }
    entry = next;
    gridW = w;
    gridH = h;
    zoomSteps = 0;
    panX = 0;
    panY = 0;
    factor = Integer.MIN_VALUE;
    zoomText = Tokens.MISSING;
    reopen();
  }

  void close() {
    if (view != null) {
      view.close();
      view = null;
    }
    entry = null;
  }

  /** Whether the renderer lays out walls larger than one tile. */
  boolean wall() {
    return entry != null && (entry.maxGridW() > 1 || entry.maxGridH() > 1);
  }

  /** Grows or shrinks the wall by {@code delta} tiles a side; false when it could not. */
  boolean regrid(int delta) {
    if (!wall()) {
      return false;
    }
    int[] next = stepWall(gridW, gridH, entry.maxGridW(), entry.maxGridH(), delta);
    if (next[0] == gridW && next[1] == gridH) {
      return false;
    }
    gridW = next[0];
    gridH = next[1];
    zoomSteps = 0;
    reopen();
    return true;
  }

  void zoom(int delta) {
    zoomSteps = Math.max(-MAX_ZOOM_STEPS, Math.min(MAX_ZOOM_STEPS, zoomSteps + delta));
  }

  void pan(double dx, double dy) {
    panX -= dx;
    panY -= dy;
  }

  /** 0 loading, 1 live, 2 closed by the server. */
  int state() {
    MapView current = view;
    return current == null ? 0 : current.closed() ? 2 : current.frames() > 0 ? 1 : 0;
  }

  /** The server's reason for closing the view, empty while it is open. */
  String closedReason() {
    MapView current = view;
    return current == null || !current.closed() ? "" : current.closedReason();
  }

  /** The state word for the foot strip. */
  String stateLabel(String live, String loading) {
    String reason = closedReason();
    if (state() == 2) {
      return reason.isEmpty() ? Tokens.MISSING : Lang.get("react.client.maps.closed." + reason);
    }
    return state() == 1 ? live : loading;
  }

  /** The frame size in map pixels, for logs. */
  String frame() {
    MapView current = view;
    if (current == null || current.frames() == 0) {
      return "none";
    }
    return current.chart() == null ? current.pixelWidth() + "x" + current.pixelHeight() : "projection";
  }

  /** Draws the view centred in the area on its plate; false while there is no picture yet. */
  boolean render(UiDraw draw, Theme theme, int x, int y, int w, int h) {
    MapView current = view;
    UiSurface surface = current == null ? null : current.surface();
    MapProjectionChart chart = current == null ? null : current.chart();
    if (surface == null && chart == null) {
      return false;
    }
    int pixelW = current.pixelWidth();
    int pixelH = current.pixelHeight();
    double gui = Math.max(0.0001, draw.guiScale());
    int availableW = w - 2 * MapGallery.INSET;
    int availableH = h - 2 * MapGallery.INSET;
    if (availableW <= 0 || availableH <= 0) {
      return false;
    }
    double unit;
    double drawnW;
    double drawnH;
    if (chart != null) {
      double zoom = Math.pow(1.25, zoomSteps);
      int percent = (int) Math.round(zoom * 100);
      if (factor != percent) {
        factor = percent;
        zoomText = percent + "%";
      }
      unit = zoom;
      drawnW = availableW * zoom;
      drawnH = availableH * zoom;
    } else {
      int next = zoomFactor(pixelW, pixelH, availableW, availableH, gui, zoomSteps);
      if (next != factor) {
        factor = next;
        zoomText = zoomText(next);
      }
      unit = factor > 0 ? factor / gui : 1.0 / ((-factor) * gui);
      drawnW = pixelW * unit;
      drawnH = pixelH * unit;
    }
    panX = clampPan(panX, drawnW, w);
    panY = clampPan(panY, drawnH, h);
    double left = x + (drawnW <= w ? (w - drawnW) / 2.0 : -panX);
    double top = y + (drawnH <= h ? (h - drawnH) / 2.0 : -panY);
    left = Math.round(left * gui) / gui;
    top = Math.round(top * gui) / gui;
    draw.pushScissor(x, y, x + w, y + h);
    plate(draw, (int) Math.floor(left) - MapGallery.INSET, (int) Math.floor(top) - MapGallery.INSET,
        (int) Math.ceil(drawnW) + 2 * MapGallery.INSET, (int) Math.ceil(drawnH) + 2 * MapGallery.INSET, theme);
    if (chart != null) {
      chart.drawInGallery(draw, theme, (int) Math.round(left), (int) Math.round(top), (int) Math.round(drawnW),
          (int) Math.round(drawnH));
    } else {
      draw.pushPose();
      draw.translate((float) left, (float) top);
      draw.scale((float) unit);
      draw.blit(surface, 0, 0, pixelW, pixelH, 1.0F);
      draw.popPose();
    }
    draw.popScissor();
    return true;
  }

  private void reopen() {
    if (view != null) {
      view.close();
    }
    view = client.openView(entry.id(), gridW, gridH);
    wallText = MapsPlace.grid(gridW, gridH);
  }

  /** A map's plate: the panel colour with a hairline, so the map palette reads as content inside the UI. */
  static void plate(UiDraw draw, int x, int y, int w, int h, Theme theme) {
    draw.fill(x, y, x + w, y + h, theme.panel() | 0xFF000000);
    Chrome.outline(draw, x, y, w, h, theme.dim());
  }

  /** The wall one step larger or smaller, within the renderer's maximum and {@link #MAX_WALL_TILES}. */
  static int[] stepWall(int w, int h, int maxW, int maxH, int delta) {
    int nextW = Math.max(1, Math.min(maxW, w + delta));
    int nextH = Math.max(1, Math.min(maxH, h + delta));
    if (nextW * nextH > MAX_WALL_TILES) {
      return new int[] {w, h};
    }
    return new int[] {nextW, nextH};
  }

  /**
   * Physical pixels per map pixel: the largest whole multiple that fits the area, moved by the zoom steps; a negative
   * factor divides instead.
   */
  static int zoomFactor(int pixelW, int pixelH, int areaW, int areaH, double gui, int steps) {
    double fit = Math.min(areaW * gui / pixelW, areaH * gui / pixelH);
    int level = (fit >= 1.0 ? (int) Math.floor(fit) : 2 - (int) Math.ceil(1.0 / fit)) + steps;
    return level >= 1 ? level : -(2 - Math.max(-MAX_ZOOM_STEPS, level));
  }

  static String zoomText(int factor) {
    return factor > 0 ? "x" + factor : "x1/" + (-factor);
  }

  private static double clampPan(double pan, double drawn, int area) {
    return drawn <= area ? 0.0 : Math.max(0.0, Math.min(drawn - area, pan));
  }
}
