package art.arcane.react.client.screen.health;

import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.Readable;
import art.arcane.react.client.ui.Tokens;

import java.util.Locale;

/**
 * One row of the chart stack: a sampler's series, its trace, its scale and the reading it prints. Text is rebuilt
 * only when the value or the scrubbed sample changes, never per frame.
 */
final class ChartRow {
  private static final String[] BYTE_UNITS = {"B", "KB", "MB", "GB", "TB"};
  final String id;
  final boolean focal;
  final Series series = new Series();
  final Trace trace = new Trace();
  String label = "";
  String caption = "";
  boolean pinned;
  String catalogUnit = "";
  String suffix = "";
  float low;
  float high = 1.0F;
  float budget = Float.NaN;
  String value = Tokens.MISSING;
  String unit = "";
  int status;
  private float shownValue = Float.NaN;
  private float shownSecond = Float.NaN;
  private int cursorIndex = Integer.MIN_VALUE;
  private long cursorRevision = Long.MIN_VALUE;
  String cursorValue = Tokens.MISSING;
  String cursorUnit = "";
  private long scaledRevision = Long.MIN_VALUE;
  private float scaledBudget = Float.NaN;
  private float scaledTop = Float.NaN;

  ChartRow(String id, boolean focal) {
    this.id = id;
    this.focal = focal;
  }

  /** Names the row from the catalog; called when the catalog or the language changes. */
  void name(String serverName, String catalog, String liveSuffix) {
    label = Readable.label(id, serverName);
    caption = label.toUpperCase(Locale.ROOT);
    catalogUnit = catalog == null ? "" : catalog;
    suffix = liveSuffix == null ? "" : liveSuffix;
    shownValue = Float.NaN;
    cursorIndex = Integer.MIN_VALUE;
  }

  /** True when values are byte counts the row prints in binary units. */
  boolean bytes() {
    if (catalogUnit.startsWith("bytes")) {
      return true;
    }
    if (!catalogUnit.isEmpty()) {
      return false;
    }
    String shown = suffix.trim();
    for (String unitName : BYTE_UNITS) {
      if (unitName.equals(shown)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Sets the printed reading to {@code reading}, and for a pair (heap used against its limit) {@code second}; a NaN
   * reading prints {@code --}. Does nothing when both are unchanged.
   */
  void reading(float reading, float second) {
    if (same(reading, shownValue) && same(second, shownSecond) && !value.isEmpty()) {
      return;
    }
    shownValue = reading;
    shownSecond = second;
    if (Float.isNaN(reading)) {
      value = Tokens.MISSING;
      unit = "";
      return;
    }
    if (bytes()) {
      double divisor = divisor(Float.isNaN(second) ? reading : second);
      String text = Format.number(reading / divisor);
      value = Float.isNaN(second) ? text : text + " / " + Format.number(second / divisor);
      unit = BYTE_UNITS[exponent(Float.isNaN(second) ? reading : second)];
      return;
    }
    value = Readable.value(id, reading);
    unit = Readable.unit(id, suffix, catalogUnit);
  }

  /** The reading of sample {@code index} for the scrub cursor, rebuilt only when the sample or series moved. */
  void cursor(int index) {
    if (index == cursorIndex && series.revision() == cursorRevision) {
      return;
    }
    cursorIndex = index;
    cursorRevision = series.revision();
    float sample = index < 0 ? Float.NaN : series.get(index);
    if (Float.isNaN(sample)) {
      cursorValue = Tokens.MISSING;
      cursorUnit = "";
      return;
    }
    if (bytes()) {
      cursorValue = Format.number(sample / divisor(sample));
      cursorUnit = BYTE_UNITS[exponent(sample)];
      return;
    }
    cursorValue = Readable.value(id, sample);
    cursorUnit = Readable.unit(id, suffix, catalogUnit);
  }

  /** {@code reading} in this row's units, for inspector facts. */
  String format(float reading) {
    if (Float.isNaN(reading)) {
      return Tokens.MISSING;
    }
    if (bytes()) {
      return Format.number(reading / divisor(reading)) + " " + BYTE_UNITS[exponent(reading)];
    }
    String shown = Readable.unit(id, suffix, catalogUnit);
    return HealthPlace.measure(Readable.value(id, reading), shown);
  }

  /**
   * Fits the scale to the series when it moved: the focal tick trace from 0 to its budget (or above when it runs
   * over), a fixed top when {@code fixedTop} is a number, else the data range with a zero floor for positive data.
   */
  void scale(float fixedTop) {
    if (series.revision() == scaledRevision && same(budget, scaledBudget) && same(fixedTop, scaledTop)) {
      return;
    }
    scaledRevision = series.revision();
    scaledBudget = budget;
    scaledTop = fixedTop;
    float min = series.min();
    float max = series.max();
    if (!Float.isNaN(fixedTop)) {
      low = 0.0F;
      high = Float.isNaN(max) ? fixedTop : Math.max(fixedTop, max);
      return;
    }
    if (focal) {
      low = 0.0F;
      float top = Float.isNaN(budget) ? Tokens.MSPT_BUDGET : budget;
      high = Float.isNaN(max) ? top : Math.max(top, max * 1.1F);
      return;
    }
    if (Float.isNaN(min)) {
      low = 0.0F;
      high = 1.0F;
      return;
    }
    low = min >= 0.0F && min < max * 0.5F ? 0.0F : min;
    high = max > low ? max + (max - low) * 0.1F : low + Math.max(1.0F, Math.abs(low) * 0.1F);
  }

  void close() {
    trace.close();
  }

  private static double divisor(double reading) {
    return Math.pow(1024.0, exponent(reading));
  }

  private static int exponent(double reading) {
    int exponent = 0;
    double magnitude = Math.abs(reading);
    while (magnitude >= 1024.0 && exponent < BYTE_UNITS.length - 1) {
      magnitude /= 1024.0;
      exponent++;
    }
    return exponent;
  }

  private static boolean same(float a, float b) {
    return Float.isNaN(a) ? Float.isNaN(b) : a == b;
  }
}
