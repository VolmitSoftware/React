package art.arcane.react.client.screen.maps;

import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.protocol.BodyEncoding;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.MapProjection;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.UiSurfaces;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class MapThumbnailsTest {
  @Test
  void opensAreSpacedSoAGalleryNeverFloodsTheServer() {
    List<ClientFrame> sent = new ArrayList<>();
    MapClient client = new MapClient((ClientFrame frame) -> sent.add(frame), () -> UiSurfaces.ARRAY);
    client.session(true);
    MapThumbnails thumbnails = new MapThumbnails(client, UiSurfaces.ARRAY);
    List<String> visible = new ArrayList<>();
    for (int index = 0; index < 40; index++) {
      visible.add("renderer-" + index);
    }
    for (long nowMs = 0L; nowMs < 1_000L; nowMs += 5L) {
      thumbnails.update(visible, MapClient.MAX_HANDLES - client.openCount(), nowMs);
    }
    long opens = sent.stream().filter((ClientFrame frame) -> frame instanceof ClientFrame.MapOpen).count();
    Assertions.assertEquals(1_000L / MapThumbnails.OPEN_GAP_MS, opens);
  }

  @Test
  void picturesSurviveAPauseAndTheLeastRecentlyShownAreEvictedFirst() {
    List<ClientFrame> sent = new ArrayList<>();
    MapClient client = new MapClient((ClientFrame frame) -> sent.add(frame), () -> UiSurfaces.ARRAY);
    client.session(true);
    MapThumbnails thumbnails = new MapThumbnails(client, UiSurfaces.ARRAY);
    thumbnails.update(List.of("a"), 1, 0L);
    ClientFrame.MapOpen open = (ClientFrame.MapOpen) sent.get(0);
    int tile = FrameLimits.MAP_TILE_PIXELS;
    client.accept(new ServerFrame.MapFrame(open.handle(), 0, 0, tile, tile, BodyEncoding.RAW, new byte[tile * tile]));
    thumbnails.update(List.of("a"), 1, 10L);
    thumbnails.pause();
    Assertions.assertNotNull(thumbnails.surface("a"));

    long nowMs = 1_000L;
    thumbnails.update(range(0, MapThumbnails.MAX_CACHED - 1), 1, nowMs);
    thumbnails.pause();
    Assertions.assertNotNull(thumbnails.surface("a"), "shown again, so newest");
    thumbnails.update(range(MapThumbnails.MAX_CACHED - 1, MapThumbnails.MAX_CACHED + 4), 1, nowMs + 1_000L);
    Assertions.assertNotNull(thumbnails.surface("a"));
    Assertions.assertEquals(Long.MIN_VALUE, thumbnails.capturedAtMs("renderer-0"));
    thumbnails.close();
    Assertions.assertNull(thumbnails.surface("a"));
  }

  @Test
  void chartThumbnailsSurviveClosingTheHandleAndClearOnServerSwitch() {
    List<ClientFrame> sent = new ArrayList<>();
    MapClient client = new MapClient(sent::add, () -> UiSurfaces.ARRAY);
    client.session(true);
    MapThumbnails thumbnails = new MapThumbnails(client, UiSurfaces.ARRAY);
    thumbnails.update(List.of("tick-time"), 1, 0L);
    ClientFrame.MapOpen open = (ClientFrame.MapOpen) sent.get(0);
    MapProjection.Trend trend = new MapProjection.Trend("Tick time", "20 ms", "", "", List.of(12F, 20F));
    client.accept(new ServerFrame.MapData(open.handle(), trend));
    thumbnails.update(List.of("tick-time"), 1, 10L);

    Assertions.assertEquals(new ClientFrame.MapClose(open.handle()), sent.get(sent.size() - 1));
    Assertions.assertEquals(trend, thumbnails.chart("tick-time").projection());
    Assertions.assertNull(thumbnails.surface("tick-time"));
    client.session(false);
    client.session(true);
    Assertions.assertNull(thumbnails.chart("tick-time"));
  }

  private static List<String> range(int from, int to) {
    List<String> ids = new ArrayList<>();
    for (int index = from; index < to; index++) {
      ids.add("renderer-" + index);
    }
    return ids;
  }
}
