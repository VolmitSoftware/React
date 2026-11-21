package art.arcane.react.client.data;

/** A fixed-capacity ring of samples, oldest first. {@link #revision()} moves on every push. */
public final class FloatRing {
  private final float[] values;
  private int start;
  private int size;
  private long revision;

  public FloatRing(int capacity) {
    if (capacity < 1) {
      throw new IllegalArgumentException("capacity " + capacity);
    }
    values = new float[capacity];
  }

  public int capacity() {
    return values.length;
  }

  public int size() {
    return size;
  }

  public boolean isEmpty() {
    return size == 0;
  }

  public long revision() {
    return revision;
  }

  public void push(float value) {
    if (size < values.length) {
      values[(start + size) % values.length] = value;
      size++;
    } else {
      values[start] = value;
      start = (start + 1) % values.length;
    }
    revision++;
  }

  /** Sample {@code index}, 0 being the oldest held. */
  public float get(int index) {
    if (index < 0 || index >= size) {
      throw new IndexOutOfBoundsException(index);
    }
    return values[(start + index) % values.length];
  }

  /** The newest sample, or NaN when empty. */
  public float latest() {
    return size == 0 ? Float.NaN : get(size - 1);
  }

  public float min() {
    float min = Float.NaN;
    for (int index = 0; index < size; index++) {
      float value = get(index);
      if (!(value >= min)) {
        min = value;
      }
    }
    return min;
  }

  public float max() {
    float max = Float.NaN;
    for (int index = 0; index < size; index++) {
      float value = get(index);
      if (!(value <= max)) {
        max = value;
      }
    }
    return max;
  }

  public void clear() {
    start = 0;
    size = 0;
    revision++;
  }
}
