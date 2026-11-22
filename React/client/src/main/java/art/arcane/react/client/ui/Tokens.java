package art.arcane.react.client.ui;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Spacing, motion, status colours and the active {@link ClientLook}. The only source of colours. */
public final class Tokens {
  public static final int GRID = 4;
  public static final int PAD = 8;
  /** Every row that can be selected or clicked. */
  public static final int ROW = 16;
  /** A row holding a switch, field, stepper or slider; a pane foot; the palette field. */
  public static final int ROW_CONTROL = 20;
  /** Read-only label and value lines. */
  public static final int ROW_FACT = 12;
  /** The least hit size on both axes for anything clickable. */
  public static final int TARGET = 16;
  public static final int HEADER = 18;
  public static final int GUTTER = 8;
  public static final int COLUMNS = 12;

  /** Console regions, top to bottom: top bar, context bar, content, status line. */
  public static final int TOPBAR = 20;
  public static final int CONTEXT = 16;
  public static final int STATUS = 12;
  /** A pane's head; its foot, where it holds actions, is {@link #ROW_CONTROL}. */
  public static final int PANE_HEAD = 16;
  /** Screen margin on each side of the console frame. */
  public static final int FRAME_INSET = 12;
  public static final int FRAME_MAX_W = 736;
  public static final int FRAME_MAX_H = 414;
  /** Frame widths at which the content splits change, with {@link #BREAK_HYSTERESIS} either way. */
  public static final int BREAK_WIDE = 560;
  public static final int BREAK_REGULAR = 380;
  public static final int BREAK_HYSTERESIS = 8;

  public static final long OPEN_MS = 160L;
  public static final long TAB_MS = 120L;
  public static final long HOVER_MS = 80L;
  public static final long PRESS_MS = 60L;
  public static final long FOCUS_MS = 100L;
  public static final long SELECT_MS = 120L;
  public static final long SWAP_MS = 120L;
  public static final long PLACE_MS = 120L;
  public static final long DEPTH_MS = 140L;
  public static final long POPOVER_MS = 80L;
  public static final long TOOLTIP_DWELL_MS = 400L;
  public static final long TOOLTIP_MS = 100L;
  public static final long KNOB_MS = 120L;
  public static final long SETTLE_MS = 200L;
  public static final long PULSE_MS = 400L;
  public static final long TWEEN_MS = 150L;
  /** Time constant of eased bars, gauges, re-anchors and reflow. */
  public static final long APPROACH_MS = 70L;
  public static final long SCROLL_MS = 50L;
  public static final long SLIP_IN_MS = 200L;
  public static final long SLIP_HOLD_MS = 5_000L;
  public static final long SLIP_OUT_MS = 200L;
  /** A request with no answer after this prints that the server did not answer. */
  public static final long REQUEST_TIMEOUT_MS = 8_000L;
  public static final long INSPECTOR_RETURN_MS = 150L;
  public static final long THEME_FADE_MS = 200L;
  public static final long SWEEP_MS = 900L;

  /** Panel alpha of the console, of sheets, palettes, tooltips and popovers, and the HUD factor on widget opacity. */
  public static final float PANEL_CONSOLE = 0.94F;
  public static final float PANEL_OVERLAY = 0.98F;
  public static final float PANEL_HUD = 0.80F;
  /** Below this effective HUD panel alpha, labels draw in {@code theme.text}. */
  public static final float HUD_LABEL_ALPHA = 0.76F;

  public static final int GOOD = 0xFF4ADE80;
  public static final int WARN = 0xFFFFB547;
  public static final int BAD = 0xFFFF5468;
  /** Dark text on a filled line-colour block. */
  public static final int INK = 0xFF050A0E;
  /** The dimming behind a modal dialog. */
  public static final int SCRIM = 0x99000000;
  /** A status fill behind a value, at this alpha. */
  public static final float STATUS_TINT = 0.14F;

  /** TPS at or above this is good; the web panel's default warning line. */
  public static final float TPS_WARN = 18.0F;
  /** TPS below this is bad; the web panel's default critical line. */
  public static final float TPS_BAD = 10.0F;
  public static final float TPS_MAX = 20.0F;
  /** The tick budget in milliseconds; tick time at or above it is bad. */
  public static final float MSPT_BUDGET = 50.0F;

  /** Shown in place of a missing value. */
  public static final String MISSING = "--";
  /** Series colours are the theme line at these alphas, by rank; later ranks fold into "other". */
  public static final int SERIES_COUNT = 6;
  private static final float[] SERIES_ALPHA = {1.0F, 0.72F, 0.52F, 0.36F, 0.24F, 0.14F};

  private static final List<Consumer<ClientLook>> LISTENERS = new CopyOnWriteArrayList<>();
  private static volatile ClientLook current = ClientLook.DEFAULT;
  private static volatile ClientLook previous = ClientLook.DEFAULT;
  private static volatile long changedAtMs = Long.MIN_VALUE;

  private Tokens() {
  }

  public static ClientLook current() {
    return current;
  }

  /** The look before the last change, for the {@link #THEME_FADE_MS} cross-fade. */
  public static ClientLook previous() {
    return previous;
  }

  public static long changedAtMs() {
    return changedAtMs;
  }

  public static void look(ClientLook look) {
    if (look.equals(current)) {
      return;
    }
    previous = current;
    current = look;
    changedAtMs = Motion.now();
    for (Consumer<ClientLook> listener : LISTENERS) {
      listener.accept(look);
    }
  }

  public static void theme(Theme theme) {
    look(new ClientLook(theme, current.style()));
  }

  public static void style(Style style) {
    look(new ClientLook(current.theme(), style));
  }

  public static void cycleTheme() {
    theme(current.theme().next());
  }

  public static void listen(Consumer<ClientLook> listener) {
    LISTENERS.add(listener);
  }

  public static void unlisten(Consumer<ClientLook> listener) {
    LISTENERS.remove(listener);
  }

  /** The colour of series {@code rank} (0 is the largest). */
  public static int series(Theme theme, int rank) {
    if (rank < 0 || rank >= SERIES_COUNT) {
      return seriesOther(theme);
    }
    return alpha(theme.lineRgb(), SERIES_ALPHA[rank]);
  }

  public static int seriesOther(Theme theme) {
    return theme.faint();
  }

  /**
   * The HUD panel alpha for {@code theme}: {@link #PANEL_HUD} times the widget opacity, read as the ratio of the
   * theme's panel alpha to its base theme's, so a theme faded by a widget's opacity carries it.
   */
  public static float hudPanelAlpha(Theme theme) {
    int base = Theme.byId(theme.id()).panel() >>> 24;
    float opacity = base == 0 ? 1.0F : Math.min(1.0F, (theme.panel() >>> 24) / (float) base);
    return PANEL_HUD * opacity;
  }

  /** The colour of HUD labels: {@code theme.sub}, or {@code theme.text} once the panel is below {@link #HUD_LABEL_ALPHA}. */
  public static int hudLabel(Theme theme) {
    return hudPanelAlpha(theme) < HUD_LABEL_ALPHA ? theme.text() : theme.sub();
  }

  /** {@code rgb} with {@code alpha} in 0..1. */
  public static int alpha(int rgb, float alpha) {
    int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
    return (a << 24) | (rgb & 0xFFFFFF);
  }
}
