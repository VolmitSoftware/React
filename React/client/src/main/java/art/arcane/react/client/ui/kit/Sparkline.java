package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** A small line over a ring of samples; re-rasterizes only when the ring's revision moves. */
public final class Sparkline extends Component {
  private FloatRing data;
  private float min = Float.NaN;
  private float max = Float.NaN;
  private int rank;

  public void data(FloatRing ring) {
    data = ring;
  }

  /** A fixed value range; NaN bounds scale to the data. */
  public void range(float low, float high) {
    min = low;
    max = high;
  }

  /** The series rank whose colour the line takes. */
  public void rank(int seriesRank) {
    rank = seriesRank;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
