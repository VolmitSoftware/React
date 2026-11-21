package art.arcane.react.client.ui;

import java.util.Objects;

/** The player's chosen theme and style. */
public record ClientLook(Theme theme, Style style) {
  public static final ClientLook DEFAULT = new ClientLook(Theme.MONO, Style.WIRE);

  public ClientLook {
    Objects.requireNonNull(theme, "theme");
    Objects.requireNonNull(style, "style");
  }
}
