package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Digits;
import art.arcane.react.client.ui.kit.Reserve;

/**
 * The capture controls of the context bar: state word, sample count, duration, the interval stepper, START or STOP in
 * one fixed slot, and RESET. Every slot is sized by {@link Reserve} and laid out from the right, so no slot moves when
 * a value or the run label changes. Viewers see the readings and no buttons. Duration, then samples, drop when narrow.
 */
final class CaptureControls extends Component {
  private static final int STATE_GLYPH = 6;
  private static final int BUTTON_CHROME = 20;
  private final Profiler profiler;
  private final TraceWords words;
  private final Button run;
  private final Button reset;
  private final Button slower;
  private final Button faster;
  private final int stateW;
  private final int samplesW;
  private final int unitW;
  private final int durationW;
  private final int intervalW;
  private final int runW;
  private final int resetW;
  private boolean operate;
  private boolean showSamples;
  private boolean showDuration;
  private int stateX;
  private int samplesRight;
  private int durationRight;
  private int intervalX;

  CaptureControls(Profiler profiler, TraceWords words, Runnable resetAsked) {
    this.profiler = profiler;
    this.words = words;
    run = new Button(words.start, Glyph.PLAY, this::toggleRun);
    reset = new Button(words.reset, Glyph.RESET, resetAsked);
    slower = new Button("", Glyph.MINUS, () -> profiler.interval(-1));
    faster = new Button("", Glyph.PLUS, () -> profiler.interval(1));
    stateW = STATE_GLYPH + Tokens.GRID + Math.max(Reserve.text(words.running, UiFont.CAPTION),
        Reserve.text(words.stopped, UiFont.CAPTION));
    samplesW = Reserve.digits(9);
    unitW = Reserve.text(words.samplesUnit, UiFont.CAPTION);
    durationW = Reserve.text("00m 00s");
    int widest = 0;
    for (String label : words.intervals) {
      widest = Math.max(widest, Reserve.text(label));
    }
    intervalW = widest;
    runW = Math.max(Reserve.text(words.start), Reserve.text(words.stop)) + BUTTON_CHROME;
    resetW = Reserve.text(words.reset) + BUTTON_CHROME;
  }

  Button run() {
    return run;
  }

  Button reset() {
    return reset;
  }

  Button slower() {
    return slower;
  }

  Button faster() {
    return faster;
  }

  /** The width the controls need before duration and samples drop. */
  int essential() {
    return stateW + Tokens.PAD + stepperW() + Tokens.PAD + runW + Tokens.GRID + resetW;
  }

  /** True when the controls fit {@code width}. */
  boolean fits(int width) {
    return width >= essential();
  }

  private int stepperW() {
    return 2 * Tokens.TARGET + intervalW;
  }

  /** Lays the slots out for role {@code canOperate}; buttons are placed even for viewers, but never drawn or hit. */
  void layout(boolean canOperate) {
    operate = canOperate;
    int right = x + w;
    int buttonY = y + (h - Tokens.TARGET) / 2;
    reset.bounds(right - resetW, buttonY, resetW, Tokens.TARGET);
    right -= resetW + Tokens.GRID;
    run.bounds(right - runW, buttonY, runW, Tokens.TARGET);
    right -= runW + Tokens.PAD;
    faster.bounds(right - Tokens.TARGET, buttonY, Tokens.TARGET, Tokens.TARGET);
    right -= Tokens.TARGET;
    intervalX = right - intervalW;
    right = intervalX;
    slower.bounds(right - Tokens.TARGET, buttonY, Tokens.TARGET, Tokens.TARGET);
    right -= Tokens.TARGET + Tokens.PAD;
    int left = x + stateW + Tokens.PAD;
    showDuration = right - durationW >= left;
    if (showDuration) {
      durationRight = right;
      right -= durationW + Tokens.PAD;
    }
    showSamples = right - samplesW - Tokens.GRID - unitW >= left;
    if (showSamples) {
      samplesRight = right - unitW - Tokens.GRID;
    }
    stateX = x;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    layout(operate);
  }

  private void toggleRun() {
    if (profiler.running()) {
      profiler.stop();
    } else {
      profiler.start();
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    boolean running = profiler.running();
    boolean known = profiler.state() != null;
    int middle = Chrome.middle(draw, y, h, UiFont.BODY);
    int captionY = Chrome.middle(draw, y, h, UiFont.CAPTION);
    int stateInk = !known ? theme.sub() : running ? Tokens.GOOD : theme.sub();
    if (known) {
      draw.glyph(running ? Glyph.GOOD : Glyph.STOP, stateX, y + (h - STATE_GLYPH) / 2, STATE_GLYPH, stateInk);
    }
    draw.text(!known ? Tokens.MISSING : running ? words.running : words.stopped, stateX + STATE_GLYPH + Tokens.GRID,
        captionY, stateInk, UiFont.CAPTION, true);
    boolean strong = context.skin().strongValues();
    if (showSamples) {
      Digits.draw(draw, profiler.samplesText(), samplesRight, middle, theme.text(), UiFont.BODY, strong);
      draw.text(words.samplesUnit, samplesRight + Tokens.GRID, captionY, theme.sub(), UiFont.CAPTION);
    }
    if (showDuration) {
      Digits.draw(draw, profiler.durationText(), durationRight, middle, theme.sub(), UiFont.BODY, false);
    }
    String interval = words.intervals[profiler.intervalIndex()];
    boolean editable = profiler.editable();
    int labelW = draw.textWidth(interval, UiFont.BODY, true);
    draw.text(interval, intervalX + (intervalW - labelW) / 2, middle, editable ? theme.text() : theme.sub(),
        UiFont.BODY, true);
    if (!operate) {
      return;
    }
    Profiler.Request request = profiler.request();
    boolean pendingRun = request == Profiler.Request.START || request == Profiler.Request.STOP;
    run.label(running ? words.stop : words.start);
    run.glyph(running ? Glyph.STOP : Glyph.PLAY);
    run.weight(running ? ButtonWeight.NORMAL : ButtonWeight.PRIMARY);
    run.state(pendingRun ? ControlState.PENDING : profiler.canControl() ? ControlState.NORMAL : ControlState.DISABLED);
    reset.state(request == Profiler.Request.RESET ? ControlState.PENDING
        : profiler.canControl() ? ControlState.NORMAL : ControlState.DISABLED);
    int index = profiler.intervalIndex();
    slower.enabled(editable && index > 0);
    faster.enabled(editable && index < Profiler.INTERVALS.length - 1);
    slower.render(draw, context);
    faster.render(draw, context);
    run.render(draw, context);
    reset.render(draw, context);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!operate) {
      return false;
    }
    return run.mouse(event) || reset.mouse(event) || slower.mouse(event) || faster.mouse(event);
  }
}
