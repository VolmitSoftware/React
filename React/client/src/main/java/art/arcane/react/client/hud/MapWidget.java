package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.maps.MapView;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

import java.util.Set;

/** A live server map renderer, streamed through {@link MapView} and drawn nearest-neighbour. */
public final class MapWidget extends BaseWidget {
  private static final int NATURAL_W = 96;

  private final int gridW;
  private final int gridH;
  private static final long REOPEN_MS = 5_000L;

  private MapView view;
  private long openedAtMs = Long.MIN_VALUE;

  public MapWidget(HudWidgetSpec spec) {
    super(spec);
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
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    int width = width(frame, NATURAL_W);
    out.set(width, Math.round(width * gridH / (float) gridW));
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    frame.look().style().skin().frame(draw, 0, 0, size.width, size.height, theme, FrameRole.HUD);
    UiSurface surface = surface(frame.nowMs());
    if (surface != null) {
      draw.blit(surface, 1, 1, size.width - 2, size.height - 2, frame.opacity());
    } else if (spec.source().isEmpty() || frame.editing()) {
      draw.text(spec.source().isEmpty() ? Tokens.MISSING : spec.source(), Tokens.PAD, Tokens.PAD, theme.dim(),
          UiFont.CAPTION);
    }
  }

  @Override
  public Set<String> samplers() {
    return Set.of();
  }

  @Override
  public void close() {
    if (view != null) {
      view.close();
      view = null;
    }
  }

  private UiSurface surface(long nowMs) {
    if (spec.source().isEmpty() || !ReactClient.session().has(ClientCapabilities.MAPS)) {
      close();
      return null;
    }
    if ((view == null || view.closed()) && (openedAtMs == Long.MIN_VALUE || nowMs - openedAtMs >= REOPEN_MS)) {
      openedAtMs = nowMs;
      view = MapView.open(spec.source(), gridW, gridH);
    }
    return view == null ? null : view.surface();
  }
}
