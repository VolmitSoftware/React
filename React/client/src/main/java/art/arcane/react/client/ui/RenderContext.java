package art.arcane.react.client.ui;

/** Per-frame state handed to components. One instance is reused across frames. */
public final class RenderContext {
  private int mouseX;
  private int mouseY;
  private long nowMs;
  private ClientLook look = ClientLook.DEFAULT;

  public RenderContext set(int mouseX, int mouseY, long nowMs) {
    this.mouseX = mouseX;
    this.mouseY = mouseY;
    this.nowMs = nowMs;
    this.look = Tokens.current();
    return this;
  }

  public int mouseX() {
    return mouseX;
  }

  public int mouseY() {
    return mouseY;
  }

  public long nowMs() {
    return nowMs;
  }

  public ClientLook look() {
    return look;
  }

  public Theme theme() {
    return look.theme();
  }

  public Style style() {
    return look.style();
  }

  public Skin skin() {
    return look.style().skin();
  }
}
