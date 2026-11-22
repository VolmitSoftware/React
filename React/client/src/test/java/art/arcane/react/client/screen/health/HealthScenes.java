package art.arcane.react.client.screen.health;

import art.arcane.react.client.testing.Scene;
import art.arcane.react.client.testing.SceneSet;
import art.arcane.react.client.ui.kit.Component;

import java.util.List;

/** HEALTH over captured payloads at the wide and compact frame, for the layout parity check. */
public final class HealthScenes implements SceneSet {
  @Override
  public List<Scene> scenes() {
    return List.of(
        new Scene("health-wide", 640, 360, () -> components(640, 360)),
        new Scene("health-compact", 320, 180, () -> components(320, 180)));
  }

  /** The laid-out components; the place is disposed so its traces give their surfaces back. */
  private static List<Component> components(int width, int height) {
    HealthFixture fixture = new HealthFixture("paper", null, width, height).settle();
    List<Component> components = fixture.place.components();
    fixture.place.dispose();
    return components;
  }
}
