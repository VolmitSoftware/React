package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Tokens;

/**
 * Counts a printed number toward its new value over {@link Tokens#TWEEN_MS}. Only text that is a number, with optional
 * sign, thousands commas, decimals and a trailing suffix, tweens; anything else, or a change of suffix, swaps at once.
 * The counting text is written into a reused buffer, so frames allocate nothing.
 */
final class NumberTween {
  private static final int CAPACITY = 32;
  private final char[] buffer = new char[CAPACITY];
  private String target = "";
  private double from;
  private double to;
  private int decimals;
  private boolean grouped;
  private String suffix = "";
  private boolean numeric;
  private long startedAtMs = Long.MIN_VALUE;
  private int length;

  /** Sets the text to show; returns true when a count started. */
  boolean set(String text, long nowMs) {
    if (text.equals(target)) {
      return false;
    }
    double previous = numeric ? current(nowMs) : Double.NaN;
    String previousSuffix = suffix;
    boolean wasNumeric = numeric;
    target = text;
    numeric = parse(text);
    if (!numeric || !wasNumeric || !suffix.equals(previousSuffix) || Motion.reduced()) {
      startedAtMs = Long.MIN_VALUE;
      from = to;
      return false;
    }
    from = previous;
    startedAtMs = nowMs;
    return true;
  }

  String target() {
    return target;
  }

  /** True while the count runs at {@code nowMs}. */
  boolean running(long nowMs) {
    return startedAtMs != Long.MIN_VALUE && !Motion.reduced() && nowMs - startedAtMs < Tokens.TWEEN_MS;
  }

  /** Writes the text for {@code nowMs} into {@link #chars()} and returns its length. */
  int frame(long nowMs) {
    if (!running(nowMs)) {
      length = Math.min(CAPACITY, target.length());
      target.getChars(0, length, buffer, 0);
      return length;
    }
    length = format(current(nowMs));
    return length;
  }

  char[] chars() {
    return buffer;
  }

  double current(long nowMs) {
    if (!running(nowMs)) {
      return to;
    }
    float t = Motion.Ease.outCubic(Math.max(0L, nowMs - startedAtMs) / (float) Tokens.TWEEN_MS);
    return from + (to - from) * t;
  }

  private boolean parse(String text) {
    int index = 0;
    int end = text.length();
    boolean negative = index < end && text.charAt(index) == '-';
    if (negative) {
      index++;
    }
    long whole = 0L;
    int digits = 0;
    boolean commas = false;
    while (index < end && (Character.isDigit(text.charAt(index)) || text.charAt(index) == ',')) {
      char c = text.charAt(index);
      if (c == ',') {
        commas = true;
      } else {
        whole = whole * 10L + (c - '0');
        digits++;
      }
      index++;
    }
    if (digits == 0 || digits > 15) {
      return false;
    }
    double value = whole;
    int places = 0;
    if (index + 1 < end && text.charAt(index) == '.' && Character.isDigit(text.charAt(index + 1))) {
      index++;
      double scale = 0.1;
      while (index < end && Character.isDigit(text.charAt(index)) && places < 6) {
        value += (text.charAt(index) - '0') * scale;
        scale /= 10.0;
        places++;
        index++;
      }
      if (index < end && Character.isDigit(text.charAt(index))) {
        return false;
      }
    }
    to = negative ? -value : value;
    decimals = places;
    grouped = commas;
    suffix = text.substring(index);
    return suffix.length() + digits + places + 8 < CAPACITY;
  }

  private int format(double value) {
    long scale = 1L;
    for (int place = 0; place < decimals; place++) {
      scale *= 10L;
    }
    long scaled = Math.round(Math.abs(value) * scale);
    boolean negative = value < 0.0 && scaled != 0L;
    long whole = scaled / scale;
    long fraction = scaled % scale;
    int cursor = CAPACITY;
    int suffixLength = suffix.length();
    cursor -= suffixLength;
    suffix.getChars(0, suffixLength, buffer, cursor);
    if (decimals > 0) {
      for (int place = 0; place < decimals; place++) {
        buffer[--cursor] = (char) ('0' + fraction % 10L);
        fraction /= 10L;
      }
      buffer[--cursor] = '.';
    }
    int count = 0;
    do {
      if (grouped && count > 0 && count % 3 == 0) {
        buffer[--cursor] = ',';
      }
      buffer[--cursor] = (char) ('0' + whole % 10L);
      whole /= 10L;
      count++;
    } while (whole > 0L);
    if (negative) {
      buffer[--cursor] = '-';
    }
    int size = CAPACITY - cursor;
    System.arraycopy(buffer, cursor, buffer, 0, size);
    return size;
  }
}
