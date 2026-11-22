package art.arcane.react.client.screen.controls;

import art.arcane.react.api.web.ActionTicketRegistry;
import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.api.web.dto.ConfigSectionDto;
import art.arcane.react.api.web.dto.ControlItemDto;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Response bodies of the endpoints CONTROLS reads; most wrap their payload in {@code data}. */
public final class ControlBodies {
  public static final String FEATURES = "/api/v1/features";
  public static final String TWEAKS = "/api/v1/tweaks";
  public static final String ACTIONS = "/api/v1/actions";
  public static final String CONFIG = "/api/v1/config";

  private ControlBodies() {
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
    public boolean finished() {
      return ActionTicketRegistry.State.DONE.wire().equals(state) || failed();
    }

    public boolean failed() {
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
