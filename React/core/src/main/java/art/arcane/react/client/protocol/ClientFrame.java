package art.arcane.react.client.protocol;

import java.util.List;
import java.util.Objects;

/** Serverbound frames of {@code react:ui}. */
public sealed interface ClientFrame {
  /** Starts or renews negotiation; version {@link ClientProtocol#WITHDRAW} withdraws. */
  record Hello(int version, int mask, boolean replaceVanilla) implements ClientFrame {
  }

  /** Replaces the subscribed set. An empty list stops the stream; {@code "*monitor"} expands to the monitor samplers. */
  record Subscribe(int periodMs, List<String> samplerIds) implements ClientFrame {
    public static final String MONITOR = "*monitor";

    public Subscribe {
      samplerIds = List.copyOf(samplerIds);
    }
  }

  /** A web API call; {@code path} includes the query and starts with {@link FrameLimits#API_PREFIX}. */
  record Request(int id, RequestMethod method, String path, byte[] body) implements ClientFrame {
    public Request {
      Objects.requireNonNull(method, "method");
      Objects.requireNonNull(path, "path");
      Objects.requireNonNull(body, "body");
    }
  }

  record Cancel(int id) implements ClientFrame {
  }

  /**
   * Whether React's HUD replaces the action bar monitor, and whether the HUD's monitor shows, so a monitor command
   * flips what the player sees.
   */
  record HudMode(boolean replaceVanilla, boolean monitorVisible) implements ClientFrame {
  }

  record MapList() implements ClientFrame {
  }

  /** Opens a live view of a map renderer {@code gridW} by {@code gridH} tiles of 128 pixels. */
  record MapOpen(int handle, String rendererId, int gridW, int gridH) implements ClientFrame {
    public MapOpen {
      Objects.requireNonNull(rendererId, "rendererId");
    }
  }

  record MapClose(int handle) implements ClientFrame {
  }

  /** A click or scroll at {@code u}, {@code v} in 0..1 across the whole view. */
  record MapInput(int handle, MapInputKind kind, float u, float v, int button) implements ClientFrame {
    public MapInput {
      Objects.requireNonNull(kind, "kind");
    }
  }

  /** A click on slot {@code slot} of native screen {@code screenId}. */
  record ScreenClick(int screenId, int slot, ScreenClickKind click) implements ClientFrame {
    public ScreenClick {
      Objects.requireNonNull(click, "click");
    }
  }

  /** Text the player entered into slot {@code slot} of native screen {@code screenId}: a value, a name or a colour. */
  record ScreenInput(int screenId, int slot, String text) implements ClientFrame {
    public ScreenInput {
      Objects.requireNonNull(text, "text");
    }
  }

  /** The player closed native screen {@code screenId}. */
  record ScreenClosed(int screenId) implements ClientFrame {
  }

  /**
   * Gives the player {@code gridW * gridH} map items of a renderer: one into the main hand, or every copy into the
   * inventory when {@code inventory}, laid out as a wall by placing them in item frames.
   */
  record MapCreate(String rendererId, int gridW, int gridH, boolean inventory) implements ClientFrame {
    public MapCreate {
      Objects.requireNonNull(rendererId, "rendererId");
    }
  }
}
