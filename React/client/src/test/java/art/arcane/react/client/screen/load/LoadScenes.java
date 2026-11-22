package art.arcane.react.client.screen.load;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.testing.Scene;
import art.arcane.react.client.testing.SceneSet;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.HeatGrid;

import java.util.ArrayList;
import java.util.List;

/** LOAD's dimensions for the layout parity check: their panes and controls over captured data, wide and compact. */
public final class LoadScenes implements SceneSet {
  @Override
  public List<Scene> scenes() {
    List<Scene> scenes = new ArrayList<>();
    for (String route : List.of("load/owner", "load/world", "load/chunk", "load/chunk?capture=mhq3k2a1-4f2a9c")) {
      scenes.add(new Scene(route + " wide", 640, 360, () -> parts(route, LoadFixture.FRAME_W)));
      scenes.add(new Scene(route + " regular", 480, 270, () -> parts(route, 456)));
      scenes.add(new Scene(route + " compact", 320, 180, () -> parts(route, 296)));
    }
    return scenes;
  }

  /** The laid-out parts; the heat grid stands in as its bounds so the check holds no surface past the scene. */
  private static List<Component> parts(String route, int frameW) {
    LoadFixture load = new LoadFixture("neoforge", ClientRole.ADMIN);
    load.layout(frameW);
    load.open(route);
    List<Component> parts = new ArrayList<>();
    for (Component part : ((PaneDimension) load.place.current()).parts()) {
      parts.add(part instanceof HeatGrid ? new Bounds(part) : part);
    }
    load.close();
    return parts;
  }

  /** A component that is only a rectangle. */
  private static final class Bounds extends Component {
    private Bounds(Component source) {
      bounds(source.x(), source.y(), source.w(), source.h());
    }

    @Override
    public void render(UiDraw draw, RenderContext context) {
    }
  }
}
