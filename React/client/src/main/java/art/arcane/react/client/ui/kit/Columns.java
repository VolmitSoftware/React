package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.Tokens;

/**
 * The console's content grid: twelve columns with 8-unit gutters over the content rectangle, the closed set of pane
 * splits, and the width class that decides how many panes show. The class changes with {@link Tokens#BREAK_HYSTERESIS}
 * units of hysteresis so a frame resting on a boundary does not flicker.
 */
public final class Columns {
  /** A pane split, in columns at WIDE. */
  public enum Split {
    NAV_STAGE_INSPECTOR(new int[] {3, 5, 4}, new PaneRole[] {PaneRole.NAV, PaneRole.STAGE, PaneRole.INSPECTOR}),
    NAV_STAGE(new int[] {3, 9}, new PaneRole[] {PaneRole.NAV, PaneRole.STAGE}),
    STAGE_INSPECTOR(new int[] {8, 4}, new PaneRole[] {PaneRole.STAGE, PaneRole.INSPECTOR});

    private final int[] spans;
    private final PaneRole[] roles;

    Split(int[] spans, PaneRole[] roles) {
      this.spans = spans;
      this.roles = roles;
    }

    public int count() {
      return spans.length;
    }

    public PaneRole role(int index) {
      return roles[index];
    }
  }

  /** The frame width class. */
  public enum Width {
    WIDE,
    REGULAR,
    COMPACT
  }

  /** Units a pane travels as it slides in on a depth change. */
  public static final int DEPTH_TRAVEL = 8;
  private static final int[] REGULAR_THREE = {4, 8, 0};
  private static final int[] REGULAR_TWO = {4, 8};
  private static final int[] REGULAR_STAGE_INSPECTOR = {Tokens.COLUMNS, 0};
  private static final int[][][] COMPACT = {
      {{Tokens.COLUMNS, 0}, {0, Tokens.COLUMNS}},
      {{Tokens.COLUMNS, 0, 0}, {0, Tokens.COLUMNS, 0}, {0, 0, Tokens.COLUMNS}}};

  private int x;
  private int y;
  private int w;
  private int h;
  private Width width = Width.WIDE;
  private int depth;
  private int depthFrom;
  private long depthChangedAtMs = Long.MIN_VALUE;

  /** Sets the content rectangle; {@code frameW} picks the width class. */
  public void bounds(int x, int y, int w, int h, int frameW) {
    this.x = x;
    this.y = y;
    this.w = Math.max(0, w);
    this.h = Math.max(0, h);
    width = classify(width, frameW);
  }

  /** The width class for {@code frameW}, given the class it had. */
  public static Width classify(Width previous, int frameW) {
    int wideAt = Tokens.BREAK_WIDE + (previous == Width.WIDE ? -Tokens.BREAK_HYSTERESIS : Tokens.BREAK_HYSTERESIS);
    int regularAt = Tokens.BREAK_REGULAR
        + (previous == Width.COMPACT ? Tokens.BREAK_HYSTERESIS : -Tokens.BREAK_HYSTERESIS);
    if (frameW >= wideAt) {
      return Width.WIDE;
    }
    return frameW >= regularAt ? Width.REGULAR : Width.COMPACT;
  }

  public int x() {
    return x;
  }

  public int y() {
    return y;
  }

  public int w() {
    return w;
  }

  public int h() {
    return h;
  }

  public Width width() {
    return width;
  }

  /** The pane shown in COMPACT, counted from the left; ignored in the other classes. */
  public int depth() {
    return depth;
  }

  public void depth(int value) {
    int next = Math.max(0, value);
    if (next != depth) {
      depthFrom = depth;
      depth = next;
      depthChangedAtMs = Motion.now();
    }
  }

  /**
   * The content's horizontal offset at {@code nowMs} while a depth change in REGULAR or COMPACT slides it in: 8 units
   * from the side it came from, easing to 0 over {@link Tokens#DEPTH_MS}. Always 0 in WIDE.
   */
  public int depthOffset(long nowMs) {
    float t = depthProgress(nowMs);
    if (t >= 1.0F) {
      return 0;
    }
    int from = depth > depthFrom ? DEPTH_TRAVEL : -DEPTH_TRAVEL;
    return Math.round(from * (1.0F - t));
  }

  /** The content's opacity 0..1 during the same slide. */
  public float depthAlpha(long nowMs) {
    return depthProgress(nowMs);
  }

  private float depthProgress(long nowMs) {
    if (width == Width.WIDE || depthChangedAtMs == Long.MIN_VALUE || Motion.reduced()) {
      return 1.0F;
    }
    long elapsed = nowMs - depthChangedAtMs;
    if (elapsed >= Tokens.DEPTH_MS) {
      return 1.0F;
    }
    return Motion.Ease.outCubic(Math.max(0L, elapsed) / (float) Tokens.DEPTH_MS);
  }

  /**
   * Places {@code pane} as pane {@code index} of {@code split} and sets its edges: each shown pane after the first
   * draws the separator on its left.
   */
  public void place(Pane pane, Split split, int index) {
    place(pane, split, index, y, h);
  }

  /** As {@link #place(Pane, Split, int)}, with the pane's own top and height inside the content band. */
  public void place(Pane pane, Split split, int index, int top, int height) {
    pane.bounds(paneX(split, index), top, paneW(split, index), height);
    boolean after = false;
    for (int at = 0; at < index; at++) {
      after |= visible(split, at);
    }
    pane.edges(after && visible(split, index), false);
  }

  /** One column's width. */
  public int col() {
    return Math.max(0, (w - (Tokens.COLUMNS - 1) * Tokens.GUTTER) / Tokens.COLUMNS);
  }

  /** The width of {@code columns} columns with the gutters between them. */
  public int span(int columns) {
    return columns <= 0 ? 0 : columns * col() + (columns - 1) * Tokens.GUTTER;
  }

  /**
   * True when the stage carries a foot strip: always in the NAV and STAGE split, and wherever a narrower class folds the
   * inspector column into one.
   */
  public boolean footStrip(Split split) {
    return split == Split.NAV_STAGE || width != Width.WIDE && split.role(split.count() - 1) == PaneRole.INSPECTOR;
  }

  /** Whether pane {@code index} of {@code split} shows at all in the current width class. */
  public boolean visible(Split split, int index) {
    return paneW(split, index) > 0;
  }

  public int paneX(Split split, int index) {
    int cursor = x;
    for (int at = 0; at < index; at++) {
      int paneW = paneW(split, at);
      cursor += paneW > 0 ? paneW + Tokens.GUTTER : 0;
    }
    return cursor;
  }

  /** Pane {@code index}'s width, 0 when the width class hides it; the last shown pane takes the remainder. */
  public int paneW(Split split, int index) {
    int[] spans = spans(split);
    if (index < 0 || index >= spans.length || spans[index] == 0) {
      return 0;
    }
    int last = spans.length - 1;
    while (last > 0 && spans[last] == 0) {
      last--;
    }
    if (index == last) {
      int used = 0;
      for (int at = 0; at < index; at++) {
        used += spans[at] == 0 ? 0 : span(spans[at]) + Tokens.GUTTER;
      }
      return Math.max(0, w - used);
    }
    return span(spans[index]);
  }

  public PaneRole role(Split split, int index) {
    return split.role(index);
  }

  /** The columns each pane takes in the current class; 0 for a hidden pane. */
  private int[] spans(Split split) {
    if (width == Width.WIDE) {
      return split.spans;
    }
    if (width == Width.COMPACT) {
      return COMPACT[split.count() - 2][Math.min(depth, split.count() - 1)];
    }
    return split == Split.STAGE_INSPECTOR ? REGULAR_STAGE_INSPECTOR : split == Split.NAV_STAGE ? REGULAR_TWO
        : REGULAR_THREE;
  }
}
