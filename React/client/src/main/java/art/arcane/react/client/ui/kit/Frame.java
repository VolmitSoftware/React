package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

/** A skinned frame with a header; content goes inside {@link #contentX()} and friends. */
public final class Frame extends Component {
  private final FrameRole role;
  private String title;
  private long openedAtMs = Long.MIN_VALUE;
  private long pulsedAtMs = Long.MIN_VALUE;

  public Frame(String title, FrameRole role) {
    this.title = title;
    this.role = role;
  }

  public void title(String value) {
    title = value;
  }

  /** Starts the open animation. */
  public void open(long nowMs) {
    openedAtMs = nowMs;
  }

  /** Sends one pulse along the accent edge: call once per data arrival. */
  public void pulse(long nowMs) {
    pulsedAtMs = nowMs;
  }

  public int contentX() {
    return x + Tokens.PAD;
  }

  public int contentY() {
    return y + Tokens.HEADER;
  }

  public int contentW() {
    return Math.max(0, w - 2 * Tokens.PAD);
  }

  public int contentH() {
    return Math.max(0, h - Tokens.HEADER - Tokens.PAD);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    float reveal = openedAtMs == Long.MIN_VALUE ? 1.0F : Motion.Ease.outCubic(Motion.progress(openedAtMs, Tokens.OPEN_MS));
    float pulse = pulsedAtMs == Long.MIN_VALUE ? -1.0F : Motion.progress(pulsedAtMs, Tokens.PULSE_MS);
    context.skin().frame(draw, x, y, w, h, context.theme(), role, reveal, pulse >= 1.0F ? -1.0F : pulse);
    context.skin().header(draw, x + Tokens.PAD, y, w - 2 * Tokens.PAD, Tokens.HEADER, context.theme(), title);
  }
}
