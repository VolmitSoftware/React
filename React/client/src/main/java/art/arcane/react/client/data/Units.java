package art.arcane.react.client.data;

/**
 * The unit text shown beside a value. The server's display suffix carries chat-bar tags ({@code CHK}, {@code ms P95},
 * {@code RBURST/m}); the catalog unit is the clean measure, so it wins whenever the server names one.
 */
public final class Units {
  private Units() {
  }

  /**
   * {@code suffix} is the server's display suffix, {@code unit} the sampler's catalog unit. Units whose display is
   * scaled by the server (bytes) or unknown keep the suffix.
   */
  public static String shown(String suffix, String unit) {
    switch (unit == null ? "" : unit) {
      case "count":
      case "score":
      case "ratio":
      case "ticks/s":
        return "";
      case "ms":
      case "ms/s":
      case "%":
      case "/s":
      case "/min":
      case "/h":
      case "calls/tick":
        return unit;
      default:
        return suffix == null ? "" : suffix;
    }
  }
}
