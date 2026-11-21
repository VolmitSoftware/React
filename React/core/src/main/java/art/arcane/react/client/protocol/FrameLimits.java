package art.arcane.react.client.protocol;

/** Bounds every frame is checked against on encode and decode. */
public final class FrameLimits {
  /** Largest clientbound payload: the custom payload limit of every supported platform. */
  public static final int MAX_S2C_PAYLOAD_BYTES = 1_048_576;
  /** Largest serverbound payload every server accepts (old Bukkit's plugin message limit). */
  public static final int MAX_C2S_PAYLOAD_BYTES = 32_766;
  public static final int MAX_FRAGMENTS = 32;
  /** Fragmented messages one assembler holds at once. */
  public static final int MAX_PENDING_MESSAGES = 8;
  public static final int MAX_S2C_FRAME_BYTES = MAX_FRAGMENTS * (MAX_S2C_PAYLOAD_BYTES - 16);
  public static final int MAX_C2S_FRAME_BYTES = MAX_FRAGMENTS * (MAX_C2S_PAYLOAD_BYTES - 16);
  public static final int MAX_TEXT_BYTES = 8192;
  public static final int MAX_ID_BYTES = 256;
  public static final int MAX_FRAMES_PER_SECOND = 40;
  public static final int VIOLATION_LIMIT = 3;
  public static final long VIOLATION_WINDOW_MILLIS = 10_000L;

  public static final int MAX_SUBSCRIBED = 64;
  public static final int MAX_CATALOG = 4096;
  public static final int MAX_MONITOR_GROUPS = 32;
  public static final int MAX_GROUP_SAMPLERS = 64;
  public static final int MAX_HUD_ENTRIES = MAX_CATALOG;
  public static final int DEFAULT_HUD_PERIOD_MILLIS = 250;
  public static final long HUD_KEYFRAME_MILLIS = 10_000L;
  public static final int HUD_BYTES_PER_SECOND = 2048;
  public static final long BUDGET_WINDOW_MILLIS = 10_000L;

  /** API bodies larger than this travel deflated. */
  public static final int DEFLATE_THRESHOLD_BYTES = 512;
  public static final String API_PREFIX = "/api/v1/";
  public static final int REQUESTS_PER_PLAYER = 2;
  public static final int REQUESTS_TOTAL = 8;
  public static final long REQUEST_TIMEOUT_MILLIS = 15_000L;

  public static final int MAP_TILE_PIXELS = 128;
  public static final int MAX_MAP_GRID = 8;
  public static final int MAX_MAP_PIXELS = MAP_TILE_PIXELS * MAX_MAP_GRID;
  public static final int MAX_MAP_HANDLES = 4;
  public static final int MAP_BYTES_PER_SECOND = 65_536;

  private FrameLimits() {
  }
}
