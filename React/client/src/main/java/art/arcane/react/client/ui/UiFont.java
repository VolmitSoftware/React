package art.arcane.react.client.ui;

/** Type sizes in GUI units. The family comes from the active {@link Style}; weight from the {@code strong} flag. */
public enum UiFont {
  CAPTION(7),
  BODY(9),
  TITLE(12),
  HERO(18);

  private static final UiFont[] VALUES = values();
  private final int size;

  UiFont(int size) {
    this.size = size;
  }

  public int size() {
    return size;
  }

  /** One size down, for units beside a value. */
  public UiFont smaller() {
    return this == CAPTION ? CAPTION : VALUES[ordinal() - 1];
  }
}
