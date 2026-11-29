package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.data.Readable;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.EventKind;
import art.arcane.react.client.protocol.ServerFrame;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** {@link HudData} over the session's {@link HudFeed}, the API tunnel and pushed events. Client thread only. */
final class LiveHudData implements HudData {
  private static final String OWNERS_PATH = "/api/v1/owners/cost?limit=" + OwnerBoard.MAX;
  private static final String INCIDENTS_PATH = "/api/v1/incidents?limit=50";
  private static final String CATALOG_PATH = "/api/v1/metrics/catalog";
  private static final long OWNERS_MAX_AGE_MS = 5_000L;
  private static final long INCIDENTS_MAX_AGE_MS = 10_000L;
  private static final long CATALOG_MAX_AGE_MS = 60_000L;
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final HudFeed feed;
  private final OwnerBoard owners = new OwnerBoard();
  private final AlertBoard alerts = new AlertBoard();
  private final Map<String, String> catalogNames = new HashMap<>();
  private final Map<String, String> labels = new HashMap<>();
  private final Map<String, String> compactLabels = new HashMap<>();
  private final Map<String, String[]> units = new HashMap<>();
  private final List<MapChoice> maps = new ArrayList<>();
  private long labelsRevision;
  private ApiHandle<JsonNode> ownersHandle;
  private ApiHandle<JsonNode> incidentsHandle;
  private ApiHandle<JsonNode> catalogHandle;
  private JsonNode ownersRead;
  private JsonNode incidentsRead;
  private JsonNode catalogRead;

  LiveHudData(HudFeed feed) {
    this.feed = feed;
  }

  void install() {
    ReactClient.listen(ServerFrame.Catalog.class, this::catalog);
    ReactClient.listen(ServerFrame.Event.class, this::event);
    ReactClient.listen(ServerFrame.MapListing.class, this::mapListing);
    ReactClient.onSession((ClientSession session) -> {
      if (session.state() != ClientSession.State.READY) {
        owners.clear();
        alerts.clear();
        maps.clear();
        ownersHandle = null;
        incidentsHandle = null;
        catalogHandle = null;
      }
    });
  }

  /** Polls the API answers the visible widgets need. */
  void tick(boolean wantOwners, boolean wantAlerts) {
    if (!ReactClient.session().has(ClientCapabilities.API)) {
      return;
    }
    if (wantOwners) {
      if (ownersHandle == null) {
        ownersHandle = ReactClient.api().get(OWNERS_PATH, JsonNode.class, OWNERS_MAX_AGE_MS);
      }
      JsonNode value = ownersHandle.value();
      if (value != null && value != ownersRead) {
        ownersRead = value;
        owners.read(value);
      }
    }
    if (wantAlerts) {
      if (incidentsHandle == null) {
        incidentsHandle = ReactClient.api().get(INCIDENTS_PATH, JsonNode.class, INCIDENTS_MAX_AGE_MS);
      }
      JsonNode value = incidentsHandle.value();
      if (value != null && value != incidentsRead) {
        incidentsRead = value;
        alerts.read(value);
      }
    }
    if (catalogHandle != null) {
      JsonNode value = catalogHandle.value();
      if (value != null && value != catalogRead) {
        catalogRead = value;
        readCatalog(value);
      }
    }
  }

  /** Asks for the full sampler catalog, for labels, and the map listing, for map names. */
  void wantPickers() {
    if (ReactClient.session().has(ClientCapabilities.API) && catalogHandle == null) {
      catalogHandle = ReactClient.api().get(CATALOG_PATH, JsonNode.class, CATALOG_MAX_AGE_MS);
    }
    if (ReactClient.session().has(ClientCapabilities.MAPS) && maps.isEmpty()) {
      ReactClient.send(new ClientFrame.MapList());
    }
  }

  @Override
  public boolean live() {
    return ReactClient.session().has(ClientCapabilities.HUD);
  }

  @Override
  public HudFeed.Sample sample(String samplerId) {
    return feed.value(samplerId);
  }

  @Override
  public FloatRing history(String samplerId) {
    return feed.history(samplerId);
  }

  @Override
  public List<HudFeed.Group> groups() {
    return feed.monitorGroups();
  }

  @Override
  public String label(String samplerId) {
    String label = labels.get(samplerId);
    if (label == null) {
      label = shortLabel(samplerId, catalogNames.get(samplerId));
      labels.put(samplerId, label);
    }
    return label;
  }

  @Override
  public String compactLabel(String samplerId) {
    String compact = compactLabels.get(samplerId);
    if (compact == null) {
      String key = "react.client.metric.short." + samplerId;
      String named = Lang.get(key);
      compact = named == null || named.equals(key) ? label(samplerId) : named.toUpperCase(Locale.ROOT);
      compactLabels.put(samplerId, compact);
    }
    return compact;
  }

  /** Cleans the suffix only when it changes, so a steady sample costs one map lookup and no allocation. */
  @Override
  public String unit(String samplerId) {
    HudFeed.Sample sample = feed.value(samplerId);
    String suffix = sample.suffix == null ? "" : sample.suffix;
    String[] cached = units.get(samplerId);
    if (cached == null) {
      cached = new String[] {null, ""};
      units.put(samplerId, cached);
    }
    if (!suffix.equals(cached[0])) {
      cached[0] = suffix;
      cached[1] = Readable.unit(samplerId, suffix, null);
    }
    return cached[1];
  }

  @Override
  public long labelsRevision() {
    return labelsRevision;
  }

  @Override
  public String serverName() {
    return ReactClient.session().serverName();
  }

  @Override
  public String ownerNoun() {
    return ReactClient.session().ownerNoun();
  }

  @Override
  public OwnerBoard owners() {
    return owners;
  }

  @Override
  public AlertBoard alerts() {
    return alerts;
  }

  @Override
  public List<MapChoice> maps() {
    return maps;
  }

  /** The readable label, upper-cased: the names lang entry, else the catalog name cleaned, else the id cleaned. */
  static String shortLabel(String samplerId, String catalogName) {
    return Readable.label(samplerId, catalogName).toUpperCase(Locale.ROOT);
  }

  private void catalog(ServerFrame.Catalog catalog) {
    for (ServerFrame.CatalogEntry entry : catalog.entries()) {
      catalogNames.put(entry.id(), entry.name());
    }
    relabel();
  }

  private void readCatalog(JsonNode answer) {
    JsonNode list = answer.has("data") ? answer.path("data") : answer;
    for (JsonNode descriptor : list) {
      String id = descriptor.path("id").asText("");
      if (!id.isEmpty()) {
        catalogNames.put(id, descriptor.path("name").asText(id));
      }
    }
    relabel();
  }

  private void relabel() {
    labels.clear();
    compactLabels.clear();
    labelsRevision++;
  }

  private void event(ServerFrame.Event event) {
    if ((event.kind() == EventKind.INCIDENT_OPEN || event.kind() == EventKind.INCIDENT_CLOSE)
        && incidentsHandle != null) {
      incidentsHandle.invalidate();
    }
  }

  private void mapListing(ServerFrame.MapListing listing) {
    try {
      JsonNode root = MAPPER.readTree(listing.json());
      maps.clear();
      for (JsonNode entry : root) {
        String id = entry.path("id").asText("");
        if (!id.isEmpty()) {
          maps.add(new MapChoice(id, entry.path("name").asText(id), Math.max(1, entry.path("gridW").asInt(1)),
              Math.max(1, entry.path("gridH").asInt(1))));
        }
      }
    } catch (IOException exception) {
      ReactClient.platform().warn("Unreadable map listing: " + exception.getMessage());
    }
  }
}
