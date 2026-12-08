package art.arcane.react.client.server.maps;

import art.arcane.react.api.rendering.MapColors;
import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.api.rendering.MapRuntime;
import art.arcane.react.api.rendering.MapSettings;
import art.arcane.react.api.rendering.MegamapGrid;
import art.arcane.react.api.rendering.ProjectedMapRenderer;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.MapProjection;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.MapHost;
import art.arcane.react.platform.MapRenderTarget;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

class ClientMapServiceTest {
  private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
  private static final int BACKGROUND = 0x202020;
  private static final int MARK = 0xF0C050;

  private final List<ServerFrame> sent = new ArrayList<>();
  private final List<Runnable> scheduled = new ArrayList<>();
  private final AtomicLong clock = new AtomicLong(10_000L);
  private final MapSettings settings = new MapSettings();
  private MapRuntime<Object> runtime;
  private Marker marker;
  private int bytesPerSecond = FrameLimits.MAP_BYTES_PER_SECOND;
  private ClientMapService service;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    MapRendererRegistry registry = new MapRendererRegistry();
    marker = new Marker();
    registry.register(marker);
    runtime = new MapRuntime<Object>((MapHost<Object>) Mockito.mock(MapHost.class), settings, registry);
    runtime.start();
    service = new ClientMapService(() -> runtime, (Runnable task) -> scheduled.add(task), clock::get,
        () -> bytesPerSecond);
  }

  @AfterEach
  void tearDown() {
    runtime.stop();
  }

  @Test
  void listingNamesEveryRendererWithItsGrid() throws IOException {
    service.received(PLAYER, new ClientFrame.MapList(), sent::add);

    ServerFrame.MapListing listing = (ServerFrame.MapListing) roundTrip(sent.get(0));
    JsonNode entries = new ObjectMapper().readTree(listing.json());
    Assertions.assertEquals(1, entries.size(), "the unknown renderer is not listed");
    JsonNode entry = entries.get(0);
    Assertions.assertEquals("test-marker", entry.get("id").asText());
    Assertions.assertFalse(entry.get("category").asText().isBlank());
    Assertions.assertEquals(2, entry.get("gridW").asInt());
    Assertions.assertEquals(2, entry.get("gridH").asInt());
    Assertions.assertEquals(4, entry.get("maxGridW").asInt());
    Assertions.assertFalse(entry.get("interactive").asBoolean());
  }

  @Test
  void firstFrameCoversTheWholeWallThenOnlyChanges() throws ClientProtocolException {
    service.received(PLAYER, new ClientFrame.MapOpen(3, "test-marker", 2, 1), sent::add);
    Assertions.assertEquals(1, scheduled.size());
    tick();

    ServerFrame.MapFrame first = (ServerFrame.MapFrame) roundTrip(sent.get(0));
    Assertions.assertEquals(3, first.handle());
    Assertions.assertEquals(0, first.x());
    Assertions.assertEquals(0, first.y());
    Assertions.assertEquals(256, first.w());
    Assertions.assertEquals(128, first.h());
    byte[] pixels = BodyCodec.decode(first.encoding(), first.paletteIndices(), 256 * 128);
    Assertions.assertEquals(MapColors.indexFor(BACKGROUND), pixels[0]);
    Assertions.assertEquals(MapColors.indexFor(MARK), pixels[(10 * 256) + 200], "the wall spans both tiles");

    clock.addAndGet(settings.getHeldMapRedrawIntervalMs() + 1L);
    tick();
    Assertions.assertEquals(1, sent.size(), "an unchanged redraw sends nothing");

    marker.markX = 210;
    clock.addAndGet(settings.getHeldMapRedrawIntervalMs() + 1L);
    tick();
    ServerFrame.MapFrame delta = (ServerFrame.MapFrame) roundTrip(sent.get(1));
    Assertions.assertTrue(delta.x() >= 128, "only the right tile changed");
    Assertions.assertTrue(delta.w() * delta.h() < 128 * 128);
    byte[] changed = BodyCodec.decode(delta.encoding(), delta.paletteIndices(), delta.w() * delta.h());
    Assertions.assertEquals(delta.w() * delta.h(), changed.length);
  }

  @Test
  void capableViewsStreamOnlyChangedDataAndLegacyViewsStillRasterize() {
    service.received(PLAYER, new ClientFrame.MapOpen(1, "test-marker", 2, 2), true, sent::add);
    tick();

    ServerFrame.MapData chart = Assertions.assertInstanceOf(ServerFrame.MapData.class, roundTrip(sent.getFirst()));
    Assertions.assertEquals(1, chart.handle());
    Assertions.assertEquals(256, marker.historyPoints);
    Assertions.assertEquals(0, marker.renders);
    clock.addAndGet(150L);
    tick();
    Assertions.assertEquals(1, marker.projections);
    clock.addAndGet(350L);
    tick();
    Assertions.assertEquals(2, marker.projections);
    Assertions.assertEquals(1, sent.size());

    marker.markX++;
    clock.addAndGet(500L);
    tick();
    Assertions.assertInstanceOf(ServerFrame.MapData.class, sent.get(1));
    Assertions.assertEquals(0, marker.renders);

    service.received(PLAYER, new ClientFrame.MapOpen(1, "test-marker", 2, 2), sent::add);
    tick();
    Assertions.assertInstanceOf(ServerFrame.MapFrame.class, sent.get(2));
    Assertions.assertEquals(4, marker.renders);
  }

  @Test
  void refusesUnknownRenderersOversizedGridsAndAFifthHandle() {
    service.received(PLAYER, new ClientFrame.MapOpen(1, "no-such-map", 1, 1), sent::add);
    service.received(PLAYER, new ClientFrame.MapOpen(2, "test-marker", 8, 8), sent::add);
    for (int handle = 10; handle < 10 + FrameLimits.MAX_MAP_HANDLES + 1; handle++) {
      service.received(PLAYER, new ClientFrame.MapOpen(handle, "test-marker", 1, 1), sent::add);
    }

    Assertions.assertEquals(new ServerFrame.MapClosed(1, ClientMapService.CLOSED_UNKNOWN), sent.get(0));
    Assertions.assertEquals(new ServerFrame.MapClosed(2, ClientMapService.CLOSED_GRID), sent.get(1));
    Assertions.assertEquals(new ServerFrame.MapClosed(14, ClientMapService.CLOSED_LIMIT), sent.get(2));
    Assertions.assertEquals(3, sent.size());
  }

  @Test
  void reopeningAHandleReplacesItsView() {
    service.received(PLAYER, new ClientFrame.MapOpen(1, "test-marker", 1, 1), sent::add);
    service.received(PLAYER, new ClientFrame.MapOpen(1, "test-marker", 2, 2), sent::add);
    tick();

    Assertions.assertEquals(1, sent.size());
    ServerFrame.MapFrame frame = (ServerFrame.MapFrame) sent.get(0);
    Assertions.assertEquals(256, frame.w());
    Assertions.assertEquals(256, frame.h());
  }

  @Test
  void framesWaitForTheByteBudget() {
    bytesPerSecond = 16;
    service.received(PLAYER, new ClientFrame.MapOpen(1, "test-marker", 1, 1), sent::add);
    service.received(PLAYER, new ClientFrame.MapOpen(2, "test-marker", 1, 1), sent::add);
    tick();
    Assertions.assertEquals(1, sent.size(), "the first frame overdraws the allowance and the second waits");

    clock.addAndGet(100L);
    tick();
    Assertions.assertEquals(1, sent.size());

    clock.addAndGet(60_000L);
    tick();
    Assertions.assertEquals(2, sent.size());
    Assertions.assertEquals(2, ((ServerFrame.MapFrame) sent.get(1)).handle());
  }

  @Test
  void closingEveryViewStopsTicking() {
    service.received(PLAYER, new ClientFrame.MapOpen(1, "test-marker", 1, 1), sent::add);
    tick();
    service.received(PLAYER, new ClientFrame.MapClose(1), sent::add);
    tick();

    Assertions.assertTrue(scheduled.isEmpty());
    service.received(PLAYER, new ClientFrame.MapOpen(2, "test-marker", 1, 1), sent::add);
    service.left(PLAYER);
    tick();
    Assertions.assertEquals(1, sent.size());
    Assertions.assertTrue(scheduled.isEmpty());
  }

  @Test
  void stoppedRuntimeClosesOpenViews() {
    service.received(PLAYER, new ClientFrame.MapOpen(4, "test-marker", 1, 1), sent::add);
    runtime.stop();
    tick();

    Assertions.assertEquals(List.of(new ServerFrame.MapClosed(4, ClientMapService.CLOSED_STOPPED)), sent);
    service.received(PLAYER, new ClientFrame.MapOpen(5, "test-marker", 1, 1), sent::add);
    Assertions.assertEquals(new ServerFrame.MapClosed(5, ClientMapService.CLOSED_UNAVAILABLE), sent.get(1));
  }

  private void tick() {
    List<Runnable> due = new ArrayList<>(scheduled);
    scheduled.clear();
    for (Runnable task : due) {
      task.run();
    }
  }

  private static ServerFrame roundTrip(ServerFrame frame) {
    try {
      return FrameCodec.decodeServer(FrameCodec.encode(frame));
    } catch (ClientProtocolException exception) {
      throw new AssertionError(exception);
    }
  }

  private static final class Marker implements ProjectedMapRenderer {
    private int markX = 200;
    private int renders;
    private int projections;
    private int historyPoints;

    @Override
    public MapProjection projection(MapRenderTarget target, int points) {
      Assertions.assertEquals(PLAYER, target.viewerId());
      projections++;
      historyPoints = points;
      return new MapProjection.Trend("Marker", Integer.toString(markX), "", "", List.of((float) markX));
    }

    @Override
    public String getId() {
      return "test-marker";
    }

    @Override
    public MegamapGrid.MegamapCapability megamapCapability() {
      return MegamapGrid.MegamapCapability.adaptive(4, 4);
    }

    @Override
    public void render() {
      renders++;
      fillRgb(0, 0, width(), height(), BACKGROUND);
      fillRgb(markX, 8, 6, 6, MARK);
    }
  }
}
