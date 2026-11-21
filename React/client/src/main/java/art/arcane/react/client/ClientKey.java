package art.arcane.react.client;

/** A registered key mapping. */
@FunctionalInterface
public interface ClientKey {
  ClientKey NONE = () -> false;

  /** True once per press since the last call. */
  boolean consumeClick();
}
