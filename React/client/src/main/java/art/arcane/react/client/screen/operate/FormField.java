package art.arcane.react.client.screen.operate;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;

/**
 * One editable value from a knob, config node or action parameter. The draft is text for every kind; {@link #encoded()}
 * turns it into the JSON value the server expects.
 */
final class FormField {
  static final int MAX_LENGTH = 256;

  private final String key;
  private final String label;
  private final String doc;
  private final Kind kind;
  private final String[] options;
  private final boolean required;
  private String original;
  private String draft;

  FormField(String key, String label, String type, Object value, String[] options, String doc, boolean required) {
    this.key = Objects.requireNonNull(key, "key");
    this.label = label == null || label.isBlank() ? key : label;
    this.doc = doc == null ? "" : doc;
    this.kind = Kind.of(type);
    this.options = options == null ? new String[0] : options.clone();
    this.required = required;
    this.original = text(kind, value);
    this.draft = original;
  }

  String key() {
    return key;
  }

  String label() {
    return label;
  }

  String doc() {
    return doc;
  }

  Kind kind() {
    return kind;
  }

  String[] options() {
    return options;
  }

  boolean required() {
    return required;
  }

  String draft() {
    return draft;
  }

  boolean editable() {
    return kind != Kind.OTHER;
  }

  boolean dirty() {
    return !draft.equals(original);
  }

  boolean blank() {
    return draft.isEmpty();
  }

  boolean valid() {
    if (draft.isEmpty()) {
      return !required;
    }
    switch (kind) {
      case INT:
        return parseLong(draft) != null;
      case DOUBLE:
        return parseDouble(draft) != null;
      case BOOL:
        return draft.equals("true") || draft.equals("false");
      case ENUM:
        return indexOf(draft) >= 0;
      default:
        return true;
    }
  }

  /** The draft as JSON: Boolean, Long, Double or String. */
  Object encoded() {
    if (!valid()) {
      throw new IllegalStateException(key + " is not valid");
    }
    if (draft.isEmpty() && kind != Kind.STRING) {
      return null;
    }
    switch (kind) {
      case BOOL:
        return Boolean.valueOf(draft);
      case INT:
        return parseLong(draft);
      case DOUBLE:
        return parseDouble(draft);
      default:
        return draft;
    }
  }

  void type(String text) {
    if (!editable() || kind == Kind.BOOL || kind == Kind.ENUM) {
      return;
    }
    draft = text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
  }

  void append(int codePoint) {
    if (Character.isISOControl(codePoint)) {
      return;
    }
    if ((kind == Kind.INT || kind == Kind.DOUBLE) && !numeric(codePoint)) {
      return;
    }
    type(draft + new String(Character.toChars(codePoint)));
  }

  void backspace() {
    if (!draft.isEmpty()) {
      type(draft.substring(0, draft.offsetByCodePoints(draft.length(), -1)));
    }
  }

  void toggle() {
    if (kind == Kind.BOOL) {
      draft = draft.equals("true") ? "false" : "true";
    }
  }

  /** Steps an enum through its options, wrapping. */
  void cycle(int direction) {
    if (kind != Kind.ENUM || options.length == 0) {
      return;
    }
    int index = indexOf(draft);
    int next = index < 0 ? 0 : Math.floorMod(index + direction, options.length);
    draft = options[next];
  }

  void revert() {
    draft = original;
  }

  /** Takes a fresh server value; an untouched field follows it, an edited one keeps the edit. */
  void reload(Object value) {
    String fresh = text(kind, value);
    if (!dirty()) {
      draft = fresh;
    }
    original = fresh;
  }

  /** Marks the current draft as the server's value, after a successful apply. */
  void commit() {
    original = draft;
  }

  private int indexOf(String value) {
    for (int index = 0; index < options.length; index++) {
      if (options[index].equals(value)) {
        return index;
      }
    }
    return -1;
  }

  private static boolean numeric(int codePoint) {
    return Character.isDigit(codePoint) || codePoint == '-' || codePoint == '.' || codePoint == 'e' || codePoint == 'E'
        || codePoint == '+';
  }

  private static Long parseLong(String text) {
    try {
      return Long.parseLong(text.trim());
    } catch (NumberFormatException invalid) {
      return null;
    }
  }

  private static Double parseDouble(String text) {
    try {
      double value = Double.parseDouble(text.trim());
      return Double.isFinite(value) ? value : null;
    } catch (NumberFormatException invalid) {
      return null;
    }
  }

  static String text(Kind kind, Object value) {
    if (value == null) {
      return "";
    }
    if (kind == Kind.DOUBLE && value instanceof Number) {
      return BigDecimal.valueOf(((Number) value).doubleValue()).stripTrailingZeros().toPlainString();
    }
    if (kind == Kind.INT && value instanceof Number) {
      return Long.toString(((Number) value).longValue());
    }
    return String.valueOf(value);
  }

  enum Kind {
    BOOL,
    INT,
    DOUBLE,
    STRING,
    ENUM,
    OTHER;

    /** Edited by typing rather than clicking. */
    boolean typed() {
      return this == INT || this == DOUBLE || this == STRING;
    }

    static Kind of(String type) {
      if (type == null) {
        return OTHER;
      }
      switch (type.toLowerCase(Locale.ROOT)) {
        case "bool":
        case "boolean":
          return BOOL;
        case "int":
        case "integer":
        case "long":
          return INT;
        case "double":
        case "float":
        case "number":
          return DOUBLE;
        case "string":
          return STRING;
        case "enum":
          return ENUM;
        default:
          return OTHER;
      }
    }
  }
}
