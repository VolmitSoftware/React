package art.arcane.react.client.ui;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Spacing, motion, status colours and the active {@link ClientLook}. The only source of colours. */
public final class Tokens {
  public static final int GRID = 4;
  public static final int PAD = 8;
  public static final int ROW = 14;
  public static final int HEADER = 18;
  public static final int GUTTER = 8;
  public static final int COLUMNS = 12;
  public static final int CONSOLE_MAX_W = 520;
  public static final int CONSOLE_MAX_H = 320;

  public static final long OPEN_MS = 140L;
  public static final long TAB_MS = 120L;
  public static final long HOVER_MS = 80L;
  public static final long SETTLE_MS = 200L;
  public static final long PULSE_MS = 400L;
  public static final long TWEEN_MS = 150L;
  public static final long THEME_FADE_MS = 200L;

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

  /** {@code rgb} with {@code alpha} in 0..1. */
  public static int alpha(int rgb, float alpha) {
    int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
    return (a << 24) | (rgb & 0xFFFFFF);
  }
}
