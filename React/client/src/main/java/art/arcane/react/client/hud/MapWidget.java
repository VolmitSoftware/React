package art.arcane.react.client.hud;

import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.maps.MapView;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

import java.util.Set;

/**
 * A live map pin. Statistical projections use the HUD chart style and streamed pixels retain their map palette.
 */
public final class MapWidget extends BaseWidget {
  private static final int NATURAL_W = 96;
  private static final int INSET = 2;

  private final MapClient client;
  private final int gridW;
  private final int gridH;
  private static final long REOPEN_MS = 5_000L;

  private MapView view;
  private long openedAtMs = Long.MIN_VALUE;

  public MapWidget(HudWidgetSpec spec) {
    this(spec, MapClient.get());
  }

  MapWidget(HudWidgetSpec spec, MapClient client) {
    super(spec);
    this.client = client;
    int[] grid = grid(spec.variant());
    gridW = grid[0];
    gridH = grid[1];
  }

  /** Map widgets keep their tile grid in the variant as {@code <w>x<h>}; 1x1 when absent. */
  static int[] grid(String variant) {
    int split = variant.indexOf('x');
    if (split > 0) {
      try {
        int w = Integer.parseInt(variant.substring(0, split));
        int h = Integer.parseInt(variant.substring(split + 1));
        if (w >= 1 && w <= 8 && h >= 1 && h <= 8) {
          return new int[] {w, h};
        }
      } catch (NumberFormatException ignored) {
        return new int[] {1, 1};
      }
    }
    return new int[] {1, 1};
  }

  @Override
  protected int naturalWidth(UiDraw draw, HudFrame frame) {
    return NATURAL_W;
  }

  @Override
  protected int naturalHeight(UiDraw draw, HudFrame frame, int width) {
    return Math.round(width * gridH / (float) gridW);
  }

  @Override
  public void minimum(Size out) {
    out.set(24, 24);
  }

  /**
   * Physical pixels per map pixel: the largest whole number that fits {@code areaW} by {@code areaH} widget units at
   * {@code pixelScale}; below 1 a negative divisor, so the map always lands on whole pixels.
   */
  static int pixelsPerMapPixel(int pixelW, int pixelH, int areaW, int areaH, double pixelScale) {
    double fit = Math.min(areaW * pixelScale / pixelW, areaH * pixelScale / pixelH);
    return fit >= 1.0 ? (int) Math.floor(fit) : -(int) Math.ceil(1.0 / Math.max(1e-6, fit));
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    int w = size.width;
    int h = size.height;
    frame(draw, frame, w, h, 0);
    updateView(frame.nowMs());
    int areaW = w - 2 * INSET;
    int areaH = h - 2 * INSET;
    if (view != null && view.chart() != null) {
      view.chart().draw(draw, theme, INSET, INSET, areaW, areaH, frame.pixelScale(), frame.opacity());
      return;
    }
    UiSurface surface = view == null ? null : view.surface();
    if (surface == null) {
      if (spec.source().isEmpty() || frame.editing()) {
        draw.text(spec.source().isEmpty() ? Tokens.MISSING : spec.source(), Tokens.PAD, Tokens.PAD, theme.dim(),
            UiFont.CAPTION);
      }
      return;
    }
    draw.fill(INSET, INSET, INSET + areaW, INSET + areaH, frame.fade(Tokens.INK));
    double scale = Math.max(1e-3, frame.pixelScale());
    int level = pixelsPerMapPixel(surface.pixelWidth(), surface.pixelHeight(), areaW, areaH, scale);
    double unit = level > 0 ? level / scale : 1.0 / (-level * scale);
    double left = INSET + (areaW - surface.pixelWidth() * unit) / 2.0;
    double top = INSET + (areaH - surface.pixelHeight() * unit) / 2.0;
    draw.pushPose();
    draw.translate((float) (Math.round(left * scale) / scale), (float) (Math.round(top * scale) / scale));
    draw.scale((float) unit);
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), frame.opacity());
    draw.popPose();
  }

  @Override
  public Set<String> samplers() {
    return Set.of();
  }

  @Override
  public void close() {
    openedAtMs = Long.MIN_VALUE;
    if (view != null) {
      view.close();
      view = null;
    }
  }

  private void updateView(long nowMs) {
    if (spec.source().isEmpty() || !client.ready()) {
      close();
      return;
    }
    if ((view == null || view.closed()) && (openedAtMs == Long.MIN_VALUE || nowMs - openedAtMs >= REOPEN_MS)) {
      openedAtMs = nowMs;
      view = client.openView(spec.source(), gridW, gridH);
    }
  }
}
