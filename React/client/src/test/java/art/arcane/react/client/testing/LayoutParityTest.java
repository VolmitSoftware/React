package art.arcane.react.client.testing;

import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.kit.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Renders every registered scene in the three skins and fails when any component's bounds differ between them. */
class LayoutParityTest {
  @BeforeEach
  void english() {
    English.install();
    Motion.clock(() -> 1_000_000L);
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  @Test
  void everySceneHasTheSameBoundsInEverySkin() {
    List<Scene> scenes = Scenes.all();
    assertFalse(scenes.isEmpty());
    for (Scene scene : scenes) {
      List<String> reference = null;
      for (Style style : Style.values()) {
        List<String> bounds = bounds(scene, style);
        if (reference == null) {
          reference = bounds;
        } else {
          assertEquals(reference, bounds, scene.name() + " in " + style.id());
        }
      }
    }
  }

  private static List<String> bounds(Scene scene, Style style) {
    Tokens.look(new ClientLook(Theme.MONO, style));
    SoftwareDraw draw = new SoftwareDraw(scene.width(), scene.height(), 1.0);
    try {
      List<Component> components = scene.build().get();
      RenderContext context = new RenderContext().set(-1, -1, Motion.now());
      for (int pass = 0; pass < 2; pass++) {
        for (Component component : components) {
          component.render(draw, context);
        }
      }
      List<String> bounds = new ArrayList<>();
      for (Component component : components) {
        bounds.add(component.getClass().getSimpleName() + " " + component.x() + "," + component.y() + " "
            + component.w() + "x" + component.h());
      }
      return bounds;
    } finally {
      draw.dispose();
    }
  }
}
