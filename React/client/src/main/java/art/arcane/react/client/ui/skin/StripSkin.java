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

/** A solid panel under a two pixel top edge: filled blocks, square cells, ruled rows. */
public final class StripSkin implements Skin {
  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, int statusArgb) {
    if (role != FrameRole.CONSOLE && role != FrameRole.PANEL && role != FrameRole.HUD) {
      overlay(draw, x, y, w, h, theme, role);
      return;
    }
    draw.fill(x, y, x + w, y + h, Tokens.alpha(theme.panel(), SkinPaint.panelAlpha(role, theme)));
    float drawn = Math.max(0.0F, Math.min(1.0F, reveal));
    int t = Chrome.emphasis(draw);
    if (role == FrameRole.HUD) {
      Chrome.lineH(draw, x, x + w, y, t, theme.line());
      if (statusArgb != 0 && drawn < 1.0F) {
        Chrome.lineH(draw, x, x + Math.round(w * drawn), y, t, statusArgb);
      }
      return;
    }
    Chrome.lineH(draw, x, x + Math.round(w * drawn), y, t, SkinPaint.accent(theme, statusArgb));
  }

  @Override
  public void pane(UiDraw draw, int x, int y, int w, int h, Theme theme, PaneRole role) {
    if (role == PaneRole.STRIP) {
      draw.hairlineH(x, x + w, y, theme.dim());
    }
  }

  @Override
  public void paneHead(UiDraw draw, int x, int y, int w, int h, Theme theme) {
    draw.fill(x, y, x + w, y + h, theme.dim());
  }

  @Override
  public int headInk(Theme theme) {
    return theme.text();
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
      Chrome.lineAbove(draw, x, x + w, y + h, 1, Chrome.fade(theme.dim(), hover));
    }
    if (selected > 0.0F) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public int placeInk(Theme theme, float hover, float selected, boolean locked) {
    if (locked) {
      return theme.dim();
    }
    return Motion.mix(Motion.mix(theme.sub(), theme.text(), hover), Tokens.INK, selected);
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
      Chrome.lineAbove(draw, x, x + w, y + h, Chrome.emphasis(draw), Chrome.fade(theme.line(), selected));
    } else {
      Chrome.lineAbove(draw, x, x + w, y + h, 1, Motion.mix(theme.faint(), theme.dim(), hover));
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
    int bottom = y + h;
    switch (weight) {
      case PRIMARY:
        draw.fill(x, top, x + w, bottom, Motion.mix(theme.line(), theme.text(), 0.3F * hover));
        break;
      case DESTRUCTIVE:
        draw.fill(x, top, x + w, bottom, Motion.mix(Tokens.BAD, 0xFFFFFFFF, 0.2F * hover));
        break;
      case QUIET:
        if (hover > 0.0F) {
          draw.fill(x, top, x + w, bottom, Chrome.fade(theme.dim(), hover));
        } else {
          SkinPaint.dotted(draw, x + 2, x + w - 2, bottom - 1, theme.sub());
        }
        break;
      default:
        draw.fill(x, top, x + w, bottom, theme.dim());
        if (hover > 0.0F) {
          draw.fill(x, top, x + w, bottom, SkinPaint.wash(theme, hover * 1.5F));
        }
        break;
    }
    if (hover > 0.0F && weight != ButtonWeight.QUIET) {
      Chrome.lineAbove(draw, x, x + w, bottom, Chrome.emphasis(draw), Chrome.fade(theme.text(), hover * 0.7F));
    }
  }

  @Override
  public void field(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, FieldState state) {
    if (state == FieldState.READ_ONLY) {
      return;
    }
    draw.fill(x, y, x + w, y + h, SkinPaint.wash(theme, 1.0F + 0.5F * hover));
    if (state == FieldState.EDITING) {
      Chrome.lineAbove(draw, x, x + w, y + h, Chrome.emphasis(draw), theme.line());
    } else if (state == FieldState.INVALID) {
      Chrome.outline(draw, x, y, w, h, Tokens.BAD);
      SkinPaint.cross(draw, x, y, w, h);
    }
  }

  @Override
  public void toggle(UiDraw draw, int x, int y, int w, int h, Theme theme, float on, float hover, ControlState state) {
    int half = w / 2;
    if (state != ControlState.NORMAL) {
      SkinPaint.dashed(draw, x, y, w, h, 0, theme.dim());
      int cell = on >= 0.5F ? x + half : x;
      Chrome.outline(draw, cell + 2, y + 2, half - 4, h - 4, theme.dim());
      return;
    }
    Chrome.outline(draw, x, y, half, h, Motion.mix(theme.dim(), theme.sub(), hover * (1.0F - on)));
    Chrome.outline(draw, x + half, y, w - half, h, Motion.mix(theme.dim(), theme.line(), on));
    if (on > 0.0F) {
      draw.fill(x + half, y, x + w, y + h, Chrome.fade(theme.line(), on));
    }
    if (on >= 0.5F) {
      draw.fill(x + half + 2, y + 2, x + w - 2, y + h - 2, Tokens.INK);
    } else {
      Chrome.outline(draw, x + 2, y + 2, half - 4, h - 4, Motion.mix(theme.sub(), theme.text(), hover));
    }
  }

  @Override
  public void segment(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, int index,
      int count) {
    draw.fill(x, y, x + w, y + h, SkinPaint.wash(theme, 1.0F + hover));
    if (index > 0) {
      draw.hairlineV(x, y, y + h, theme.dim());
    }
    if (selected > 0.0F) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.line(), selected));
    }
  }

  @Override
  public int segmentInk(Theme theme, float hover, float selected) {
    return Motion.mix(Motion.mix(theme.sub(), theme.text(), hover), Tokens.INK, selected);
  }

  @Override
  public void slider(UiDraw draw, int x, int y, int w, int h, Theme theme, float fraction, float hover,
      ControlState state) {
    boolean normal = state == ControlState.NORMAL;
    int mid = y + h / 2;
    int thumbX = x + Math.round(Math.max(0, w - 8) * Math.max(0.0F, Math.min(1.0F, fraction)));
    int fill = thumbX + 4;
    draw.fill(x, mid - 1, x + w, mid + 1, theme.dim());
    int thumbTop = y + (h - 14) / 2;
    if (!normal) {
      SkinPaint.dashed(draw, thumbX, thumbTop, 8, 14, 0, theme.dim());
      return;
    }
    draw.fill(x, mid - 1, fill, mid + 1, theme.line());
    draw.fill(thumbX, thumbTop, thumbX + 8, thumbTop + 14, Motion.mix(theme.sub(), theme.text(), hover));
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
    if (statusArgb != 0) {
      draw.fill(x, y, x + w, y + h, Tokens.alpha(statusArgb, Tokens.STATUS_TINT));
      Chrome.lineH(draw, x, x + w, y, Chrome.emphasis(draw), statusArgb);
    }
    Chrome.lineLeftOf(draw, x + w, y, y + h, 1, theme.dim());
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
    return true;
  }
}
