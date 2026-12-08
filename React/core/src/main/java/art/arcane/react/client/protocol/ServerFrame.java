package art.arcane.react.client.protocol;

import java.util.List;
import java.util.Objects;

/** Clientbound frames of {@code react:ui}. */
public sealed interface ServerFrame {
  record Offer(int version, int mask) implements ServerFrame {
  }

  record Accept(int version, int mask, String serverName, String platform, String ownerNoun, String reactVersion,
      ClientRole role) implements ServerFrame {
    public Accept {
      Objects.requireNonNull(serverName, "serverName");
      Objects.requireNonNull(platform, "platform");
      Objects.requireNonNull(ownerNoun, "ownerNoun");
      Objects.requireNonNull(reactVersion, "reactVersion");
      Objects.requireNonNull(role, "role");
    }
  }

  record CatalogEntry(int index, String id, String name, String unit, int quality) {
    public CatalogEntry {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(unit, "unit");
    }
  }

  /** The sampler dictionary {@link Hud} entries index into. */
  record Catalog(int revision, List<CatalogEntry> entries) implements ServerFrame {
    public Catalog {
      entries = List.copyOf(entries);
    }
  }

  record MonitorGroup(String name, String colorHex, List<Integer> indexes) {
    public MonitorGroup {
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(colorHex, "colorHex");
      indexes = List.copyOf(indexes);
    }
  }

  /** The player's monitor configuration; resent when it changes. */
  record Monitor(List<MonitorGroup> groups) implements ServerFrame {
    public Monitor {
      groups = List.copyOf(groups);
    }
  }

  record HudEntry(int index, float value, String display, String suffix, boolean available) {
    public HudEntry {
      Objects.requireNonNull(display, "display");
      Objects.requireNonNull(suffix, "suffix");
    }
  }

  /** Changed entries since the last frame, or every subscribed entry when {@link #keyframe()}. */
  record Hud(int seq, long capturedAtMs, int flags, List<HudEntry> entries) implements ServerFrame {
    public static final int KEYFRAME = 1;

    public Hud {
      entries = List.copyOf(entries);
    }

    public boolean keyframe() {
      return (flags & KEYFRAME) != 0;
    }
  }

  /** A web API answer; the body is JSON, deflated when {@link BodyEncoding#DEFLATE}. */
  record Response(int id, int status, BodyEncoding encoding, byte[] body) implements ServerFrame {
    public Response {
      Objects.requireNonNull(encoding, "encoding");
      Objects.requireNonNull(body, "body");
    }
  }

  /** The {@code WebRevisions.Snapshot} JSON. */
  record Revisions(byte[] json) implements ServerFrame {
    public Revisions {
      Objects.requireNonNull(json, "json");
    }
  }

  record Event(EventKind kind, byte[] json) implements ServerFrame {
    public Event {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(json, "json");
    }
  }

  record Reset(String reason) implements ServerFrame {
    public Reset {
      Objects.requireNonNull(reason, "reason");
    }
  }

  /** JSON array of {@code {id,name,category,gridW,gridH,interactive}}. */
  record MapListing(byte[] json) implements ServerFrame {
    public MapListing {
      Objects.requireNonNull(json, "json");
    }
  }

  /**
   * A dirty rectangle of vanilla map palette indices, row-major, {@code w * h} bytes before encoding. The first frame of
   * a handle covers the whole view.
   */
  record MapFrame(int handle, int x, int y, int w, int h, BodyEncoding encoding, byte[] paletteIndices)
      implements ServerFrame {
    public MapFrame {
      Objects.requireNonNull(encoding, "encoding");
      Objects.requireNonNull(paletteIndices, "paletteIndices");
    }
  }

  record MapClosed(int handle, String reason) implements ServerFrame {
    public MapClosed {
      Objects.requireNonNull(reason, "reason");
    }
  }

  record MapData(int handle, MapProjection projection) implements ServerFrame {
    public MapData {
      Objects.requireNonNull(projection, "projection");
    }
  }

  /**
   * Opens, replaces or closes a native screen; {@code json} depends on {@code kind}. A screen id names one opened menu
   * so a late click on a replaced screen is dropped.
   */
  record Screen(int screenId, ScreenKind kind, byte[] json) implements ServerFrame {
    public Screen {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(json, "json");
    }
  }
}
