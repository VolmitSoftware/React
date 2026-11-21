package art.arcane.react.client.screen.maps;

import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.protocol.ClientFrame;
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
}
