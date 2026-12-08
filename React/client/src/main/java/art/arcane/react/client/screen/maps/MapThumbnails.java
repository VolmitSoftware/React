package art.arcane.react.client.screen.maps;

import art.arcane.react.client.hud.MapProjectionChart;
import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.maps.MapView;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Live gallery thumbnails within the server's handle limit: visible renderers take turns on a few one-tile views, each
 * kept open until its first frame lands in the renderer's thumbnail surface, then refreshed in rotation. Pictures stay
 * cached, least recently shown evicted first, so scrolling back shows them at once.
 */
final class MapThumbnails {
  static final long REFRESH_MS = 4_000L;
  static final long STALL_MS = 3_000L;
  static final int MAX_CACHED = 96;
  /** Opens are spaced out; each thumbnail costs an open and a close frame. */
  static final long OPEN_GAP_MS = 250L;

  private final MapClient client;
  private final UiSurfaces surfaces;
  private final Map<String, Thumb> thumbs = new LinkedHashMap<>(16, 0.75F, true);
  private final List<Thumb> live = new ArrayList<>(MapClient.MAX_HANDLES);
  private int sessionRevision;
  private long openedAtMs = Long.MIN_VALUE;

  MapThumbnails(MapClient client, UiSurfaces surfaces) {
    this.client = client;
    this.surfaces = surfaces;
    sessionRevision = client.sessionRevision();
  }

  /** The latest picture of {@code rendererId}, or null before its first frame. */
  UiSurface surface(String rendererId) {
    Thumb thumb = cached(rendererId);
    return thumb == null ? null : thumb.surface;
  }

  MapProjectionChart chart(String rendererId) {
    Thumb thumb = cached(rendererId);
    return thumb == null ? null : thumb.chart;
  }

  private Thumb cached(String rendererId) {
    checkSession();
    return thumbs.get(rendererId);
  }

  private void checkSession() {
    int revision = client.sessionRevision();
    if (revision != sessionRevision) {
      close();
      openedAtMs = Long.MIN_VALUE;
      sessionRevision = revision;
    }
  }

  long capturedAtMs(String rendererId) {
    Thumb thumb = cached(rendererId);
    return thumb == null ? Long.MIN_VALUE : thumb.capturedAtMs;
  }

  /** Harvests finished views, then opens the stalest visible renderer when a handle is spare and the gap has passed. */
  void update(List<String> visible, int spareHandles, long nowMs) {
    checkSession();
    harvest(nowMs);
    boolean due = openedAtMs == Long.MIN_VALUE || nowMs - openedAtMs >= OPEN_GAP_MS;
    if (spareHandles > 0 && due) {
      Thumb next = stalest(visible, nowMs);
      if (next != null) {
        next.view = client.openView(next.rendererId, 1, 1);
        next.openedAtMs = nowMs;
        openedAtMs = nowMs;
        live.add(next);
      }
    }
    trim(visible);
  }

  /** Closes every live view; pictures stay. */
  void pause() {
    for (Thumb thumb : live) {
      thumb.view.close();
      thumb.view = null;
    }
    live.clear();
  }

  void close() {
    pause();
    for (Thumb thumb : thumbs.values()) {
      thumb.releasePicture();
    }
    thumbs.clear();
  }

  int liveCount() {
    return live.size();
  }

  private void harvest(long nowMs) {
    Iterator<Thumb> iterator = live.iterator();
    while (iterator.hasNext()) {
      Thumb thumb = iterator.next();
      MapView view = thumb.view;
      UiSurface picture = view.surface();
      MapProjectionChart chart = view.chart();
      if (chart != null) {
        if (thumb.surface != null) {
          thumb.surface.close();
          thumb.surface = null;
        }
        if (thumb.chart == null) {
          thumb.chart = new MapProjectionChart(() -> surfaces);
        }
        thumb.chart.show(chart.projection());
        thumb.capturedAtMs = nowMs;
      } else if (picture != null && view.frames() > 0) {
        if (thumb.chart != null) {
          thumb.chart.close();
          thumb.chart = null;
        }
        if (thumb.surface == null) {
          thumb.surface = surfaces.create(picture.pixelWidth(), picture.pixelHeight());
        }
        System.arraycopy(picture.pixels(), 0, thumb.surface.pixels(), 0, thumb.surface.pixels().length);
        thumb.surface.markDirty();
        thumb.capturedAtMs = nowMs;
      } else if (!view.closed() && nowMs - thumb.openedAtMs < STALL_MS) {
        continue;
      } else {
        thumb.capturedAtMs = nowMs;
      }
      view.close();
      thumb.view = null;
      iterator.remove();
    }
  }

  private Thumb stalest(List<String> visible, long nowMs) {
    Thumb best = null;
    for (String rendererId : visible) {
      Thumb thumb = thumbs.computeIfAbsent(rendererId, Thumb::new);
      if (thumb.view != null || (thumb.capturedAtMs != Long.MIN_VALUE && nowMs - thumb.capturedAtMs < REFRESH_MS)) {
        continue;
      }
      if (best == null || thumb.capturedAtMs < best.capturedAtMs) {
        best = thumb;
      }
    }
    return best;
  }

  private void trim(List<String> visible) {
    if (thumbs.size() <= MAX_CACHED) {
      return;
    }
    Iterator<Map.Entry<String, Thumb>> iterator = thumbs.entrySet().iterator();
    while (iterator.hasNext() && thumbs.size() > MAX_CACHED) {
      Map.Entry<String, Thumb> entry = iterator.next();
      Thumb thumb = entry.getValue();
      if (thumb.view == null && !visible.contains(entry.getKey())) {
        thumb.releasePicture();
        iterator.remove();
      }
    }
  }

  private static final class Thumb {
    private final String rendererId;
    private UiSurface surface;
    private MapProjectionChart chart;
    private MapView view;
    private long capturedAtMs = Long.MIN_VALUE;
    private long openedAtMs;

    private Thumb(String rendererId) {
      this.rendererId = rendererId;
    }

    private void releasePicture() {
      if (surface != null) {
        surface.close();
        surface = null;
      }
      if (chart != null) {
        chart.close();
        chart = null;
      }
    }
  }
}
