package art.arcane.react.client.qa;

/** A scripted check that takes more than one tick; the runner holds the script until {@link #pump} returns true. */
@FunctionalInterface
public interface QaTask {
  QaTask DONE = () -> true;

  /** Advances the check on the client thread; true once it has finished. */
  boolean pump();
}
