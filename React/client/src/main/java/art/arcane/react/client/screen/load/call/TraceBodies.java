package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.api.web.profiler.SnapshotStore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Whole response bodies of the profiler and snapshot routes; each wraps its payload in {@code data}. */
final class TraceBodies {
  static final String PROFILER = "/api/v1/profiler";
  static final String OWNERS = PROFILER + "/owners";
  static final String THREADS = PROFILER + "/threads";
  static final String SNAPSHOTS = "/api/v1/snapshots";
  static final String PROFILES = SNAPSHOTS + "?kind=" + SnapshotStore.PROFILE;

  private TraceBodies() {
  }

  static String snapshot(String id) {
    return SNAPSHOTS + "/" + id;
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record State(ProfileDtos.State data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Owners(ProfileDtos.Owners data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Hot(ProfileDtos.Hot data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Tree(ProfileDtos.Tree data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Threads(ProfileDtos.Threads data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Meta(SnapshotStore.Meta data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Listing(SnapshotStore.Listing data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Document(Capture data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Capture(SnapshotStore.Meta meta, ProfileDtos.Profile data) {
  }
}
