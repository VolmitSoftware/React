package art.arcane.react.client.qa;

/** One scripted check on the {@link Qa} bridge. */
@FunctionalInterface
public interface QaCommand {
  /** Runs with the words after the command name; returns {@link QaTask#DONE} or a task the runner pumps. */
  QaTask run(String[] args);
}
