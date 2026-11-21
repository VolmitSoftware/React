package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.List;
import java.util.function.IntConsumer;

/** A row of tabs along the top edge; one is selected. */
public final class Tabs extends Component {
  private final List<String> labels;
  private final List<Glyph> glyphs;
  private IntConsumer onSelect = (int index) -> {
  };
  private int selected;

  public Tabs(List<String> labels, List<Glyph> glyphs) {
    this.labels = List.copyOf(labels);
    this.glyphs = List.copyOf(glyphs);
  }

  public int selected() {
    return selected;
  }

  public void select(int index) {
    selected = Math.max(0, Math.min(labels.size() - 1, index));
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
