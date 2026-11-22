package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;

import java.util.Set;

/**
 * What a widget renders from in one frame. The renderer keeps one per widget and reuses it across frames, so the
 * widget's faded theme is only rebuilt when the look, the opacity or a theme cross-fade step changes.
 */
public final class HudFrame {
  private static final int FADE_STEPS = 8;

  private long nowMs;
  private ClientLook look = ClientLook.DEFAULT;
  private HudFeed feed;
  private HudData data;
  private HudPlacement placement;
  private double pixelScale = 1.0;
  private boolean editing;
  private boolean alertsInline;
  private Set<String> elsewhere = Set.of();
  private int boxW;
  private int boxH;
  private int maxW = Integer.MAX_VALUE;
  private int maxH = Integer.MAX_VALUE;
  private Theme theme = Theme.MONO;
  private Theme themeFrom;
  private Theme themeTo;
  private int themeStep = -1;
  private float themeOpacity = -1.0F;

  public HudFrame set(long now, HudFeed source, HudPlacement place) {
    nowMs = now;
    look = Tokens.current();
    feed = source;
    placement = place;
    return this;
  }

  /** {@code pixels} is physical pixels per widget unit: the GUI scale, the layout factor and the placement's scale. */
  public HudFrame set(long now, HudData source, HudPlacement place, double pixels, boolean edit) {
    nowMs = now;
    look = Tokens.current();
    data = source;
    placement = place;
    pixelScale = pixels;
    editing = edit;
    return this;
  }

  /**
   * The box the placement asks for, in widget units, 0 on an axis the widget sizes itself, and the most that fits the
   * screen.
   */
  public HudFrame box(int width, int height, int maxWidth, int maxHeight) {
    boxW = width;
    boxH = height;
    maxW = maxWidth;
    maxH = maxHeight;
    return this;
  }

  public int boxW() {
    return boxW;
  }

  public int boxH() {
    return boxH;
  }

  public int maxW() {
    return maxW;
  }

  public int maxH() {
    return maxH;
  }

  public long nowMs() {
    return nowMs;
  }

  public ClientLook look() {
    return look;
  }

  public HudFeed feed() {
    return feed;
  }

  public HudData data() {
    return data;
  }

  public HudPlacement placement() {
    return placement;
  }

  public double pixelScale() {
    return pixelScale;
  }

  /** True inside the HUD editor, where empty widgets still show so they can be placed. */
  public boolean editing() {
    return editing;
  }

  /** True when a monitor in its row form shows alerts inline, so the alerts widget stays out of the way. */
  public boolean alertsInline() {
    return alertsInline;
  }

  void alertsInline(boolean value) {
    alertsInline = value;
  }

  /** Sampler ids other visible widgets of the layout already show, so the monitor does not repeat them. */
  public Set<String> elsewhere() {
    return elsewhere;
  }

  void elsewhere(Set<String> value) {
    elsewhere = value;
  }

  /** Label colour: {@code theme.sub} over a solid enough panel, {@code theme.text} once the panel thins out. */
  public int label() {
    return opacity() * Tokens.PANEL_HUD < Tokens.HUD_LABEL_ALPHA ? theme().text() : theme().sub();
  }

  public float opacity() {
    return placement == null ? 1.0F : (float) placement.opacity();
  }

  /** The active theme at this widget's opacity, cross-faded for {@link Tokens#THEME_FADE_MS} after a change. */
  public Theme theme() {
    Theme to = look.theme();
    Theme from = Tokens.previous().theme();
    int step = FADE_STEPS;
    if (from != to) {
      step = Math.round(Motion.progress(Tokens.changedAtMs(), Tokens.THEME_FADE_MS) * FADE_STEPS);
    }
    float opacity = opacity();
    if (step != themeStep || to != themeTo || from != themeFrom || opacity != themeOpacity) {
      themeStep = step;
      themeTo = to;
      themeFrom = from;
      themeOpacity = opacity;
      theme = faded(from, to, step / (float) FADE_STEPS, opacity);
    }
    return theme;
  }

  /** {@code argb} at this widget's opacity. */
  public int fade(int argb) {
    return scaleAlpha(argb, opacity());
  }

  static Theme faded(Theme from, Theme to, float t, float opacity) {
    if (t >= 1.0F && opacity >= 1.0F) {
      return to;
    }
    return new Theme(to.id(), mix(from.line(), to.line(), t, opacity), Motion.mix(from.lineRgb(), to.lineRgb(), t),
        mix(from.dim(), to.dim(), t, opacity), mix(from.faint(), to.faint(), t, opacity),
        mix(from.text(), to.text(), t, opacity), mix(from.sub(), to.sub(), t, opacity),
        mix(from.panel(), to.panel(), t, opacity));
  }

  private static int mix(int from, int to, float t, float opacity) {
    return scaleAlpha(Motion.mix(from, to, t), opacity);
  }

  static int scaleAlpha(int argb, float opacity) {
    if (opacity >= 1.0F) {
      return argb;
    }
    int alpha = Math.max(1, Math.round(((argb >>> 24) & 0xFF) * opacity));
    return (alpha << 24) | (argb & 0xFFFFFF);
  }
}
