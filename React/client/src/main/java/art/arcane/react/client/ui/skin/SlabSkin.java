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

/** Soft tiles on a panel with rounded corners and a two pixel top edge; no lines between panes. */
public final class SlabSkin implements Skin {
  private static final float PANE_TINT = 0.5F;

  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, int statusArgb) {
    if (role != FrameRole.CONSOLE && role != FrameRole.PANEL && role != FrameRole.HUD) {
      overlay(draw, x, y, w, h, theme, role);
      return;
    }
    int r = SkinPaint.radius(draw);
    Chrome.roundFill(draw, x, y, w, h, r, Tokens.alpha(theme.panel(), SkinPaint.panelAlpha(role, theme)));
    float drawn = Math.max(0.0F, Math.min(1.0F, reveal));
    int t = Chrome.emphasis(draw);
    if (role == FrameRole.HUD) {
      if (statusArgb != 0 && drawn < 1.0F) {
        Chrome.roundTop(draw, x, y, Math.round(w * drawn), t, r, Chrome.fade(statusArgb, 1.0F - drawn * 0.5F));
      }
      return;
    }
    Chrome.roundTop(draw, x, y, Math.round(w * drawn), t, r, SkinPaint.accent(theme, statusArgb));
  }

  @Override
  public void pane(UiDraw draw, int x, int y, int w, int h, Theme theme, PaneRole role) {
    Chrome.roundFill(draw, x, y, w, h, SkinPaint.radius(draw), Chrome.fade(theme.faint(), PANE_TINT));
  }

  @Override
  public void paneHead(UiDraw draw, int x, int y, int w, int h, Theme theme) {
  }

  @Override
  public void paneEdge(UiDraw draw, int x, int y0, int y1, Theme theme) {
  }

  @Override
  public void divider(UiDraw draw, int x0, int y0, int x1, int y1, Theme theme) {
    if (y0 == y1) {
      draw.hairlineH(Math.min(x0, x1), Math.max(x0, x1), y0, theme.faint());
    } else {
      draw.hairlineV(x0, Math.min(y0, y1), Math.max(y0, y1), theme.faint());
    }
  }

  @Override
  public void place(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, boolean locked) {
    int r = SkinPaint.radius(draw);
    float wash = Math.max(locked ? 0.0F : hover, selected);
    if (wash > 0.0F) {
      Chrome.roundFill(draw, x, y + 2, w, h - 4, r, Chrome.fade(theme.faint(), wash));
    }
    if (selected > 0.0F) {
      Chrome.roundTop(draw, x, y + 2, w, Chrome.emphasis(draw), r, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public void row(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, RowState state) {
    int r = SkinPaint.radius(draw);
    if (state == RowState.DISABLED || state == RowState.PENDING) {
      SkinPaint.dashed(draw, x, y, w, h, 1, theme.dim());
      return;
    }
    float wash = Math.max(hover, selected);
    if (wash > 0.0F) {
      Chrome.roundFill(draw, x, y, w, h, r, Chrome.fade(theme.faint(), wash));
    }
    if (selected > 0.0F) {
      draw.fill(x, y + 2, x + 2, y + h - 2, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public void button(UiDraw draw, int x, int y, int w, int h, Theme theme, ButtonWeight weight, float hover,
      float press, ControlState state) {
    int r = SkinPaint.radius(draw);
    if (state != ControlState.NORMAL) {
      SkinPaint.dashed(draw, x, y, w, h, 1, theme.dim());
      return;
    }
    int sink = press > 0.5F ? 1 : 0;
    int top = y + sink;
    int height = h - sink;
    switch (weight) {
      case PRIMARY:
        Chrome.roundFill(draw, x, top, w, height, r, Motion.mix(theme.line(), theme.text(), 0.3F * hover));
        break;
      case DESTRUCTIVE:
        Chrome.roundFill(draw, x, top, w, height, r, Motion.mix(Tokens.BAD, 0xFFFFFFFF, 0.2F * hover));
        break;
      case QUIET:
        if (hover > 0.0F) {
          Chrome.roundFill(draw, x, top, w, height, r, SkinPaint.wash(theme, hover * 1.5F));
        } else {
          SkinPaint.dotted(draw, x + 2, x + w - 2, top + height - 1, theme.sub());
        }
        break;
      default:
        Chrome.roundFill(draw, x, top, w, height, r, SkinPaint.wash(theme, 1.5F));
        if (hover > 0.0F) {
          Chrome.roundFill(draw, x, top, w, height, r, SkinPaint.wash(theme, hover * 1.5F));
        }
        break;
    }
    if (hover > 0.0F && weight != ButtonWeight.QUIET) {
      SkinPaint.roundOutline(draw, x, top, w, height, r, Chrome.fade(theme.text(), hover * 0.6F));
    }
  }

  @Override
  public void field(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, FieldState state) {
    if (state == FieldState.READ_ONLY) {
      return;
    }
    int r = SkinPaint.radius(draw);
    Chrome.roundFill(draw, x, y, w, h, r, SkinPaint.wash(theme, 1.0F + 0.5F * hover));
    if (state == FieldState.EDITING) {
      SkinPaint.roundOutline(draw, x, y, w, h, r, theme.line());
    } else if (state == FieldState.INVALID) {
      SkinPaint.roundOutline(draw, x, y, w, h, r, Tokens.BAD);
      SkinPaint.cross(draw, x, y, w, h);
    }
  }

  @Override
  public void toggle(UiDraw draw, int x, int y, int w, int h, Theme theme, float on, float hover, ControlState state) {
    double s = draw.guiScale();
    int track = (int) Math.round(h * s) / 2;
    int knob = h - 4;
    int knobX = SkinPaint.knobX(x, w, knob, on);
    int knobRadius = (int) Math.round(knob * s) / 2;
    if (state != ControlState.NORMAL) {
      SkinPaint.dashed(draw, x, y, w, h, 3, theme.dim());
      SkinPaint.roundOutline(draw, knobX, y + 2, knob, knob, knobRadius, theme.dim());
      return;
    }
    if (on > 0.0F) {
      Chrome.roundFill(draw, x, y, w, h, track, Chrome.fade(theme.line(), on));
    }
    SkinPaint.roundOutline(draw, x, y, w, h, track,
        Motion.mix(Motion.mix(theme.dim(), theme.sub(), hover), theme.line(), on));
    if (on >= 0.5F) {
      Chrome.roundFill(draw, knobX, y + 2, knob, knob, knobRadius, Tokens.INK);
    } else {
      SkinPaint.roundOutline(draw, knobX, y + 2, knob, knob, knobRadius, Motion.mix(theme.sub(), theme.text(), hover));
    }
  }

  @Override
  public void segment(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, int index,
      int count) {
    int r = SkinPaint.radius(draw);
    float wash = Math.max(hover * 0.6F, selected);
    if (wash > 0.0F) {
      Chrome.roundFill(draw, x + 1, y, w - 2, h, r, SkinPaint.wash(theme, wash * 1.5F));
    }
    if (selected > 0.0F) {
      Chrome.roundTop(draw, x + 1, y, w - 2, Chrome.emphasis(draw), r, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public void slider(UiDraw draw, int x, int y, int w, int h, Theme theme, float fraction, float hover,
      ControlState state) {
    boolean normal = state == ControlState.NORMAL;
    int mid = y + h / 2;
    int thumbX = x + Math.round(Math.max(0, w - 8) * Math.max(0.0F, Math.min(1.0F, fraction)));
    int fill = thumbX + 4;
    int r = SkinPaint.radius(draw);
    Chrome.roundFill(draw, x, mid - 1, w, 2, r, theme.dim());
    int thumbTop = y + (h - 14) / 2;
    if (!normal) {
      SkinPaint.dashed(draw, thumbX, thumbTop, 8, 14, 2, theme.dim());
      return;
    }
    Chrome.roundFill(draw, x, mid - 1, Math.max(0, fill - x), 2, r, theme.line());
    int pill = (int) Math.round(8 * draw.guiScale()) / 2;
    Chrome.roundFill(draw, thumbX, thumbTop, 8, 14, pill, Motion.mix(theme.sub(), theme.text(), hover));
  }

  @Override
  public void scrollbar(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover) {
    int pill = (int) Math.round(w * draw.guiScale()) / 2;
    Chrome.roundFill(draw, x, y, w, h, pill, Motion.mix(theme.dim(), theme.sub(), hover));
  }

  @Override
  public void focus(UiDraw draw, int x, int y, int w, int h, Theme theme) {
    SkinPaint.roundOutline(draw, x - 1, y - 1, w + 2, h + 2, SkinPaint.radius(draw) + 1, theme.line());
  }

  @Override
  public void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb) {
    int r = SkinPaint.radius(draw);
    Chrome.roundFill(draw, x, y, w, h, r, Chrome.fade(theme.faint(), PANE_TINT));
    Chrome.roundTop(draw, x, y, w, Chrome.emphasis(draw), r, statusArgb != 0 ? statusArgb : theme.line());
  }

  @Override
  public void overlay(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role) {
    int r = SkinPaint.radius(draw);
    Chrome.roundFill(draw, x, y, w, h, r, Tokens.alpha(theme.panel(), Tokens.PANEL_OVERLAY));
    SkinPaint.roundOutline(draw, x, y, w, h, r, theme.faint());
  }

  @Override
  public boolean strongValues() {
    return false;
  }

  @Override
  public boolean heroStrong() {
    return false;
  }
}
