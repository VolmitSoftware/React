package art.arcane.react.client.ui;

/**
 * Per-frame state handed to components. One instance is reused across frames. While a theme change settles
 * ({@link Tokens#THEME_FADE_MS}) {@link #theme()} is a blend of the old and new theme in 32 cached steps.
 */
public final class RenderContext {
  private static final int FADE_STEPS = 32;
  private static Theme fadeFrom;
  private static Theme fadeTo;
  private static Theme[] fadeSteps = new Theme[0];

  private int mouseX;
  private int mouseY;
  private long nowMs;
  private ClientLook look = ClientLook.DEFAULT;
  private Theme theme = Theme.MONO;
  private long restyledAtMs = Long.MIN_VALUE;

  public RenderContext set(int mouseX, int mouseY, long nowMs) {
    this.mouseX = mouseX;
    this.mouseY = mouseY;
    this.nowMs = nowMs;
    this.look = Tokens.current();
    long changed = Tokens.changedAtMs();
    ClientLook before = Tokens.previous();
    float t = changed == Long.MIN_VALUE ? 1.0F : Motion.progress(changed, Tokens.THEME_FADE_MS);
    this.theme = t >= 1.0F ? look.theme() : blend(before.theme(), look.theme(), t);
    this.restyledAtMs = before.style() != look.style() ? changed : Long.MIN_VALUE;
    return this;
  }

  public int mouseX() {
    return mouseX;
  }

  public int mouseY() {
    return mouseY;
  }

  public long nowMs() {
    return nowMs;
  }

  public ClientLook look() {
    return look;
  }

  public Theme theme() {
    return theme;
  }

  public Style style() {
    return look.style();
  }

  public Skin skin() {
    return look.style().skin();
  }

  /** When the style last changed, so frames redraw their accent; {@link Long#MIN_VALUE} if it has not. */
  public long restyledAtMs() {
    return restyledAtMs;
  }

  /** The cached theme {@code t} of the way from {@code from} to {@code to}. */
  static synchronized Theme blend(Theme from, Theme to, float t) {
    if (from.equals(to)) {
      return to;
    }
    if (from != fadeFrom || to != fadeTo) {
      fadeFrom = from;
      fadeTo = to;
      fadeSteps = new Theme[FADE_STEPS + 1];
    }
    int step = Math.max(0, Math.min(FADE_STEPS, Math.round(t * FADE_STEPS)));
    Theme cached = fadeSteps[step];
    if (cached == null) {
      float amount = step / (float) FADE_STEPS;
      cached = new Theme(to.id(), Motion.mix(from.line(), to.line(), amount),
          Motion.mix(from.lineRgb(), to.lineRgb(), amount) & 0xFFFFFF, Motion.mix(from.dim(), to.dim(), amount),
          Motion.mix(from.faint(), to.faint(), amount), Motion.mix(from.text(), to.text(), amount),
          Motion.mix(from.sub(), to.sub(), amount), Motion.mix(from.panel(), to.panel(), amount));
      fadeSteps[step] = cached;
    }
    return cached;
  }
}
