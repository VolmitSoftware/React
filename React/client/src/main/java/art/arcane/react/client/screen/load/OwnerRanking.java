package art.arcane.react.client.screen.load;

import art.arcane.react.api.web.dto.OwnerCostDto;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ranks owners by cost for one kind of work, or in total. An owner keeps its place until a neighbour below costs
 * clearly more ({@link #HOLD_RATIO} and {@link #HOLD_MS}), so rows do not trade places on every refresh over noise.
 */
final class OwnerRanking {
  static final double HOLD_RATIO = 1.10;
  static final double HOLD_MS = 0.05;

  private OwnerRanking() {
  }

  /** ms per second for {@code kind}, or in total; the smoothed recent value while nothing measures. */
  static double cost(OwnerCostDto.OwnerDto owner, String kind, boolean measuring) {
    if (kind != null) {
      Double value = owner.kinds == null ? null : owner.kinds.get(kind);
      return value == null ? 0.0 : value;
    }
    return measuring ? owner.msPerSecond : owner.recentMsPerSecond;
  }

  /**
   * The owners in rank order. {@code previous} is the last order shown (owner ids, may be empty); owners it does not
   * name join by cost.
   */
  static List<OwnerCostDto.OwnerDto> rank(OwnerCostDto.OwnerDto[] owners, String kind, boolean measuring,
      List<String> previous) {
    List<OwnerCostDto.OwnerDto> order = new ArrayList<>();
    if (owners == null) {
      return order;
    }
    Map<String, OwnerCostDto.OwnerDto> byId = new HashMap<>();
    List<OwnerCostDto.OwnerDto> joining = new ArrayList<>();
    for (OwnerCostDto.OwnerDto owner : owners) {
      if (owner != null && owner.id != null) {
        byId.put(owner.id, owner);
      }
    }
    for (String id : previous) {
      OwnerCostDto.OwnerDto owner = byId.remove(id);
      if (owner != null) {
        order.add(owner);
      }
    }
    for (OwnerCostDto.OwnerDto owner : owners) {
      if (owner != null && owner.id != null && byId.containsKey(owner.id)) {
        joining.add(owner);
      }
    }
    joining.sort((OwnerCostDto.OwnerDto a, OwnerCostDto.OwnerDto b) -> {
      int byCost = Double.compare(cost(b, kind, measuring), cost(a, kind, measuring));
      return byCost != 0 ? byCost : a.id.compareTo(b.id);
    });
    order.addAll(joining);
    if (previous.isEmpty()) {
      return order;
    }
    boolean swapped = true;
    while (swapped) {
      swapped = false;
      for (int index = 0; index + 1 < order.size(); index++) {
        double above = cost(order.get(index), kind, measuring);
        double below = cost(order.get(index + 1), kind, measuring);
        if (below > above * HOLD_RATIO && below - above > HOLD_MS) {
          OwnerCostDto.OwnerDto moved = order.get(index + 1);
          order.set(index + 1, order.get(index));
          order.set(index, moved);
          swapped = true;
        }
      }
    }
    return order;
  }
}
