package art.arcane.react.client.ui;

import java.util.List;

/**
 * A colour set, all ARGB except {@code lineRgb}. {@code dim} and {@code faint} are the line colour at about 24% and
 * 10%. Status colours never come from a theme; see {@link Tokens}.
 */
public record Theme(String id, int line, int lineRgb, int dim, int faint, int text, int sub, int panel) {
  public static final Theme MONO = of("mono", 0xF2F2F2, 0xFFFFFF, 0xB0B0B0, 0x080808, 0.86F);
  public static final Theme CYAN = of("cyan", 0x5CE1FF, 0xE8FBFF, 0x9CC3CE, 0x030C14, 0.84F);
  public static final Theme AMBER = of("amber", 0xFF8A3D, 0xFFF2E8, 0xC7A38B, 0x100703, 0.86F);
  public static final Theme ICE = of("ice", 0xDCEEFF, 0xF5FAFF, 0xA9BBCC, 0x0C141E, 0.62F);
  public static final List<Theme> ALL = List.of(MONO, CYAN, AMBER, ICE);
  public static final float DIM_ALPHA = 0.24F;
  public static final float FAINT_ALPHA = 0.10F;

  public static Theme of(String id, int lineRgb, int textRgb, int subRgb, int panelRgb, float panelAlpha) {
    return new Theme(id, argb(lineRgb, 1.0F), lineRgb & 0xFFFFFF, argb(lineRgb, DIM_ALPHA),
        argb(lineRgb, FAINT_ALPHA), argb(textRgb, 1.0F), argb(subRgb, 1.0F),
        argb(panelRgb, panelAlpha));
  }

  private static int argb(int rgb, float alpha) {
    return (Math.round(alpha * 255.0F) << 24) | (rgb & 0xFFFFFF);
  }

  public static Theme byId(String id) {
    for (int index = 0; index < ALL.size(); index++) {
      Theme theme = ALL.get(index);
      if (theme.id.equals(id)) {
        return theme;
      }
    }
    return MONO;
  }

  /** The theme after this one in {@link #ALL}, wrapping. */
  public Theme next() {
    int index = ALL.indexOf(this);
    return ALL.get((index + 1) % ALL.size());
  }
}
