package art.arcane.react.client.hud;

import art.arcane.react.client.ui.Tokens;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Open incidents from {@code /api/v1/incidents}: the latest record of each incident decides whether it is open, the
 * same rule the summary's open count uses.
 */
public final class AlertBoard {
  public static final int MAX = 3;
  private static final Set<String> OPEN_PHASES = Set.of("STARTED", "ACTION");

  final int[] colors = new int[MAX];
  final String[] titles = new String[MAX];
  final String[] details = new String[MAX];
  int count;
  long revision;

  public boolean active() {
    return count > 0;
  }

  public int count() {
    return count;
  }

  /** The status colour of alert {@code index}. */
  public int color(int index) {
    return colors[index];
  }

  public String title(int index) {
    return titles[index];
  }

  public String detail(int index) {
    return details[index];
  }

  public long revision() {
    return revision;
  }

  /** Reads an {@code IncidentDto}, bare or inside an envelope's {@code data}; records come newest first. */
  public void read(JsonNode answer) {
    JsonNode dto = answer.has("data") ? answer.path("data") : answer;
    Set<String> seen = new HashSet<>();
    Map<String, Integer> slots = new HashMap<>();
    count = 0;
    for (JsonNode record : dto.path("incidents")) {
      String incident = record.path("incidentId").asText("");
      if (incident.isEmpty()) {
        continue;
      }
      int color = color(record.path("severity").asText(""));
      Integer slot = slots.get(incident);
      if (slot != null) {
        colors[slot] = worse(colors[slot], color);
        continue;
      }
      if (!seen.add(incident) || !OPEN_PHASES.contains(record.path("phase").asText("")) || count >= MAX) {
        continue;
      }
      colors[count] = color;
      titles[count] = text(record, "title", record.path("kind").asText(Tokens.MISSING));
      details[count] = text(record, "summary", "");
      slots.put(incident, count);
      count++;
    }
    revision++;
  }

  /** For fixtures. */
  public void set(int[] statusColors, String[] alertTitles, String[] alertDetails) {
    count = Math.min(MAX, alertTitles.length);
    for (int index = 0; index < count; index++) {
      colors[index] = statusColors[index];
      titles[index] = alertTitles[index];
      details[index] = alertDetails[index];
    }
    revision++;
  }

  public void clear() {
    count = 0;
    revision++;
  }

  private static String text(JsonNode record, String field, String fallback) {
    String value = record.path(field).asText("").trim();
    return value.isEmpty() ? fallback : value;
  }

  private static int color(String severity) {
    switch (severity) {
      case "CRITICAL":
        return Tokens.BAD;
      case "WARNING":
        return Tokens.WARN;
      default:
        return 0;
    }
  }

  private static int worse(int a, int b) {
    if (a == Tokens.BAD || b == Tokens.BAD) {
      return Tokens.BAD;
    }
    return a == Tokens.WARN || b == Tokens.WARN ? Tokens.WARN : 0;
  }
}
