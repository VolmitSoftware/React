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
 * Hairlines and outlines on a flat panel. Corner brackets mean two things only: the console frame, and what holds
 * keyboard focus or is selected for editing.
 */
public final class WireSkin implements Skin {
  static final int FRAME_ARM = 14;
  static final int FOCUS_ARM = 4;

  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, int statusArgb) {
    if (role != FrameRole.CONSOLE && role != FrameRole.PANEL && role != FrameRole.HUD) {
      overlay(draw, x, y, w, h, theme, role);
      return;
    }
    draw.fill(x, y, x + w, y + h, Tokens.alpha(theme.panel(), SkinPaint.panelAlpha(role, theme)));
    float drawn = Math.max(0.0F, Math.min(1.0F, reveal));
    if (role == FrameRole.HUD) {
      draw.hairlineH(x, x + w, y, theme.dim());
      if (statusArgb != 0 && drawn < 1.0F) {
        int arm = Math.round(FRAME_ARM * drawn);
        SkinPaint.brackets(draw, x, y, w, h, arm, Chrome.emphasis(draw), Chrome.fade(statusArgb, 1.0F - drawn * 0.5F));
      }
      return;
    }
    Chrome.outline(draw, x, y, w, h, theme.dim());
    if (role == FrameRole.CONSOLE) {
      int arm = Math.max(1, Math.round(FRAME_ARM * drawn));
      SkinPaint.brackets(draw, x, y, w, h, arm, Chrome.emphasis(draw), SkinPaint.accent(theme, statusArgb));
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
      Chrome.lineAbove(draw, x, x + w, y + h, 1, Chrome.fade(theme.dim(), hover * (1.0F - selected)));
    }
    if (selected > 0.0F) {
      Chrome.lineAbove(draw, x + 4, x + w - 4, y + h - 2, 1, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public void row(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, RowState state) {
    if (state == RowState.DISABLED || state == RowState.PENDING) {
      SkinPaint.dashed(draw, x, y, w, h, 0, theme.dim());
      return;
    }
    float wash = Math.max(hover, selected);
    if (wash > 0.0F) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), wash));
    }
    if (selected > 0.0F) {
      draw.fill(x, y, x + 2, y + h, Chrome.fade(theme.line(), selected));
    } else if (hover > 0.0F) {
      draw.fill(x, y, x + 1, y + h, Chrome.fade(theme.line(), hover));
    }
  }

  @Override
  public void button(UiDraw draw, int x, int y, int w, int h, Theme theme, ButtonWeight weight, float hover,
      float press, ControlState state) {
    if (state != ControlState.NORMAL) {
      SkinPaint.dashed(draw, x, y, w, h, 0, theme.dim());
      return;
    }
    int sink = press > 0.5F ? 1 : 0;
    int top = y + sink;
    int height = h - sink;
    switch (weight) {
      case PRIMARY:
        if (hover > 0.0F) {
          draw.fill(x, top, x + w, top + height, Chrome.fade(theme.faint(), hover));
        }
        Chrome.outline(draw, x, top, w, height, theme.line());
        break;
      case DESTRUCTIVE:
        if (hover > 0.0F) {
          draw.fill(x, top, x + w, top + height, Tokens.alpha(Tokens.BAD, Tokens.STATUS_TINT * hover));
        }
        Chrome.outline(draw, x, top, w, height, Tokens.BAD);
        break;
      case QUIET:
        if (hover > 0.0F) {
          draw.fill(x, top, x + w, top + height, Chrome.fade(theme.faint(), hover));
          Chrome.outline(draw, x, top, w, height, Chrome.fade(theme.dim(), hover));
        } else {
          SkinPaint.dotted(draw, x + 2, x + w - 2, top + height - 1, theme.sub());
        }
        break;
      default:
        if (hover > 0.0F) {
          draw.fill(x, top, x + w, top + height, Chrome.fade(theme.faint(), hover));
        }
        Chrome.outline(draw, x, top, w, height, Motion.mix(theme.dim(), theme.line(), hover));
        break;
    }
  }

  @Override
  public int buttonInk(Theme theme, ButtonWeight weight, float hover, ControlState state) {
    if (state != ControlState.NORMAL) {
      return theme.sub();
    }
    switch (weight) {
      case PRIMARY:
        return theme.line();
      case DESTRUCTIVE:
        return Tokens.BAD;
      case QUIET:
        return Motion.mix(theme.sub(), theme.text(), hover);
      default:
        return theme.text();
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
        SkinPaint.cross(draw, x, y, w, h);
        break;
      case READ_ONLY:
        break;
      default:
        if (hover > 0.0F) {
          draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), hover));
        }
        draw.hairlineH(x, x + w, y + h - 1, Motion.mix(theme.dim(), theme.sub(), hover));
        break;
    }
  }

  @Override
  public void toggle(UiDraw draw, int x, int y, int w, int h, Theme theme, float on, float hover, ControlState state) {
    boolean normal = state == ControlState.NORMAL;
    int knob = h - 4;
    int knobX = SkinPaint.knobX(x, w, knob, on);
    if (!normal) {
      SkinPaint.dashed(draw, x, y, w, h, 0, theme.dim());
      Chrome.outline(draw, knobX, y + 2, knob, knob, theme.dim());
      return;
    }
    if (on > 0.0F) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.line(), on));
    }
    Chrome.outline(draw, x, y, w, h, Motion.mix(Motion.mix(theme.dim(), theme.sub(), hover), theme.line(), on));
    if (on >= 0.5F) {
      draw.fill(knobX, y + 2, knobX + knob, y + 2 + knob, Tokens.INK);
    } else {
      Chrome.outline(draw, knobX, y + 2, knob, knob, Motion.mix(theme.sub(), theme.text(), hover));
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
    draw.hairlineH(x, x + w, y + h - 1, theme.faint());
    if (selected > 0.0F) {
      Chrome.lineAbove(draw, x + 2, x + w - 2, y + h, Chrome.emphasis(draw), Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public void slider(UiDraw draw, int x, int y, int w, int h, Theme theme, float fraction, float hover,
      ControlState state) {
    boolean normal = state == ControlState.NORMAL;
    int mid = y + h / 2;
    int thumbX = x + Math.round(Math.max(0, w - 8) * Math.max(0.0F, Math.min(1.0F, fraction)));
    int fill = thumbX + 4;
    draw.hairlineH(x, x + w, mid, theme.dim());
    draw.fill(x, mid - 2, x + 1, mid + 3, theme.dim());
    draw.fill(x + w - 1, mid - 2, x + w, mid + 3, theme.dim());
    int thumbTop = y + (h - 14) / 2;
    if (!normal) {
      SkinPaint.dashed(draw, thumbX, thumbTop, 8, 14, 0, theme.dim());
      return;
    }
    draw.fill(x, thumbTop, fill, thumbTop + 14, Chrome.fade(theme.faint(), 0.6F + 0.4F * hover));
    draw.fill(x, mid, fill, mid + 1, theme.line());
    Chrome.outline(draw, thumbX, thumbTop, 8, 14, Motion.mix(theme.sub(), theme.line(), hover));
    draw.fill(thumbX + 3, thumbTop + 3, thumbX + 5, thumbTop + 11, theme.line());
  }

  @Override
  public void scrollbar(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover) {
    int width = Math.max(1, Math.round(w * hover));
    if (width <= 1) {
      Chrome.lineLeftOf(draw, x + w, y, y + h, 1, theme.sub());
      return;
    }
    draw.fill(x + w - width, y, x + w, y + h, Motion.mix(theme.sub(), theme.line(), hover));
  }

  @Override
  public void focus(UiDraw draw, int x, int y, int w, int h, Theme theme) {
    SkinPaint.brackets(draw, x - 1, y - 1, w + 2, h + 2, FOCUS_ARM, 1, theme.line());
  }

  @Override
  public void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb) {
    if (statusArgb != 0) {
      draw.hairlineH(x, x + w, y, statusArgb);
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
}
