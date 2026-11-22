package art.arcane.react.client.hud;

import art.arcane.react.client.testing.Scene;
import art.arcane.react.client.testing.SceneSet;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.kit.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Every preset in HUD edit with a widget selected, at the reference screen and at GUI scale 4 on 1280x720: each
 * widget's rectangle, the dock and the inspector strip must not move between skins.
 */
public final class HudScenes implements SceneSet {
  private static final int[][] SCREENS = {{640, 360}, {320, 180}};
  private static final String[] SELECTED = {"monitor-1", "graph-1", "gauge-1"};

  @Override
  public List<Scene> scenes() {
    List<Scene> scenes = new ArrayList<>();
    for (int preset = 0; preset < HudPresets.NAMES.size(); preset++) {
      String name = HudPresets.NAMES.get(preset);
      String selected = SELECTED[preset];
      for (int[] screen : SCREENS) {
        scenes.add(new Scene("hud-edit-" + name + "-" + screen[0], screen[0], screen[1],
            () -> build(name, selected, screen[0], screen[1])));
      }
    }
    return scenes;
  }

  private static List<Component> build(String preset, String selected, int width, int height) {
    ClientLook look = Tokens.current();
    Path directory;
    try {
      directory = Files.createTempDirectory("hud-scenes");
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    HudRenderer renderer = new HudRenderer(FixtureHudData.sequence(), new HudStore(directory, (String message) -> {
    }));
    renderer.install();
    Tokens.look(look);
    renderer.apply(renderer.config().withActive(preset));
    SoftwareDraw draw = new SoftwareDraw(width, height, 1.0);
    try {
      HudEditScreen edit = new HudEditScreen(renderer);
      edit.init(width, height);
      edit.select(selected);
      edit.render(draw, -1, -1, 1_000_000L);
      edit.render(draw, -1, -1, 1_000_000L);
      List<Component> components = new ArrayList<>();
      for (int index = 0; index < renderer.count(); index++) {
        HudRect rect = renderer.rect(index);
        components.add(new Box(renderer.spec(index).key(), rect));
      }
      components.addAll(edit.chrome());
      edit.closed();
      return components;
    } finally {
      draw.dispose();
      renderer.close();
    }
  }

  /** A widget's placed rectangle, standing in as a component so its bounds join the parity check. */
  private static final class Box extends Component {
    private final String key;

    Box(String key, HudRect rect) {
      this.key = key;
      bounds(rect.x, rect.y, rect.w, rect.h);
    }

    @Override
    public void render(UiDraw draw, RenderContext context) {
    }

    @Override
    public String toString() {
      return key;
    }
  }
}
