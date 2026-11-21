package art.arcane.react.client.ui;

import java.util.Objects;

/** Something {@link UiDraw#icon} can draw: game media by id, or a {@link Glyph}. */
public record Icon(Kind kind, String id, Glyph glyph) {
  public Icon {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(glyph, "glyph");
  }

  public static Icon item(String itemId) {
    return new Icon(Kind.ITEM, itemId, Glyph.CHUNK);
  }

  public static Icon entity(String entityTypeId) {
    return new Icon(Kind.ENTITY, entityTypeId, Glyph.ENTITY);
  }

  public static Icon block(String blockId) {
    return new Icon(Kind.BLOCK, blockId, Glyph.CHUNK);
  }

  public static Icon owner(String ownerId) {
    return new Icon(Kind.OWNER, ownerId, Glyph.OWNER);
  }

  public static Icon glyph(Glyph glyph) {
    return new Icon(Kind.GLYPH, "", glyph);
  }

  public enum Kind {
    ITEM,
    ENTITY,
    BLOCK,
    OWNER,
    GLYPH
  }
}
