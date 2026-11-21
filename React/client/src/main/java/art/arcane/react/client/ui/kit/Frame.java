package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiMouseEvent;

/**
 * A skinned frame with a header; content goes inside {@link #contentX()} and friends. On open, and again when the style
 * changes, the skin's accent draws on over {@link Tokens#OPEN_MS} while content rises {@value #RISE} units into place.
 */
public final class Frame extends Component {
  public static final int RISE = 4;
  private final FrameRole role;
  private final Header header;
  private long openedAtMs = Long.MIN_VALUE;
  private long pulsedAtMs = Long.MIN_VALUE;
  private float reveal = 1.0F;

  public Frame(String title, FrameRole role) {
    this.header = new Header(title);
    this.role = role;
  }

  public void title(String value) {
    header.title(value);
  }

  public Header header() {
    return header;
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

  /** The open progress, 0..1, eased. */
  public float reveal() {
    return reveal;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    long start = Math.max(openedAtMs, context.restyledAtMs());
    reveal = start == Long.MIN_VALUE ? 1.0F : Motion.Ease.outCubic(Motion.progress(start, Tokens.OPEN_MS));
    float pulse = pulsedAtMs == Long.MIN_VALUE ? -1.0F : Motion.progress(pulsedAtMs, Tokens.PULSE_MS);
    context.skin().frame(draw, x, y, w, h, context.theme(), role, reveal, pulse >= 1.0F ? -1.0F : pulse);
    header.bounds(x + Tokens.PAD, y, w - 2 * Tokens.PAD, Tokens.HEADER);
    header.render(draw, context);
  }

  /** Call before drawing content: lifts it into place while the frame opens. */
  public void beginContent(UiDraw draw) {
    draw.pushPose();
    draw.translate(0.0F, (1.0F - reveal) * RISE);
  }

  /** Call after drawing content: fades it in under the frame's own colour while the frame opens. */
  public void endContent(UiDraw draw, RenderContext context) {
    draw.popPose();
    if (reveal < 1.0F) {
      int veil = Tokens.alpha(context.theme().panel(), 1.0F - reveal);
      draw.fill(contentX(), contentY(), contentX() + contentW(), contentY() + contentH(), veil);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    return header.mouse(event);
  }
}
