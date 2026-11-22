package art.arcane.react.client.testing;

import java.util.List;

/**
 * A lane's scenes for the layout parity check. Name the class {@code <Something>Scenes}, give it a public no-argument
 * constructor and put it anywhere in the client test tree; {@link Scenes} finds it.
 */
public interface SceneSet {
  List<Scene> scenes();
}
