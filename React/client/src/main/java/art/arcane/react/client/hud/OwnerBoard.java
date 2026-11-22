package art.arcane.react.client.hud;

import art.arcane.react.client.ui.Tokens;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The top owners by cost, preformatted when an {@code /api/v1/owners/cost} answer lands. */
public final class OwnerBoard {
  public static final int MAX = 12;

  final String[] ids = new String[MAX];
  final String[] names = new String[MAX];
  final String[] values = new String[MAX];
  final float[] shares = new float[MAX];
  int count;
  String total = Tokens.MISSING;
  long revision;

  public int count() {
    return count;
  }

  public String id(int index) {
    return ids[index];
  }

  public String name(int index) {
    return names[index];
  }

  /** ms per second, formatted. */
  public String value(int index) {
    return values[index];
  }

  /** Fraction of the total, 0..1. */
  public float share(int index) {
    return shares[index];
  }

  public String total() {
    return total;
  }

  public long revision() {
    return revision;
  }

  /** Reads an {@code OwnerCostDto}, bare or inside an envelope's {@code data}. */
  public void read(JsonNode answer) {
    JsonNode dto = answer.has("data") ? answer.path("data") : answer;
    boolean measuring = dto.path("measuring").asBoolean(true);
    List<JsonNode> owners = new ArrayList<>();
    for (JsonNode owner : dto.path("owners")) {
      owners.add(owner);
    }
    owners.sort((JsonNode a, JsonNode b) -> Double.compare(cost(b, measuring), cost(a, measuring)));
    double sum = 0.0;
    for (JsonNode owner : owners) {
      sum += cost(owner, measuring);
    }
    count = Math.min(MAX, owners.size());
    for (int index = 0; index < count; index++) {
      JsonNode owner = owners.get(index);
      ids[index] = owner.path("id").asText("");
      names[index] = owner.path("name").asText(ids[index]);
      double cost = cost(owner, measuring);
      values[index] = format(cost);
      shares[index] = sum > 0.0 ? (float) (cost / sum) : 0.0F;
    }
    double reported = measuring ? dto.path("totalMsPerSecond").asDouble(sum) : sum;
    total = owners.isEmpty() ? Tokens.MISSING : format(reported);
    revision++;
  }

  public void clear() {
    count = 0;
    total = Tokens.MISSING;
    revision++;
  }

  /** For fixtures: the board as given, already ranked. */
  public void set(String[] ownerIds, String[] ownerNames, double[] msPerSecond) {
    double sum = 0.0;
    for (double cost : msPerSecond) {
      sum += cost;
    }
    count = Math.min(MAX, ownerIds.length);
    for (int index = 0; index < count; index++) {
      ids[index] = ownerIds[index];
      names[index] = ownerNames[index];
      values[index] = format(msPerSecond[index]);
      shares[index] = sum > 0.0 ? (float) (msPerSecond[index] / sum) : 0.0F;
    }
    total = format(sum);
    revision++;
  }

  private static double cost(JsonNode owner, boolean measuring) {
    return measuring ? owner.path("msPerSecond").asDouble(0.0) : owner.path("recentMsPerSecond").asDouble(0.0);
  }

  private static String format(double msPerSecond) {
    return String.format(Locale.ROOT, "%.1f", msPerSecond);
  }
}
