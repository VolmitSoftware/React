package art.arcane.react.client.protocol;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrameCodecTest {
  private static final byte[] JSON = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);

  @Test
  void clientFramesRoundTrip() throws ClientProtocolException {
    List<ClientFrame> frames = List.of(
        new ClientFrame.Hello(ClientProtocol.VERSION, ClientCapabilities.ALL, true),
        new ClientFrame.Hello(ClientProtocol.WITHDRAW, 0, false),
        new ClientFrame.Subscribe(250, List.of("tps", ClientFrame.Subscribe.MONITOR, "ünicode")),
        new ClientFrame.Subscribe(1000, List.of()),
        new ClientFrame.Cancel(Integer.MAX_VALUE),
        new ClientFrame.HudMode(true, false),
        new ClientFrame.MapList(),
        new ClientFrame.MapOpen(3, "react:hub", 1, 8),
        new ClientFrame.MapClose(3),
        new ClientFrame.MapInput(3, MapInputKind.SCROLL, 0.0F, 1.0F, 2),
        new ClientFrame.ScreenClick(12, 40, ScreenClickKind.SHIFT_RIGHT),
        new ClientFrame.ScreenClosed(12),
        new ClientFrame.ScreenInput(12, 40, "#3366ff"),
        new ClientFrame.MapCreate("react:hub", 4, 2, true));
    for (ClientFrame frame : frames) {
      assertEquals(frame, FrameCodec.decodeClient(FrameCodec.encode(frame)));
    }
  }

  @Test
  void aHudModeWithoutMonitorVisibilityReadsItFromReplaceVanilla() throws ClientProtocolException {
    byte[] current = FrameCodec.encode(new ClientFrame.HudMode(true, false));
    byte[] older = java.util.Arrays.copyOf(current, current.length - 1);
    assertEquals(new ClientFrame.HudMode(true, true), FrameCodec.decodeClient(older));
  }

  @Test
  void requestRoundTripsWithBody() throws ClientProtocolException {
    ClientFrame.Request request = new ClientFrame.Request(7, RequestMethod.POST, "/api/v1/profiler?x=1", JSON);
    ClientFrame.Request decoded = assertInstanceOf(ClientFrame.Request.class, FrameCodec.decodeClient(FrameCodec.encode(request)));
    assertEquals(7, decoded.id());
    assertEquals(RequestMethod.POST, decoded.method());
    assertEquals("/api/v1/profiler?x=1", decoded.path());
    assertArrayEquals(JSON, decoded.body());
  }

  @Test
  void serverFramesRoundTrip() throws ClientProtocolException {
    List<ServerFrame> frames = List.of(
        new ServerFrame.Offer(1, ClientCapabilities.ALL),
        new ServerFrame.Accept(1, 7, "Lobby", "fabric", "Mod", "4.0.0", ClientRole.OPERATOR),
        new ServerFrame.Catalog(4, List.of(new ServerFrame.CatalogEntry(0, "tps", "TPS", "", 2),
            new ServerFrame.CatalogEntry(1, "mspt", "MSPT", "ms", 0))),
        new ServerFrame.Monitor(List.of(new ServerFrame.MonitorGroup("Ticks", "#3DE8FF", List.of(0, 1)))),
        new ServerFrame.Hud(9, 1_700_000_000_123L, ServerFrame.Hud.KEYFRAME,
            List.of(new ServerFrame.HudEntry(0, 19.98F, "19.98", "", true), new ServerFrame.HudEntry(1, -1.5F, "--", "ms", false))),
        new ServerFrame.Reset("violations"),
        new ServerFrame.MapClosed(2, "gone"));
    for (ServerFrame frame : frames) {
      assertEquals(frame, FrameCodec.decodeServer(FrameCodec.encode(frame)));
    }
  }

  @Test
  void serverBodyFramesRoundTrip() throws ClientProtocolException {
    ServerFrame.Response response = assertInstanceOf(ServerFrame.Response.class, roundTrip(new ServerFrame.Response(5, 403, BodyEncoding.RAW, JSON)));
    assertEquals(403, response.status());
    assertArrayEquals(JSON, response.body());
    assertArrayEquals(JSON, assertInstanceOf(ServerFrame.Revisions.class, roundTrip(new ServerFrame.Revisions(JSON))).json());
    ServerFrame.Event event = assertInstanceOf(ServerFrame.Event.class, roundTrip(new ServerFrame.Event(EventKind.NOTICE, JSON)));
    assertEquals(EventKind.NOTICE, event.kind());
    assertArrayEquals(JSON, assertInstanceOf(ServerFrame.MapListing.class, roundTrip(new ServerFrame.MapListing(JSON))).json());
    byte[] indices = new byte[128 * 128];
    Arrays.fill(indices, (byte) 34);
    ServerFrame.MapFrame map = assertInstanceOf(ServerFrame.MapFrame.class,
        roundTrip(new ServerFrame.MapFrame(1, 896, 0, 128, 128, BodyEncoding.RAW, indices)));
    assertEquals(896, map.x());
    assertArrayEquals(indices, map.paletteIndices());
    byte[] deflated = BodyCodec.deflate(indices);
    ServerFrame.MapFrame packed = assertInstanceOf(ServerFrame.MapFrame.class,
        roundTrip(new ServerFrame.MapFrame(1, 0, 0, 128, 128, BodyEncoding.DEFLATE, deflated)));
    assertArrayEquals(indices, BodyCodec.decode(packed.encoding(), packed.paletteIndices(), 128 * 128));
    ServerFrame.Screen screen = assertInstanceOf(ServerFrame.Screen.class, roundTrip(new ServerFrame.Screen(9, ScreenKind.MENU, JSON)));
    assertEquals(9, screen.screenId());
    assertEquals(ScreenKind.MENU, screen.kind());
    assertArrayEquals(JSON, screen.json());
  }

  @Test
  void chartFramesRoundTripAndRejectOversizedCounts() throws ClientProtocolException {
    ServerFrame.MapData trend = new ServerFrame.MapData(3, new MapProjection.Trend("🧭".repeat(140), "5 ms",
        "L 1 ms", "H 5 ms", Collections.nCopies(MapProjection.MAX_POINTS, 5F)));
    ServerFrame.MapData bars = new ServerFrame.MapData(4, new MapProjection.Bars("Chunk share", "Total 12",
        List.of(new MapProjection.Bar("Plains", "75%", 0.75F), new MapProjection.Bar("Hills", "25%", 0.25F))));
    assertEquals(trend, roundTrip(trend));
    assertEquals(bars, roundTrip(bars));

    FrameWriter malformed = new FrameWriter(16);
    malformed.u8(0x4D);
    malformed.varInt(3);
    malformed.string("", 0);
    malformed.u8(1);
    malformed.string("", 0);
    malformed.varInt(MapProjection.MAX_BARS + 1);
    malformed.bytes(new byte[64], 64);
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeServer(malformed.toByteArray()));
    byte[] encoded = FrameCodec.encode(bars);
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeServer(Arrays.copyOf(encoded, encoded.length - 1)));
  }

  @Test
  void screenFramesUseTheirTypeBytes() throws ClientProtocolException {
    assertEquals(0x0A, FrameCodec.encode(new ClientFrame.ScreenClick(1, 0, ScreenClickKind.LEFT))[0]);
    assertEquals(0x0B, FrameCodec.encode(new ClientFrame.ScreenClosed(1))[0]);
    assertEquals(0x0D, FrameCodec.encode(new ClientFrame.ScreenInput(1, 0, ""))[0]);
    assertEquals(0x0C, FrameCodec.encode(new ClientFrame.MapCreate("a", 1, 1, false))[0]);
    assertEquals(0x4C, FrameCodec.encode(new ServerFrame.Screen(1, ScreenKind.CLOSE, new byte[0]))[0]);
  }

  @Test
  void mapCreateRejectsGridsOutsideTheLimit() {
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.MapCreate("a", 0, 1, false)));
    assertThrows(ClientProtocolException.class,
        () -> FrameCodec.encode(new ClientFrame.MapCreate("a", FrameLimits.MAX_MAP_GRID + 1, 1, false)));
  }

  @Test
  void typeBytesMatchTheContract() throws ClientProtocolException {
    assertEquals(0x01, FrameCodec.encode(new ClientFrame.Hello(1, 1, false))[0]);
    assertEquals(0x09, FrameCodec.encode(new ClientFrame.MapInput(0, MapInputKind.CLICK, 0.5F, 0.5F, 0))[0]);
    assertEquals(0x40, FrameCodec.encode(new ServerFrame.Offer(1, 1))[0]);
    assertEquals(0x48, FrameCodec.encode(new ServerFrame.Reset(""))[0]);
    assertEquals(0x4B, FrameCodec.encode(new ServerFrame.MapClosed(0, ""))[0]);
  }

  @Test
  void encodeRejectsOutOfBoundsValues() {
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.Request(1, RequestMethod.GET, "/pair", new byte[0])));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.Subscribe(250, Collections.nCopies(65, "x"))));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.Subscribe(250, List.of("x".repeat(257)))));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.MapOpen(1, "hub", 9, 1)));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.MapOpen(1, "hub", 0, 1)));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.MapInput(1, MapInputKind.CLICK, 1.5F, 0.0F, 0)));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.MapInput(1, MapInputKind.CLICK, Float.NaN, 0.0F, 0)));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.Cancel(-1)));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ServerFrame.Reset("x".repeat(8193))));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ServerFrame.Hud(1, 0L, 0,
        List.of(new ServerFrame.HudEntry(0, Float.POSITIVE_INFINITY, "", "", true)))));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ServerFrame.MapFrame(1, 1000, 0, 128, 128, BodyEncoding.RAW, new byte[128 * 128])));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ServerFrame.MapFrame(1, 0, 0, 2, 2, BodyEncoding.RAW, new byte[3])));
    List<ServerFrame.MonitorGroup> groups = new ArrayList<>();
    for (int index = 0; index < 33; index++) {
      groups.add(new ServerFrame.MonitorGroup("g", "#FFFFFF", List.of()));
    }
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ServerFrame.Monitor(groups)));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(new ClientFrame.Request(1, RequestMethod.POST, "/api/v1/x",
        new byte[FrameLimits.MAX_C2S_FRAME_BYTES])));
  }

  @Test
  void decodeRejectsMalformedInput() throws ClientProtocolException {
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[0]));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x33}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeServer(new byte[] {0x01, 1, 1, 0}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x40, 1, 1}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x01, 1, 1, 2}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x01, 1, 1}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x01, 1, 1, 0, 0}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x04, (byte) 0x81, 0x00}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x04, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0x0F}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x02, 1, 100}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(new byte[] {0x05, 0x01, 0x02, (byte) 0xC3, 0x28}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeServer(new byte[] {0x45, 1, 1, 9, 0}));
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeServer(new byte[] {0x47, 4, 0}));
    byte[] accept = FrameCodec.encode(new ServerFrame.Accept(1, 1, "s", "p", "Mod", "v", ClientRole.ADMIN));
    accept[accept.length - 1] = 3;
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeServer(accept));
    byte[] request = FrameCodec.encode(new ClientFrame.Request(1, RequestMethod.GET, "/api/v1/summary", new byte[0]));
    request[request.length - 2] = (byte) 0xFF;
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(request));
    byte[] badPath = FrameCodec.encode(new ClientFrame.Request(1, RequestMethod.GET, "/api/v1/summary", new byte[0]));
    badPath[4] = 'x';
    assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeClient(badPath));
  }

  @Test
  void truncationAtEveryOffsetIsRejected() throws ClientProtocolException {
    byte[] frame = FrameCodec.encode(new ServerFrame.Accept(1, 31, "Lobby", "paper", "Plugin", "4.0.0", ClientRole.VIEWER));
    for (int length = 1; length < frame.length; length++) {
      byte[] prefix = Arrays.copyOf(frame, length);
      assertThrows(ClientProtocolException.class, () -> FrameCodec.decodeServer(prefix));
    }
  }

  @Test
  void writerIsReusable() {
    FrameWriter out = new FrameWriter(16);
    FrameCodec.write(out, new ServerFrame.Offer(1, 3));
    byte[] first = out.toByteArray();
    out.reset();
    FrameCodec.write(out, new ServerFrame.Offer(1, 3));
    assertArrayEquals(first, out.toByteArray());
    assertTrue(FrameWriter.varIntSize(Integer.MAX_VALUE) == 5 && FrameWriter.varIntSize(127) == 1);
  }

  private static ServerFrame roundTrip(ServerFrame frame) throws ClientProtocolException {
    return FrameCodec.decodeServer(FrameCodec.encode(frame));
  }
}
