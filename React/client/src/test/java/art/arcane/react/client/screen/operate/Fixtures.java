package art.arcane.react.client.screen.operate;

import art.arcane.react.client.protocol.RequestMethod;

/** Wires every captured payload from the Paper 26.3 burner into a {@link FakeOperateApi}. */
final class Fixtures {
  static final String TREE = "/api/v1/profiler/tree?minPercent=0.5&maxDepth=64";
  static final String HOT = "/api/v1/profiler/hot?limit=50";
  static final String PROFILE_SNAPSHOT = "mwqlxlx9-17aca4";
  static final String HEATMAP_SNAPSHOT = "mwqlxlyk-5e8713";
  static final String TWEAK = "item-despawn-accelerator";
  static final String FEATURE = "minecart-tether";

  private Fixtures() {
  }

  static FakeOperateApi server() {
    return new FakeOperateApi()
        .get("/api/v1/profiler", "profiler-state-idle.json")
        .get("/api/v1/profiler/owners", "profiler-owners.json")
        .get(HOT, "profiler-hot.json")
        .get(HOT + "&owner=React", "profiler-hot-owner.json")
        .get(TREE, "profiler-tree.json")
        .get("/api/v1/profiler/threads", "profiler-threads.json")
        .get(TREE + "&owner=React", "profiler-tree-owner.json")
        .get("/api/v1/snapshots", "snapshots-list.json")
        .get("/api/v1/snapshots/" + PROFILE_SNAPSHOT, "snapshot-profile.json")
        .get("/api/v1/snapshots/" + HEATMAP_SNAPSHOT, "snapshot-heatmap.json")
        .get("/api/v1/heatmaps", "heatmaps.json")
        .get("/api/v1/features", "features.json")
        .get("/api/v1/tweaks", "tweaks.json")
        .get("/api/v1/actions", "actions.json")
        .get("/api/v1/config", "config.json")
        .send(RequestMethod.POST, "/api/v1/profiler", 200, "profiler-start.json")
        .send(RequestMethod.POST, "/api/v1/snapshots", 200, "snapshot-create-profile.json")
        .send(RequestMethod.DELETE, "/api/v1/snapshots/" + HEATMAP_SNAPSHOT, 200, "snapshot-delete.json")
        .send(RequestMethod.PUT, "/api/v1/features/" + FEATURE, 200, "feature-toggle.json")
        .send(RequestMethod.PUT, "/api/v1/tweaks/" + TWEAK, 200, "tweak-config.json")
        .send(RequestMethod.PUT, "/api/v1/tweaks/" + TWEAK + "/config", 200, "tweak-config.json")
        .send(RequestMethod.POST, "/api/v1/actions/capture-profile/execute", 202, "action-execute.json")
        .send(RequestMethod.PUT, "/api/v1/config", 200, "config-put.json")
        .send(RequestMethod.POST, "/api/v1/config/preset/balanced", 200, "config.json");
  }
}
