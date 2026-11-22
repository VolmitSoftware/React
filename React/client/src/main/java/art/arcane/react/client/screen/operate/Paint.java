package art.arcane.react.client.screen.operate;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiState;

/** Drawing shared by the operate tabs, all through the active skin and theme. */
public final class Paint {
  public static final int BUTTON_H = 14;
  public static final int SWITCH_W = 18;
  public static final int SWITCH_H = 9;
  private static final long LOADING_SWEEP_MS = 900L;
  private static int lastStatus = Integer.MIN_VALUE;
  private static String lastStatusText;

  private Paint() {
  }

  public static boolean hover(RenderContext context, int x, int y, int w, int h) {
    return context.mouseX() >= x && context.mouseY() >= y && context.mouseX() < x + w && context.mouseY() < y + h;
  }

  /** A skinned button; registers its hit only when enabled. */
  public static void button(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h, String label,
                     Glyph glyph, boolean enabled, boolean selected, int code, int arg) {
    UiState state;
    if (!enabled) {
      state = UiState.DISABLED;
    } else if (selected) {
      state = UiState.SELECTED;
    } else if (hover(context, x, y, w, h)) {
      state = UiState.HOVER;
    } else {
      state = UiState.IDLE;
    }
    context.skin().button(draw, x, y, w, h, context.theme(), label, glyph, state);
    if (enabled) {
      hits.add(x, y, w, h, code, arg);
    }
  }

  /** Width a button needs for {@code label} and an optional glyph. */
  public static int buttonWidth(UiDraw draw, String label, Glyph glyph) {
    int text = label.isEmpty() ? 0 : draw.textWidth(label, UiFont.CAPTION, true);
    return text + (glyph == null ? 0 : 9 + (label.isEmpty() ? 0 : 3)) + 10;
  }

  public static void tab(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h, String label, Glyph glyph,
                  boolean selected, int code, int arg) {
    UiState state = selected ? UiState.SELECTED : hover(context, x, y, w, h) ? UiState.HOVER : UiState.IDLE;
    context.skin().tab(draw, x, y, w, h, context.theme(), label, glyph, state);
    hits.add(x, y, w, h, code, arg);
  }

  /** An on/off switch; dimmed and inert when not {@code enabled}. */
  public static void toggle(UiDraw draw, RenderContext context, Hits hits, int x, int y, boolean on, boolean enabled, int code,
                     int arg) {
    Theme theme = context.theme();
    int edge = enabled ? theme.line() : theme.dim();
    draw.fill(x, y, x + SWITCH_W, y + SWITCH_H, on ? Tokens.alpha(theme.lineRgb(), enabled ? 0.28F : 0.12F) : theme.faint());
    outline(draw, x, y, SWITCH_W, SWITCH_H, edge);
    int knob = SWITCH_H - 4;
    int knobX = on ? x + SWITCH_W - 2 - knob : x + 2;
    draw.fill(knobX, y + 2, knobX + knob, y + 2 + knob, on ? edge : theme.sub());
    if (enabled) {
      hits.add(x - 2, y - 2, SWITCH_W + 4, SWITCH_H + 4, code, arg);
    }
  }

  public static void outline(UiDraw draw, int x, int y, int w, int h, int argb) {
    draw.hairlineH(x, x + w, y, argb);
    draw.hairlineH(x, x + w, y + h - 1, argb);
    draw.hairlineV(x, y, y + h, argb);
    draw.hairlineV(x + w - 1, y, y + h, argb);
  }

  /** A horizontal share bar on a faint track. */
  public static void bar(UiDraw draw, Theme theme, int x, int y, int w, int h, float share, int argb) {
    draw.fill(x, y, x + w, y + h, theme.faint());
    int filled = Math.round(w * Math.max(0.0F, Math.min(1.0F, share)));
    if (filled > 0) {
      draw.fill(x, y, x + filled, y + h, argb);
    }
  }

  /** A dotted leader between two columns. */
  public static void leader(UiDraw draw, Theme theme, int x0, int x1, int y) {
    for (int x = x0; x < x1; x += 3) {
      draw.fill(x, y, x + 1, y + 1, theme.dim());
    }
  }

  public static int textY(UiDraw draw, int y, int h, UiFont font) {
    return y + (h - draw.lineHeight(font)) / 2;
  }

  public static void rightText(UiDraw draw, String text, int right, int y, int argb, UiFont font, boolean strong) {
    draw.text(text, right - draw.textWidth(text, font, strong), y, argb, font, strong);
  }

  /** A caption-sized column heading, upper case. */
  public static void caption(UiDraw draw, Theme theme, String text, int x, int y) {
    draw.text(text, x, y, theme.sub(), UiFont.CAPTION, true);
  }

  /**
   * Loading, error and empty states for a resource rectangle. Returns true when the caller should draw content: the
   * resource holds a value. Loading draws only the sweep along the top edge.
   */
  static boolean state(UiDraw draw, RenderContext context, OperateApi.Resource<?> resource, int x, int y, int w, int h) {
    if (resource.value() != null) {
      if (resource.state() == ApiHandle.State.ERROR) {
        error(draw, context, resource.status(), x, y + h - draw.lineHeight(UiFont.CAPTION));
      }
      return true;
    }
    if (resource.state() == ApiHandle.State.ERROR) {
      error(draw, context, resource.status(), x, y);
      return false;
    }
    loading(draw, context, x, y, w);
    return false;
  }

  public static void loading(UiDraw draw, RenderContext context, int x, int y, int w) {
    float t = Motion.reduced() ? 1.0F : (context.nowMs() % LOADING_SWEEP_MS) / (float) LOADING_SWEEP_MS;
    int span = Math.max(8, w / 6);
    int start = x + Math.round((w - span) * t);
    draw.hairlineH(start, start + span, y, context.theme().line());
  }

  public static void error(UiDraw draw, RenderContext context, int status, int x, int y) {
    draw.glyph(Glyph.BAD, x, y, 7, Tokens.BAD);
    draw.text(statusText(status), x + 10, y, Tokens.BAD, UiFont.CAPTION, true);
  }

  public static String statusText(int status) {
    if (status != lastStatus || lastStatusText == null) {
      if (status == 401 || status == 403) {
        lastStatusText = Lang.get("react.client.operate.denied");
      } else if (status == 0) {
        lastStatusText = Lang.get("react.client.operate.offline");
      } else {
        lastStatusText = Lang.get("react.client.operate.error", status);
      }
      lastStatus = status;
    }
    return lastStatusText;
  }

  /** A single-line text input. */
  public static void input(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h, String text,
                    boolean focused, boolean valid, boolean enabled, Fitter fitter, int code, int arg) {
    Theme theme = context.theme();
    draw.fill(x, y, x + w, y + h, focused ? Tokens.alpha(theme.lineRgb(), 0.14F) : theme.faint());
    int edge = !valid ? Tokens.BAD : focused ? theme.line() : enabled && hover(context, x, y, w, h) ? theme.sub() : theme.dim();
    draw.hairlineH(x, x + w, y + h - 1, edge);
    if (!valid) {
      outline(draw, x, y, w, h, Tokens.BAD);
    }
    String shown = fitter.fit(draw, text, w - 8, UiFont.BODY, false, context.style());
    int textY = textY(draw, y, h, UiFont.BODY);
    draw.text(shown, x + 3, textY, enabled ? theme.text() : theme.sub(), UiFont.BODY);
    if (focused && (Motion.reduced() || context.nowMs() / 500L % 2L == 0L)) {
      int caret = x + 3 + draw.textWidth(shown, UiFont.BODY, false) + 1;
      draw.hairlineV(caret, textY, textY + draw.lineHeight(UiFont.BODY), theme.line());
    }
    if (enabled) {
      hits.add(x, y, w, h, code, arg);
    }
  }
}
