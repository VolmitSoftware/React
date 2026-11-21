package art.arcane.react.client.ui;

import art.arcane.react.client.ui.skin.SlabSkin;
import art.arcane.react.client.ui.skin.StripSkin;
import art.arcane.react.client.ui.skin.WireSkin;

/**
 * A layout style: a font family and a {@link Skin}. Font ids name {@code assets/react/font/<id>.json}: the regular
 * weight {@code react:<style>}, {@code react:<style>_strong}, and {@code react:<style>_hero} for {@link UiFont#HERO}.
 */
public enum Style {
  WIRE("wire"),
  STRIP("strip"),
  SLAB("slab");

  private final String id;
  private Skin skin;

  Style(String id) {
    this.id = id;
  }

  public String id() {
    return id;
  }

  /** The font resource for {@code font} at the given weight. */
  public String font(UiFont font, boolean strong) {
    if (font == UiFont.HERO) {
      return "react:" + id + "_hero";
    }
    return strong ? "react:" + id + "_strong" : "react:" + id;
  }

  public Skin skin() {
    Skin current = skin;
    if (current == null) {
      current = create();
      skin = current;
    }
    return current;
  }

  public Style next() {
    return values()[(ordinal() + 1) % values().length];
  }

  public static Style byId(String id) {
    for (Style style : values()) {
      if (style.id.equals(id)) {
        return style;
      }
    }
    return WIRE;
  }

  private Skin create() {
    switch (this) {
      case STRIP:
        return new StripSkin();
      case SLAB:
        return new SlabSkin();
      default:
        return new WireSkin();
    }
  }
}
