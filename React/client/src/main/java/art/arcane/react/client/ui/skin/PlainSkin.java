package art.arcane.react.client.ui.skin;

import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.FieldState;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

/**
 * The plain skin all three styles share until each draws its own: flat panels, hairlines and outlines, with every
 * state of the redesign told apart by shape as well as colour.
 */
public class PlainSkin implements Skin {
  private static final int DASH = 2;

  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, int statusArgb) {
    float alpha = role == FrameRole.HUD ? Tokens.PANEL_HUD : role == FrameRole.CONSOLE ? Tokens.PANEL_CONSOLE
        : Tokens.PANEL_OVERLAY;
    draw.fill(x, y, x + w, y + h, Tokens.alpha(theme.panel(), alpha));
    Chrome.outline(draw, x, y, w, h, theme.dim());
    int edge = Math.round(w * Math.max(0.0F, Math.min(1.0F, reveal)));
    if (edge > 0 && role != FrameRole.TOOLTIP) {
      Chrome.lineH(draw, x, x + edge, y, 1, statusArgb != 0 ? statusArgb : theme.line());
    }
  }

  @Override
  public void pane(UiDraw draw, int x, int y, int w, int h, Theme theme, PaneRole role) {
    if (role == PaneRole.STRIP) {
      draw.hairlineH(x, x + w, y, theme.dim());
    }
  }

  @Override
  public void paneHead(UiDraw draw, int x, int y, int w, int h, Theme theme) {
    draw.hairlineH(x, x + w, y + h - 1, theme.faint());
  }

  @Override
  public void divider(UiDraw draw, int x0, int y0, int x1, int y1, Theme theme) {
    if (y0 == y1) {
      draw.hairlineH(Math.min(x0, x1), Math.max(x0, x1), y0, theme.dim());
    } else {
      draw.hairlineV(x0, Math.min(y0, y1), Math.max(y0, y1), theme.dim());
    }
  }

  @Override
  public void place(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, boolean locked) {
    if (hover > 0.0F && !locked) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), hover));
    }
    if (selected > 0.0F) {
      Chrome.lineAbove(draw, x, x + w, y + h, 1, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public void row(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, RowState state) {
    float wash = Math.max(hover, selected);
    if (wash > 0.0F) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), wash));
    }
    if (selected > 0.0F) {
      draw.fill(x, y, x + 2, y + h, Chrome.fade(theme.line(), selected));
    } else if (hover > 0.0F) {
      draw.fill(x, y, x + 1, y + h, Chrome.fade(theme.line(), hover));
    }
    if (state == RowState.DISABLED || state == RowState.PENDING) {
      dashed(draw, x, y, w, h, theme.dim());
    }
  }

  @Override
  public void button(UiDraw draw, int x, int y, int w, int h, Theme theme, ButtonWeight weight, float hover,
      float press, ControlState state) {
    if (state != ControlState.NORMAL) {
      dashed(draw, x, y, w, h, theme.dim());
      return;
    }
    int sink = press > 0.5F ? 1 : 0;
    switch (weight) {
      case PRIMARY:
        draw.fill(x, y + sink, x + w, y + h, Chrome.fade(theme.line(), 0.85F + 0.15F * hover));
        break;
      case DESTRUCTIVE:
        if (hover > 0.0F) {
          draw.fill(x, y + sink, x + w, y + h, Chrome.fade(Tokens.BAD, 0.2F * hover));
        }
        Chrome.outline(draw, x, y + sink, w, h - sink, Tokens.BAD);
        break;
      case QUIET:
        if (hover > 0.0F) {
          Chrome.outline(draw, x, y + sink, w, h - sink, Chrome.fade(theme.dim(), hover));
        } else {
          dotted(draw, x + 2, x + w - 2, y + h - 3, theme.sub());
        }
        break;
      default:
        if (hover > 0.0F) {
          draw.fill(x, y + sink, x + w, y + h, Chrome.fade(theme.faint(), hover));
        }
        Chrome.outline(draw, x, y + sink, w, h - sink, Motion.mix(theme.dim(), theme.line(), hover));
        break;
    }
  }

  @Override
  public void field(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, FieldState state) {
    switch (state) {
      case EDITING:
        Chrome.outline(draw, x, y, w, h, theme.line());
        break;
      case INVALID:
        Chrome.outline(draw, x, y, w, h, Tokens.BAD);
        break;
      case READ_ONLY:
        break;
      default:
        draw.hairlineH(x, x + w, y + h - 1, Motion.mix(theme.dim(), theme.sub(), hover));
        break;
    }
  }

  @Override
  public void toggle(UiDraw draw, int x, int y, int w, int h, Theme theme, float on, float hover, ControlState state) {
    if (state != ControlState.NORMAL) {
      dashed(draw, x, y, w, h, theme.dim());
    } else {
      if (on > 0.0F) {
        draw.fill(x, y, x + w, y + h, Chrome.fade(theme.line(), on));
      }
      Chrome.outline(draw, x, y, w, h, Motion.mix(theme.dim(), theme.line(), Math.max(on, hover)));
    }
    int knob = h - 4;
    int knobX = x + 2 + Math.round((w - knob - 4) * on);
    if (on >= 0.5F) {
      draw.fill(knobX, y + 2, knobX + knob, y + 2 + knob, Tokens.INK);
    } else {
      Chrome.outline(draw, knobX, y + 2, knob, knob, state == ControlState.NORMAL ? theme.sub() : theme.dim());
    }
  }

  @Override
  public void segment(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, int index,
      int count) {
    if (hover > 0.0F) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), hover));
    }
    if (index > 0) {
      draw.hairlineV(x, y + 3, y + h - 3, theme.dim());
    }
    if (selected > 0.0F) {
      Chrome.lineAbove(draw, x + 1, x + w - 1, y + h, 1, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public void slider(UiDraw draw, int x, int y, int w, int h, Theme theme, float fraction, float hover,
      ControlState state) {
    int mid = y + h / 2;
    int fill = x + Math.round(w * Math.max(0.0F, Math.min(1.0F, fraction)));
    boolean normal = state == ControlState.NORMAL;
    draw.hairlineH(x, x + w, mid, theme.dim());
    draw.fill(x, mid - 1, fill, mid + 1, normal ? theme.line() : theme.dim());
    int thumbX = Math.max(x, Math.min(x + w - 8, fill - 4));
    int thumbTop = y + (h - 14) / 2;
    if (normal) {
      draw.fill(thumbX, thumbTop, thumbX + 8, thumbTop + 14, Motion.mix(theme.sub(), theme.text(), hover));
    } else {
      dashed(draw, thumbX, thumbTop, 8, 14, theme.dim());
    }
  }

  @Override
  public void scrollbar(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover) {
    draw.fill(x, y, x + w, y + h, Motion.mix(theme.dim(), theme.sub(), hover));
  }

  @Override
  public void focus(UiDraw draw, int x, int y, int w, int h, Theme theme) {
    Chrome.outline(draw, x - 1, y - 1, w + 2, h + 2, theme.line());
  }

  @Override
  public void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb) {
    draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), 0.5F));
    if (statusArgb != 0) {
      draw.fill(x, y, x + w, y + 2, statusArgb);
    }
  }

  @Override
  public void overlay(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role) {
    draw.fill(x, y, x + w, y + h, Tokens.alpha(theme.panel(), Tokens.PANEL_OVERLAY));
    Chrome.outline(draw, x, y, w, h, theme.dim());
  }

  @Override
  public boolean strongValues() {
    return true;
  }

  @Override
  public boolean heroStrong() {
    return false;
  }

  /** A 1-unit dashed outline: disabled and pending controls. */
  protected static void dashed(UiDraw draw, int x, int y, int w, int h, int argb) {
    for (int at = x; at < x + w; at += 2 * DASH) {
      int end = Math.min(x + w, at + DASH);
      draw.fill(at, y, end, y + 1, argb);
      draw.fill(at, y + h - 1, end, y + h, argb);
    }
    for (int at = y; at < y + h; at += 2 * DASH) {
      int end = Math.min(y + h, at + DASH);
      draw.fill(x, at, x + 1, end, argb);
      draw.fill(x + w - 1, at, x + w, end, argb);
    }
  }

  /** A dotted underline: the resting QUIET button. */
  protected static void dotted(UiDraw draw, int x0, int x1, int y, int argb) {
    for (int at = x0; at < x1; at += 2) {
      draw.fill(at, y, at + 1, y + 1, argb);
    }
  }
}
