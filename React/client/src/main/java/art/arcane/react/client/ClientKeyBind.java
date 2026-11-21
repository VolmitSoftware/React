package art.arcane.react.client;

import art.arcane.react.client.ui.UiKeys;

/** React's key mappings, registered under {@link #CATEGORY}. Keys are GLFW codes; {@link UiKeys#UNBOUND} for none. */
public enum ClientKeyBind {
  CONSOLE("key.react.console", UiKeys.R, UiKeys.RIGHT_ALT),
  HUD_EDIT("key.react.hud_edit", UiKeys.H, UiKeys.RIGHT_ALT),
  HUD_TOGGLE("key.react.hud_toggle", UiKeys.UNBOUND, UiKeys.UNBOUND),
  THEME("key.react.theme", UiKeys.UNBOUND, UiKeys.UNBOUND),
  SETTINGS("key.react.settings", UiKeys.UNBOUND, UiKeys.UNBOUND);

  public static final String CATEGORY = "key.categories.react";
  /** Category id for versions that register categories by resource location; its lang key is key.category.react.main. */
  public static final String CATEGORY_ID = "react:main";

  private final String translationKey;
  private final int defaultKey;
  private final int modifierKey;

  ClientKeyBind(String translationKey, int defaultKey, int modifierKey) {
    this.translationKey = translationKey;
    this.defaultKey = defaultKey;
    this.modifierKey = modifierKey;
  }

  public String translationKey() {
    return translationKey;
  }

  public int defaultKey() {
    return defaultKey;
  }

  /** The key that must be held with {@link #defaultKey()}, or {@link UiKeys#UNBOUND}. */
  public int modifierKey() {
    return modifierKey;
  }
}
