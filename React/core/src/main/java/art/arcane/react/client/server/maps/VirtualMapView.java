package art.arcane.react.client.server.maps;

import art.arcane.react.api.rendering.MapComposer;
import art.arcane.react.api.rendering.MapDelivery;
import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.api.rendering.MegamapGrid;
import art.arcane.react.api.rendering.ReactRenderer;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.BodyEncoding;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.DirtyRect;
import art.arcane.react.platform.MapRenderTarget;

import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * One open handle: a renderer drawn into {@code gridW} by {@code gridH} virtual map tiles, each a {@link MapComposer}
 * with its own virtual map id and megamap tile, so the renderer lays itself out exactly as on an item-frame wall.
 * Changes queue in {@link MapDelivery} with the player as receiver; {@link #take} assembles them into one dirty rect.
 */
final class VirtualMapView implements ServedMapView {
  static final int TILE = ReactRenderer.CANVAS_SIZE;

  private final int handle;
  private final int gridW;
  private final int gridH;
  private final UUID playerId;
  private final MapDelivery delivery;
  private final MapComposer[] composers;
  private final MapRenderTarget[] targets;
  private final MegamapGrid.MegamapTile[] tiles;
  private final byte[] canvas;
  private volatile boolean closed;

  VirtualMapView(int handle, ReactRenderer renderer, int gridW, int gridH, UUID playerId, MapDelivery delivery,
      IntSupplier virtualIds) {
    this.handle = handle;
    this.gridW = gridW;
    this.gridH = gridH;
    this.playerId = playerId;
    this.delivery = delivery;
    int count = gridW * gridH;
    this.composers = new MapComposer[count];
    this.targets = new MapRenderTarget[count];
    this.tiles = new MegamapGrid.MegamapTile[count];
    this.canvas = new byte[count * TILE * TILE];
    for (int index = 0; index < count; index++) {
      int mapId = virtualIds.getAsInt();
      composers[index] = new MapComposer(mapId, null, renderer);
      targets[index] = new MapRenderTarget(mapId, null, playerId);
      tiles[index] = count == 1 ? null : new MegamapGrid.MegamapTile(gridW, gridH, index % gridW, index / gridW);
    }
  }

  int pixelWidth() {
    return gridW * TILE;
  }

  int pixelHeight() {
    return gridH * TILE;
  }

  @Override
  public ServerFrame update(MapRendererRegistry registry, long intervalMs, int tileBudget, long nowMs) {
    if (closed) {
      return null;
    }
    compose(registry, intervalMs, tileBudget, nowMs);
    return closed ? null : take(nowMs);
  }

  /** Draws every tile that is due; changed areas are copied into the view canvas and queued for the player. */
  void compose(MapRendererRegistry registry, long intervalMs, int tileBudget, long nowMs) {
    for (int index = 0; index < composers.length && !closed; index++) {
      MapComposer composer = composers[index];
      DirtyRect changed = composer.compose(registry, targets[index], tiles[index], null, intervalMs, tileBudget, nowMs);
      if (changed.isEmpty()) {
        continue;
      }
      byte[] published = composer.published();
      if (published == null) {
        continue;
      }
      int originX = (index % gridW) * TILE;
      int originY = (index / gridW) * TILE;
      int stride = pixelWidth();
      for (int row = changed.y0(); row < changed.y1(); row++) {
        System.arraycopy(published, row * TILE + changed.x0(), canvas, (originY + row) * stride + originX + changed.x0(),
            changed.width());
      }
      delivery.changed(targets[index].mapId(), changed);
    }
  }

  /** Everything the player has not received yet as one frame, or null when nothing is pending. */
  ServerFrame.MapFrame take(long nowMs) {
    int x0 = Integer.MAX_VALUE;
    int y0 = Integer.MAX_VALUE;
    int x1 = 0;
    int y1 = 0;
    for (int index = 0; index < composers.length; index++) {
      DirtyRect pending = delivery.take(targets[index].mapId(), playerId, nowMs);
      if (pending.isEmpty()) {
        continue;
      }
      int originX = (index % gridW) * TILE;
      int originY = (index / gridW) * TILE;
      x0 = Math.min(x0, originX + pending.x0());
      y0 = Math.min(y0, originY + pending.y0());
      x1 = Math.max(x1, originX + pending.x1());
      y1 = Math.max(y1, originY + pending.y1());
    }
    if (x0 >= x1 || y0 >= y1) {
      return null;
    }
    return frame(handle, canvas, pixelWidth(), x0, y0, x1 - x0, y1 - y0);
  }

  @Override
  public void close() {
    closed = true;
    for (int index = 0; index < composers.length; index++) {
      composers[index].close();
      delivery.forget(targets[index].mapId());
    }
  }

  /** The {@code w} by {@code h} rectangle at {@code x}, {@code y} of a row-major canvas, deflated when that is smaller. */
  static ServerFrame.MapFrame frame(int handle, byte[] canvas, int stride, int x, int y, int w, int h) {
    byte[] raw = new byte[w * h];
    for (int row = 0; row < h; row++) {
      System.arraycopy(canvas, (y + row) * stride + x, raw, row * w, w);
    }
    if (BodyCodec.worthDeflating(raw.length)) {
      byte[] deflated = BodyCodec.deflate(raw);
      if (deflated.length < raw.length) {
        return new ServerFrame.MapFrame(handle, x, y, w, h, BodyEncoding.DEFLATE, deflated);
      }
    }
    return new ServerFrame.MapFrame(handle, x, y, w, h, BodyEncoding.RAW, raw);
  }
}
