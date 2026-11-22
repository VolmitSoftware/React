package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.testing.Scene;
import art.arcane.react.client.testing.SceneSet;
import art.arcane.react.client.ui.kit.Component;

import java.util.List;

/** CONTROLS panes for the layout parity check: their lists and editors keep their bounds in every skin. */
public final class ControlsScenes implements SceneSet {
  @Override
  public List<Scene> scenes() {
    return List.of(
        new Scene("controls-feature", 640, 360, () -> items("controls/features/Entities & Mobs/minecart-tether")),
        new Scene("controls-config", 640, 360, () -> items("controls/server/main/general")),
        new Scene("controls-tweaks-small", 320, 180, () -> items("controls/tweaks")));
  }

  private static List<Component> items(String route) {
    english();
    Harness harness = new Harness(ClientRole.ADMIN, FakeApi.server(), 640, 360).go(route);
    ItemsView view = (ItemsView) harness.place.view();
    return List.of(view.rows(), view.editors());
  }

  private static void english() {
    art.arcane.react.client.testing.English.install();
  }
}
