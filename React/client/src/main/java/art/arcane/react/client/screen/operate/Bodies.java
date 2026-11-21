package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.ActionTicketRegistry;
import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.api.web.dto.ConfigSectionDto;
import art.arcane.react.api.web.dto.ControlItemDto;
import art.arcane.react.api.web.heatmap.HeatmapDto;
import art.arcane.react.api.web.heatmap.HeatmapSummaryDto;
import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.api.web.profiler.SnapshotStore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Whole response bodies of the endpoints the operate tabs read; most wrap their payload in {@code data}. */
final class Bodies {
  static final String PROFILER = "/api/v1/profiler";
  static final String SNAPSHOTS = "/api/v1/snapshots";
  static final String HEATMAPS = "/api/v1/heatmaps";
  static final String FEATURES = "/api/v1/features";
  static final String TWEAKS = "/api/v1/tweaks";
  static final String ACTIONS = "/api/v1/actions";
  static final String CONFIG = "/api/v1/config";

  private Bodies() {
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
  public record ProfileDocument(ProfileSnapshot data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record ProfileSnapshot(SnapshotStore.Meta meta, ProfileDtos.Profile data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record HeatmapDocument(HeatmapSnapshot data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record HeatmapSnapshot(SnapshotStore.Meta meta, HeatmapDto data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Heatmaps(HeatmapSummaryDto[] data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Controls(ControlItemDto[] data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Control(ControlItemDto data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Actions(ActionDescriptorDto[] data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Ticket(Queued data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Queued(String ticketId, String status) {
  }

  /** {@code /actions/tickets/{id}} answers the view itself, without {@code data}. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record TicketView(String id, String state, String message) {
    boolean finished() {
      return ActionTicketRegistry.State.DONE.wire().equals(state) || failed();
    }

    boolean failed() {
      return ActionTicketRegistry.State.FAILED.wire().equals(state);
    }
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Config(ConfigData data) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record ConfigData(ConfigSectionDto[] sections) {
  }
}
