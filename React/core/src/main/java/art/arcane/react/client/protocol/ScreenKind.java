package art.arcane.react.client.protocol;

/** The {@code u8 kind} of {@code Screen}, by ordinal. */
public enum ScreenKind {
  /** Closes the native screen with this id, or any React menu when the id is 0. */
  CLOSE,
  /** A tile menu: {@code {"title","rows","columns","tiles":[{"slot","icon","fallback","name","lore","enchanted","dye","clicks"}]}}. */
  MENU,
  /** Opens the console on the Maps tab: {@code {"renderer"?}}. */
  MAPS,
  /** Shows or hides the HUD monitor: {@code {"visible"}}. */
  MONITOR
}
