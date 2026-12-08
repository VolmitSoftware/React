package art.arcane.react.client.protocol;

import java.util.ArrayList;
import java.util.List;

/**
 * Binary form of every frame: a {@code u8} type, then the fields in declaration order. Varints carry counts and ids,
 * {@code f32} and {@code i64} are big-endian, strings are UTF-8 with a varint length, byte bodies carry a varint
 * length. Every count and length is bounded by {@link FrameLimits}; any violation is a
 * {@link ClientProtocolException}.
 */
public final class FrameCodec {
  public static final int C2S_HELLO = 0x01;
  public static final int C2S_SUBSCRIBE = 0x02;
  public static final int C2S_REQUEST = 0x03;
  public static final int C2S_CANCEL = 0x04;
  public static final int C2S_HUD_MODE = 0x05;
  public static final int C2S_MAP_LIST = 0x06;
  public static final int C2S_MAP_OPEN = 0x07;
  public static final int C2S_MAP_CLOSE = 0x08;
  public static final int C2S_MAP_INPUT = 0x09;
  public static final int C2S_SCREEN_CLICK = 0x0A;
  public static final int C2S_SCREEN_CLOSED = 0x0B;
  public static final int C2S_MAP_CREATE = 0x0C;
  public static final int C2S_SCREEN_INPUT = 0x0D;
  public static final int S2C_OFFER = 0x40;
  public static final int S2C_ACCEPT = 0x41;
  public static final int S2C_CATALOG = 0x42;
  public static final int S2C_MONITOR = 0x43;
  public static final int S2C_HUD = 0x44;
  public static final int S2C_RESPONSE = 0x45;
  public static final int S2C_REVISIONS = 0x46;
  public static final int S2C_EVENT = 0x47;
  public static final int S2C_RESET = 0x48;
  public static final int S2C_MAP_LISTING = 0x49;
  public static final int S2C_MAP_FRAME = 0x4A;
  public static final int S2C_MAP_CLOSED = 0x4B;
  public static final int S2C_SCREEN = 0x4C;
  public static final int S2C_MAP_DATA = 0x4D;
  /** Wrapper for one slice of a frame too large for one payload; see {@link FrameFragments}. */
  public static final int FRAGMENT = 0x7F;

  private static final int ID = FrameLimits.MAX_ID_BYTES;
  private static final int TEXT = FrameLimits.MAX_TEXT_BYTES;

  private FrameCodec() {
  }

  public static byte[] encode(ClientFrame frame) throws ClientProtocolException {
    FrameWriter out = new FrameWriter(64);
    try {
      write(out, frame);
    } catch (IllegalArgumentException exception) {
      throw new ClientProtocolException("cannot encode " + frame.getClass().getSimpleName() + ": " + exception.getMessage(), exception);
    }
    return finish(out, FrameLimits.MAX_C2S_FRAME_BYTES);
  }

  public static byte[] encode(ServerFrame frame) throws ClientProtocolException {
    FrameWriter out = new FrameWriter(64);
    try {
      write(out, frame);
    } catch (IllegalArgumentException exception) {
      throw new ClientProtocolException("cannot encode " + frame.getClass().getSimpleName() + ": " + exception.getMessage(), exception);
    }
    return finish(out, FrameLimits.MAX_S2C_FRAME_BYTES);
  }

  public static ClientFrame decodeClient(byte[] data) throws ClientProtocolException {
    require(data, FrameLimits.MAX_C2S_FRAME_BYTES);
    try {
      FrameReader in = new FrameReader(data);
      ClientFrame frame = readClient(in);
      in.expectEnd();
      return frame;
    } catch (IllegalArgumentException exception) {
      throw new ClientProtocolException("malformed client frame: " + exception.getMessage(), exception);
    }
  }

  public static ServerFrame decodeServer(byte[] data) throws ClientProtocolException {
    require(data, FrameLimits.MAX_S2C_FRAME_BYTES);
    try {
      FrameReader in = new FrameReader(data);
      ServerFrame frame = readServer(in);
      in.expectEnd();
      return frame;
    } catch (IllegalArgumentException exception) {
      throw new ClientProtocolException("malformed server frame: " + exception.getMessage(), exception);
    }
  }

  /** Writes {@code frame} into a reusable writer; bounds throw {@link IllegalArgumentException}. */
  public static void write(FrameWriter out, ClientFrame frame) {
    if (frame instanceof ClientFrame.Hello) {
      ClientFrame.Hello hello = (ClientFrame.Hello) frame;
      out.u8(C2S_HELLO);
      out.varInt(hello.version());
      out.varInt(hello.mask());
      out.bool(hello.replaceVanilla());
    } else if (frame instanceof ClientFrame.Subscribe) {
      ClientFrame.Subscribe subscribe = (ClientFrame.Subscribe) frame;
      out.u8(C2S_SUBSCRIBE);
      out.varInt(subscribe.periodMs());
      bound(subscribe.samplerIds().size(), FrameLimits.MAX_SUBSCRIBED, "samplers");
      out.varInt(subscribe.samplerIds().size());
      for (String id : subscribe.samplerIds()) {
        out.string(id, ID);
      }
    } else if (frame instanceof ClientFrame.Request) {
      ClientFrame.Request request = (ClientFrame.Request) frame;
      apiPath(request.path());
      out.u8(C2S_REQUEST);
      out.varInt(request.id());
      out.u8(request.method().ordinal());
      out.string(request.path(), TEXT);
      out.bytes(request.body(), FrameLimits.MAX_C2S_FRAME_BYTES);
    } else if (frame instanceof ClientFrame.Cancel) {
      out.u8(C2S_CANCEL);
      out.varInt(((ClientFrame.Cancel) frame).id());
    } else if (frame instanceof ClientFrame.HudMode) {
      out.u8(C2S_HUD_MODE);
      out.bool(((ClientFrame.HudMode) frame).replaceVanilla());
      out.bool(((ClientFrame.HudMode) frame).monitorVisible());
    } else if (frame instanceof ClientFrame.MapList) {
      out.u8(C2S_MAP_LIST);
    } else if (frame instanceof ClientFrame.MapOpen) {
      ClientFrame.MapOpen open = (ClientFrame.MapOpen) frame;
      grid(open.gridW());
      grid(open.gridH());
      out.u8(C2S_MAP_OPEN);
      out.varInt(open.handle());
      out.string(open.rendererId(), ID);
      out.varInt(open.gridW());
      out.varInt(open.gridH());
    } else if (frame instanceof ClientFrame.MapClose) {
      out.u8(C2S_MAP_CLOSE);
      out.varInt(((ClientFrame.MapClose) frame).handle());
    } else if (frame instanceof ClientFrame.MapInput) {
      ClientFrame.MapInput input = (ClientFrame.MapInput) frame;
      unit(input.u());
      unit(input.v());
      out.u8(C2S_MAP_INPUT);
      out.varInt(input.handle());
      out.u8(input.kind().ordinal());
      out.f32(input.u());
      out.f32(input.v());
      out.varInt(input.button());
    } else if (frame instanceof ClientFrame.ScreenClick) {
      ClientFrame.ScreenClick click = (ClientFrame.ScreenClick) frame;
      out.u8(C2S_SCREEN_CLICK);
      out.varInt(click.screenId());
      out.varInt(click.slot());
      out.u8(click.click().ordinal());
    } else if (frame instanceof ClientFrame.ScreenClosed) {
      out.u8(C2S_SCREEN_CLOSED);
      out.varInt(((ClientFrame.ScreenClosed) frame).screenId());
    } else if (frame instanceof ClientFrame.ScreenInput) {
      ClientFrame.ScreenInput input = (ClientFrame.ScreenInput) frame;
      out.u8(C2S_SCREEN_INPUT);
      out.varInt(input.screenId());
      out.varInt(input.slot());
      out.string(input.text(), ID);
    } else if (frame instanceof ClientFrame.MapCreate) {
      ClientFrame.MapCreate create = (ClientFrame.MapCreate) frame;
      grid(create.gridW());
      grid(create.gridH());
      out.u8(C2S_MAP_CREATE);
      out.string(create.rendererId(), ID);
      out.varInt(create.gridW());
      out.varInt(create.gridH());
      out.bool(create.inventory());
    } else {
      throw new IllegalArgumentException("unknown client frame " + frame);
    }
  }

  /** Writes {@code frame} into a reusable writer; bounds throw {@link IllegalArgumentException}. */
  public static void write(FrameWriter out, ServerFrame frame) {
    if (frame instanceof ServerFrame.Offer) {
      ServerFrame.Offer offer = (ServerFrame.Offer) frame;
      out.u8(S2C_OFFER);
      out.varInt(offer.version());
      out.varInt(offer.mask());
    } else if (frame instanceof ServerFrame.Accept) {
      ServerFrame.Accept accept = (ServerFrame.Accept) frame;
      out.u8(S2C_ACCEPT);
      out.varInt(accept.version());
      out.varInt(accept.mask());
      out.string(accept.serverName(), TEXT);
      out.string(accept.platform(), ID);
      out.string(accept.ownerNoun(), ID);
      out.string(accept.reactVersion(), ID);
      out.u8(accept.role().code());
    } else if (frame instanceof ServerFrame.Catalog) {
      ServerFrame.Catalog catalog = (ServerFrame.Catalog) frame;
      out.u8(S2C_CATALOG);
      out.varInt(catalog.revision());
      bound(catalog.entries().size(), FrameLimits.MAX_CATALOG, "catalog entries");
      out.varInt(catalog.entries().size());
      for (ServerFrame.CatalogEntry entry : catalog.entries()) {
        out.varInt(entry.index());
        out.string(entry.id(), ID);
        out.string(entry.name(), TEXT);
        out.string(entry.unit(), ID);
        out.u8(entry.quality());
      }
    } else if (frame instanceof ServerFrame.Monitor) {
      ServerFrame.Monitor monitor = (ServerFrame.Monitor) frame;
      out.u8(S2C_MONITOR);
      bound(monitor.groups().size(), FrameLimits.MAX_MONITOR_GROUPS, "monitor groups");
      out.varInt(monitor.groups().size());
      for (ServerFrame.MonitorGroup group : monitor.groups()) {
        out.string(group.name(), TEXT);
        out.string(group.colorHex(), ID);
        bound(group.indexes().size(), FrameLimits.MAX_GROUP_SAMPLERS, "group samplers");
        out.varInt(group.indexes().size());
        for (Integer index : group.indexes()) {
          out.varInt(index);
        }
      }
    } else if (frame instanceof ServerFrame.Hud) {
      ServerFrame.Hud hud = (ServerFrame.Hud) frame;
      out.u8(S2C_HUD);
      out.varInt(hud.seq());
      out.i64(hud.capturedAtMs());
      out.u8(hud.flags());
      bound(hud.entries().size(), FrameLimits.MAX_HUD_ENTRIES, "hud entries");
      out.varInt(hud.entries().size());
      for (ServerFrame.HudEntry entry : hud.entries()) {
        out.varInt(entry.index());
        out.f32(entry.value());
        out.string(entry.display(), ID);
        out.string(entry.suffix(), ID);
        out.bool(entry.available());
      }
    } else if (frame instanceof ServerFrame.Response) {
      ServerFrame.Response response = (ServerFrame.Response) frame;
      out.u8(S2C_RESPONSE);
      out.varInt(response.id());
      out.varInt(response.status());
      out.u8(response.encoding().ordinal());
      out.bytes(response.body(), FrameLimits.MAX_S2C_FRAME_BYTES);
    } else if (frame instanceof ServerFrame.Revisions) {
      out.u8(S2C_REVISIONS);
      out.bytes(((ServerFrame.Revisions) frame).json(), FrameLimits.MAX_S2C_FRAME_BYTES);
    } else if (frame instanceof ServerFrame.Event) {
      ServerFrame.Event event = (ServerFrame.Event) frame;
      out.u8(S2C_EVENT);
      out.u8(event.kind().ordinal());
      out.bytes(event.json(), FrameLimits.MAX_S2C_FRAME_BYTES);
    } else if (frame instanceof ServerFrame.Reset) {
      out.u8(S2C_RESET);
      out.string(((ServerFrame.Reset) frame).reason(), TEXT);
    } else if (frame instanceof ServerFrame.MapListing) {
      out.u8(S2C_MAP_LISTING);
      out.bytes(((ServerFrame.MapListing) frame).json(), FrameLimits.MAX_S2C_FRAME_BYTES);
    } else if (frame instanceof ServerFrame.MapFrame) {
      ServerFrame.MapFrame map = (ServerFrame.MapFrame) frame;
      mapRect(map.x(), map.y(), map.w(), map.h(), map.encoding(), map.paletteIndices().length);
      out.u8(S2C_MAP_FRAME);
      out.varInt(map.handle());
      out.varInt(map.x());
      out.varInt(map.y());
      out.varInt(map.w());
      out.varInt(map.h());
      out.u8(map.encoding().ordinal());
      out.bytes(map.paletteIndices(), FrameLimits.MAX_S2C_FRAME_BYTES);
    } else if (frame instanceof ServerFrame.MapClosed) {
      ServerFrame.MapClosed closed = (ServerFrame.MapClosed) frame;
      out.u8(S2C_MAP_CLOSED);
      out.varInt(closed.handle());
      out.string(closed.reason(), TEXT);
    } else if (frame instanceof ServerFrame.MapData data) {
      out.u8(S2C_MAP_DATA);
      out.varInt(data.handle());
      writeProjection(out, data.projection());
    } else if (frame instanceof ServerFrame.Screen) {
      ServerFrame.Screen screen = (ServerFrame.Screen) frame;
      out.u8(S2C_SCREEN);
      out.varInt(screen.screenId());
      out.u8(screen.kind().ordinal());
      out.bytes(screen.json(), FrameLimits.MAX_S2C_FRAME_BYTES);
    } else {
      throw new IllegalArgumentException("unknown server frame " + frame);
    }
  }

  private static ClientFrame readClient(FrameReader in) {
    int type = in.u8();
    switch (type) {
      case C2S_HELLO:
        return new ClientFrame.Hello(in.varInt(), in.varInt(), in.bool());
      case C2S_SUBSCRIBE: {
        int period = in.varInt();
        int count = in.count(FrameLimits.MAX_SUBSCRIBED);
        List<String> ids = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
          ids.add(in.string(ID));
        }
        return new ClientFrame.Subscribe(period, ids);
      }
      case C2S_REQUEST: {
        int id = in.varInt();
        RequestMethod method = ordinal(RequestMethod.values(), in.u8(), "method");
        String path = in.string(TEXT);
        apiPath(path);
        return new ClientFrame.Request(id, method, path, in.bytes(FrameLimits.MAX_C2S_FRAME_BYTES));
      }
      case C2S_CANCEL:
        return new ClientFrame.Cancel(in.varInt());
      case C2S_HUD_MODE: {
        boolean replace = in.bool();
        return new ClientFrame.HudMode(replace, in.remaining() > 0 ? in.bool() : replace);
      }
      case C2S_MAP_LIST:
        return new ClientFrame.MapList();
      case C2S_MAP_OPEN: {
        int handle = in.varInt();
        String renderer = in.string(ID);
        int gridW = grid(in.varInt());
        int gridH = grid(in.varInt());
        return new ClientFrame.MapOpen(handle, renderer, gridW, gridH);
      }
      case C2S_MAP_CLOSE:
        return new ClientFrame.MapClose(in.varInt());
      case C2S_MAP_INPUT: {
        int handle = in.varInt();
        MapInputKind kind = ordinal(MapInputKind.values(), in.u8(), "map input");
        float u = unit(in.f32());
        float v = unit(in.f32());
        return new ClientFrame.MapInput(handle, kind, u, v, in.varInt());
      }
      case C2S_SCREEN_CLICK: {
        int screenId = in.varInt();
        int slot = in.varInt();
        return new ClientFrame.ScreenClick(screenId, slot, ordinal(ScreenClickKind.values(), in.u8(), "screen click"));
      }
      case C2S_SCREEN_CLOSED:
        return new ClientFrame.ScreenClosed(in.varInt());
      case C2S_SCREEN_INPUT: {
        int screenId = in.varInt();
        int slot = in.varInt();
        return new ClientFrame.ScreenInput(screenId, slot, in.string(ID));
      }
      case C2S_MAP_CREATE: {
        String renderer = in.string(ID);
        int gridW = grid(in.varInt());
        int gridH = grid(in.varInt());
        return new ClientFrame.MapCreate(renderer, gridW, gridH, in.bool());
      }
      default:
        throw new IllegalArgumentException("unknown client frame type " + type);
    }
  }

  private static ServerFrame readServer(FrameReader in) {
    int type = in.u8();
    switch (type) {
      case S2C_OFFER:
        return new ServerFrame.Offer(in.varInt(), in.varInt());
      case S2C_ACCEPT: {
        int version = in.varInt();
        int mask = in.varInt();
        String serverName = in.string(TEXT);
        String platform = in.string(ID);
        String ownerNoun = in.string(ID);
        String reactVersion = in.string(ID);
        return new ServerFrame.Accept(version, mask, serverName, platform, ownerNoun, reactVersion, ClientRole.byCode(in.u8()));
      }
      case S2C_CATALOG: {
        int revision = in.varInt();
        int count = in.count(FrameLimits.MAX_CATALOG);
        List<ServerFrame.CatalogEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
          entries.add(new ServerFrame.CatalogEntry(in.varInt(), in.string(ID), in.string(TEXT), in.string(ID), in.u8()));
        }
        return new ServerFrame.Catalog(revision, entries);
      }
      case S2C_MONITOR: {
        int count = in.count(FrameLimits.MAX_MONITOR_GROUPS);
        List<ServerFrame.MonitorGroup> groups = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
          String name = in.string(TEXT);
          String color = in.string(ID);
          int samplers = in.count(FrameLimits.MAX_GROUP_SAMPLERS);
          List<Integer> indexes = new ArrayList<>(samplers);
          for (int sampler = 0; sampler < samplers; sampler++) {
            indexes.add(in.varInt());
          }
          groups.add(new ServerFrame.MonitorGroup(name, color, indexes));
        }
        return new ServerFrame.Monitor(groups);
      }
      case S2C_HUD: {
        int seq = in.varInt();
        long capturedAt = in.i64();
        int flags = in.u8();
        int count = in.count(FrameLimits.MAX_HUD_ENTRIES);
        List<ServerFrame.HudEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
          entries.add(new ServerFrame.HudEntry(in.varInt(), in.f32(), in.string(ID), in.string(ID), in.bool()));
        }
        return new ServerFrame.Hud(seq, capturedAt, flags, entries);
      }
      case S2C_RESPONSE: {
        int id = in.varInt();
        int status = in.varInt();
        BodyEncoding encoding = ordinal(BodyEncoding.values(), in.u8(), "encoding");
        return new ServerFrame.Response(id, status, encoding, in.bytes(FrameLimits.MAX_S2C_FRAME_BYTES));
      }
      case S2C_REVISIONS:
        return new ServerFrame.Revisions(in.bytes(FrameLimits.MAX_S2C_FRAME_BYTES));
      case S2C_EVENT: {
        EventKind kind = ordinal(EventKind.values(), in.u8(), "event");
        return new ServerFrame.Event(kind, in.bytes(FrameLimits.MAX_S2C_FRAME_BYTES));
      }
      case S2C_RESET:
        return new ServerFrame.Reset(in.string(TEXT));
      case S2C_MAP_LISTING:
        return new ServerFrame.MapListing(in.bytes(FrameLimits.MAX_S2C_FRAME_BYTES));
      case S2C_MAP_FRAME: {
        int handle = in.varInt();
        int x = in.varInt();
        int y = in.varInt();
        int w = in.varInt();
        int h = in.varInt();
        BodyEncoding encoding = ordinal(BodyEncoding.values(), in.u8(), "encoding");
        byte[] indices = in.bytes(FrameLimits.MAX_S2C_FRAME_BYTES);
        mapRect(x, y, w, h, encoding, indices.length);
        return new ServerFrame.MapFrame(handle, x, y, w, h, encoding, indices);
      }
      case S2C_MAP_CLOSED:
        return new ServerFrame.MapClosed(in.varInt(), in.string(TEXT));
      case S2C_MAP_DATA:
        return new ServerFrame.MapData(in.varInt(), readProjection(in));
      case S2C_SCREEN: {
        int screenId = in.varInt();
        ScreenKind kind = ordinal(ScreenKind.values(), in.u8(), "screen kind");
        return new ServerFrame.Screen(screenId, kind, in.bytes(FrameLimits.MAX_S2C_FRAME_BYTES));
      }
      default:
        throw new IllegalArgumentException("unknown server frame type " + type);
    }
  }

  private static void writeProjection(FrameWriter out, MapProjection projection) {
    out.string(projection.title(), MapProjection.MAX_LABEL_BYTES);
    if (projection instanceof MapProjection.Trend trend) {
      out.u8(0);
      out.string(trend.value(), MapProjection.MAX_LABEL_BYTES);
      out.string(trend.low(), MapProjection.MAX_LABEL_BYTES);
      out.string(trend.high(), MapProjection.MAX_LABEL_BYTES);
      out.varInt(trend.samples().size());
      for (float sample : trend.samples()) {
        out.f32(sample);
      }
    } else if (projection instanceof MapProjection.Bars bars) {
      out.u8(1);
      out.string(bars.status(), MapProjection.MAX_LABEL_BYTES);
      out.varInt(bars.rows().size());
      for (MapProjection.Bar row : bars.rows()) {
        out.string(row.label(), MapProjection.MAX_LABEL_BYTES);
        out.string(row.value(), MapProjection.MAX_LABEL_BYTES);
        out.f32(row.fraction());
      }
    }
  }

  private static MapProjection readProjection(FrameReader in) {
    String title = in.string(MapProjection.MAX_LABEL_BYTES);
    return switch (in.u8()) {
      case 0 -> {
        String value = in.string(MapProjection.MAX_LABEL_BYTES);
        String low = in.string(MapProjection.MAX_LABEL_BYTES);
        String high = in.string(MapProjection.MAX_LABEL_BYTES);
        int size = in.count(MapProjection.MAX_POINTS);
        List<Float> samples = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
          samples.add(in.f32());
        }
        yield new MapProjection.Trend(title, value, low, high, samples);
      }
      case 1 -> {
        String status = in.string(MapProjection.MAX_LABEL_BYTES);
        int size = in.count(MapProjection.MAX_BARS);
        List<MapProjection.Bar> rows = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
          rows.add(new MapProjection.Bar(in.string(MapProjection.MAX_LABEL_BYTES), in.string(MapProjection.MAX_LABEL_BYTES), in.f32()));
        }
        yield new MapProjection.Bars(title, status, rows);
      }
      default -> throw new IllegalArgumentException("Unknown map projection");
    };
  }

  private static byte[] finish(FrameWriter out, int maxBytes) throws ClientProtocolException {
    if (out.size() > maxBytes) {
      throw new ClientProtocolException("frame of " + out.size() + " bytes exceeds " + maxBytes);
    }
    return out.toByteArray();
  }

  private static void require(byte[] data, int maxBytes) throws ClientProtocolException {
    if (data == null || data.length == 0) {
      throw new ClientProtocolException("empty frame");
    }
    if (data.length > maxBytes) {
      throw new ClientProtocolException("frame of " + data.length + " bytes exceeds " + maxBytes);
    }
  }

  private static void bound(int count, int max, String what) {
    if (count > max) {
      throw new IllegalArgumentException(count + " " + what + " exceed " + max);
    }
  }

  private static void apiPath(String path) {
    if (!path.startsWith(FrameLimits.API_PREFIX)) {
      throw new IllegalArgumentException("path outside " + FrameLimits.API_PREFIX);
    }
  }

  private static int grid(int tiles) {
    if (tiles < 1 || tiles > FrameLimits.MAX_MAP_GRID) {
      throw new IllegalArgumentException("map grid " + tiles + " outside 1.." + FrameLimits.MAX_MAP_GRID);
    }
    return tiles;
  }

  private static float unit(float value) {
    if (!(value >= 0.0F && value <= 1.0F)) {
      throw new IllegalArgumentException("coordinate " + value + " outside 0..1");
    }
    return value;
  }

  private static void mapRect(int x, int y, int w, int h, BodyEncoding encoding, int length) {
    int max = FrameLimits.MAX_MAP_PIXELS;
    if (w < 1 || h < 1 || x > max - w || y > max - h) {
      throw new IllegalArgumentException("map rectangle " + x + "," + y + " " + w + "x" + h + " outside " + max + "x" + max);
    }
    if (encoding == BodyEncoding.RAW && length != w * h) {
      throw new IllegalArgumentException("map rectangle needs " + (w * h) + " indices, got " + length);
    }
  }

  private static <E extends Enum<E>> E ordinal(E[] values, int ordinal, String what) {
    if (ordinal >= values.length) {
      throw new IllegalArgumentException("unknown " + what + " " + ordinal);
    }
    return values[ordinal];
  }
}
