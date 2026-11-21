package art.arcane.react.client.hud;

/** The screen point a widget's offset is measured from. */
public enum HudAnchor {
  TOP_LEFT(0, 0),
  TOP(1, 0),
  TOP_RIGHT(2, 0),
  LEFT(0, 1),
  CENTER(1, 1),
  RIGHT(2, 1),
  BOTTOM_LEFT(0, 2),
  BOTTOM(1, 2),
  BOTTOM_RIGHT(2, 2);

  private final int column;
  private final int row;

  HudAnchor(int column, int row) {
    this.column = column;
    this.row = row;
  }

  /** 0, 0.5 or 1 across the screen. */
  public double fx() {
    return column * 0.5;
  }

  /** 0, 0.5 or 1 down the screen. */
  public double fy() {
    return row * 0.5;
  }

  public static HudAnchor of(int column, int row) {
    return values()[row * 3 + column];
  }

  /** The anchor of the screen third that holds the point. */
  public static HudAnchor nearest(double x, double y, double screenW, double screenH) {
    return of(third(x, screenW), third(y, screenH));
  }

  private static int third(double value, double extent) {
    if (value < extent / 3.0) {
      return 0;
    }
    return value < extent * 2.0 / 3.0 ? 1 : 2;
  }
}
