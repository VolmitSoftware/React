package art.arcane.react.client.maps;

/** A renderer chosen for a HUD map widget, with the wall size it shows at. */
public record MapPick(String rendererId, int gridW, int gridH) {
}
