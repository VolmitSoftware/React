package art.arcane.react.client.maps;

import art.arcane.react.client.protocol.BodyEncoding;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.ArraySurface;
import art.arcane.react.client.ui.UiSurfaces;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

class MapClientTest {
  private final List<ClientFrame> sent = new ArrayList<>();
  private final MapClient client = new MapClient((ClientFrame frame) -> sent.add(frame), () -> UiSurfaces.ARRAY);

  @Test
  void viewsOpenedOfflineOpenWhenMapsAreOffered() {
    MapView view = client.openView("react-metrics", 2, 9);
    Assertions.assertTrue(sent.isEmpty());
    Assertions.assertEquals(8, view.gridH(), "grid clamps to the protocol limit");

    client.session(true);
    Assertions.assertEquals(List.of(new ClientFrame.MapOpen(view.handle(), "react-metrics", 2, 8)), sent);
  }

  @Test
  void aServerSwitchReopensEveryOpenView() {
    client.session(true);
    MapView view = client.openView("tick-time", 1, 1);
    client.session(false);
    client.session(true);

    Assertions.assertEquals(2, sent.size());
    Assertions.assertEquals(sent.get(0), sent.get(1));
    Assertions.assertFalse(view.closed());
  }

  @Test
  void framesPaintTheViewSurface() {
    client.session(true);
    MapView view = client.openView("tick-time", 1, 1);
    Assertions.assertNull(view.surface());
    byte[] indices = new byte[128 * 128];
    Arrays.fill(indices, (byte) 34);
    client.accept(new ServerFrame.MapFrame(view.handle(), 0, 0, 128, 128, BodyEncoding.RAW, indices));
    client.accept(new ServerFrame.MapFrame(view.handle(), 4, 4, 1, 1, BodyEncoding.RAW, new byte[] {18}));
    client.accept(new ServerFrame.MapFrame(view.handle() + 50, 0, 0, 1, 1, BodyEncoding.RAW, new byte[] {18}));

    ArraySurface surface = (ArraySurface) view.surface();
    Assertions.assertEquals(2, view.frames());
    Assertions.assertEquals(2, surface.uploads());
    Assertions.assertEquals(0xFFFFFFFF, surface.pixels()[0]);
    Assertions.assertEquals(0xFFFF0000, surface.pixels()[4 * 128 + 4]);
  }

  @Test
  void badFramesWarnAndLeaveTheViewIntact() {
    List<String> warnings = new ArrayList<>();
    client.onWarning(warnings::add);
    client.session(true);
    MapView view = client.openView("tick-time", 1, 1);
    client.accept(new ServerFrame.MapFrame(view.handle(), 120, 0, 16, 1, BodyEncoding.RAW, new byte[16]));

    Assertions.assertEquals(1, warnings.size());
    Assertions.assertFalse(view.closed());
  }

  @Test
  void closingSendsMapCloseOnceAndServerClosesKeepTheirReason() {
    client.session(true);
    MapView mine = client.openView("tick-time", 1, 1);
    MapView theirs = client.openView("chunk-sampler-map", 2, 2);
    sent.clear();

    mine.close();
    mine.close();
    client.accept(new ServerFrame.MapClosed(theirs.handle(), "limit"));

    Assertions.assertEquals(List.of(new ClientFrame.MapClose(mine.handle())), sent);
    Assertions.assertTrue(theirs.closed());
    Assertions.assertEquals("limit", theirs.closedReason());
    Assertions.assertEquals(0, client.openCount());
  }

  @Test
  void listingParsesInServerOrder() {
    client.session(true);
    client.requestListing();
    Assertions.assertEquals(List.of(new ClientFrame.MapList()), sent);
    String json = "[{\"id\":\"react-metrics\",\"name\":\"React\",\"category\":\"React\",\"categoryOrder\":2,"
        + "\"gridW\":2,\"gridH\":2,\"maxGridW\":8,\"maxGridH\":8,\"interactive\":false},"
        + "{\"id\":\"tick-time\",\"name\":\"Tick Time\",\"category\":\"Tick\",\"categoryOrder\":10,"
        + "\"gridW\":1,\"gridH\":1,\"maxGridW\":1,\"maxGridH\":1,\"interactive\":false},{\"name\":\"no id\"}]";
    client.accept(new ServerFrame.MapListing(json.getBytes(StandardCharsets.UTF_8)));

    Assertions.assertEquals(1, client.listingRevision());
    Assertions.assertEquals(List.of(
        new MapEntry("react-metrics", "React", "React", 2, 2, 2, 8, 8, false),
        new MapEntry("tick-time", "Tick Time", "Tick", 10, 1, 1, 1, 1, false)), client.listing());
    client.accept(new ServerFrame.MapListing("not json".getBytes(StandardCharsets.UTF_8)));
    Assertions.assertTrue(client.listing().isEmpty());
  }

  @Test
  void createSendsTheChosenRendererAndGridOnlyWhileMapsAreReady() {
    org.junit.jupiter.api.Assertions.assertFalse(client.create("react:tps", 2, 2, false));
    client.session(true);
    sent.clear();
    org.junit.jupiter.api.Assertions.assertTrue(client.create("react:tps", 3, 99, true));
    org.junit.jupiter.api.Assertions.assertEquals(
        new ClientFrame.MapCreate("react:tps", 3, MapClient.MAX_GRID, true), sent.get(sent.size() - 1));
  }
}
