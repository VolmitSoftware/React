package art.arcane.react.client.ui;

/** Puts the default look back as if it changed at time zero, so later tests on any clock see it settled. */
public final class LookReset {
  private LookReset() {
  }

  public static void reset() {
    Motion.clock(() -> 0L);
    Tokens.look(new ClientLook(Theme.ICE, Style.SLAB));
    Tokens.look(ClientLook.DEFAULT);
    Motion.clock(null);
    Motion.reduced(false);
  }
}
