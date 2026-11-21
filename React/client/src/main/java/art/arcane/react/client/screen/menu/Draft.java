package art.arcane.react.client.screen.menu;

import java.math.BigDecimal;

/** The text of one input on a menu screen: what the server holds and what the player is typing over it. */
final class Draft {
  enum Kind {
    TEXT,
    INTEGER,
    DECIMAL,
    HEX
  }

  static final int MAX_LENGTH = 128;

  private final Kind kind;
  private final int maxLength;
  private String original = "";
  private String text = "";

  Draft(Kind kind, int maxLength) {
    this.kind = kind;
    this.maxLength = Math.min(MAX_LENGTH, maxLength);
  }

  Kind kind() {
    return kind;
  }

  String text() {
    return text;
  }

  boolean dirty() {
    return !text.equals(original);
  }

  /** Takes the server's value; an edited draft keeps the edit unless {@code force}. */
  void reset(String value, boolean force) {
    String fresh = value == null ? "" : value;
    if (force || !dirty()) {
      text = fresh;
    }
    original = fresh;
  }

  /** The draft was sent; it counts as the server's value until the server says otherwise. */
  void commit() {
    original = text;
  }

  void revert() {
    text = original;
  }

  void set(String value) {
    text = value.length() > maxLength ? value.substring(0, maxLength) : value;
  }

  void append(int codePoint) {
    if (Character.isISOControl(codePoint) || !accepts(codePoint)) {
      return;
    }
    set(text + new String(Character.toChars(codePoint)));
  }

  void backspace() {
    if (!text.isEmpty()) {
      text = text.substring(0, text.offsetByCodePoints(text.length(), -1));
    }
  }

  boolean valid() {
    String trimmed = text.strip();
    switch (kind) {
      case INTEGER:
        try {
          Long.parseLong(trimmed);
          return true;
        } catch (NumberFormatException invalid) {
          return false;
        }
      case DECIMAL:
        try {
          return Double.isFinite(Double.parseDouble(trimmed));
        } catch (NumberFormatException invalid) {
          return false;
        }
      case HEX:
        return trimmed.matches("#?[0-9a-fA-F]{6}");
      default:
        return true;
    }
  }

  /** The draft moved by {@code steps} of a sensible unit for its number, or unchanged when it is not a number. */
  String stepped(int steps) {
    String trimmed = text.strip();
    try {
      if (kind == Kind.INTEGER) {
        return Long.toString(Long.parseLong(trimmed) + steps);
      }
      if (kind == Kind.DECIMAL) {
        BigDecimal value = new BigDecimal(trimmed).stripTrailingZeros();
        BigDecimal unit = BigDecimal.ONE.movePointLeft(Math.max(0, value.scale()));
        return value.add(unit.multiply(BigDecimal.valueOf(steps))).stripTrailingZeros().toPlainString();
      }
    } catch (NumberFormatException invalid) {
      return text;
    }
    return text;
  }

  private boolean accepts(int codePoint) {
    switch (kind) {
      case INTEGER:
        return Character.isDigit(codePoint) || codePoint == '-';
      case DECIMAL:
        return Character.isDigit(codePoint) || codePoint == '-' || codePoint == '.' || codePoint == 'e' || codePoint == 'E';
      case HEX:
        return Character.digit(codePoint, 16) >= 0 || codePoint == '#';
      default:
        return true;
    }
  }
}
