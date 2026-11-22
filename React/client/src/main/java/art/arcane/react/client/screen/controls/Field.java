package art.arcane.react.client.screen.controls;

import art.arcane.react.api.web.dto.ActionParamDto;
import art.arcane.react.api.web.dto.ConfigNodeDto;
import art.arcane.react.api.web.dto.KnobDto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * One editable value: a knob, a config node, an action parameter or a server menu field. The draft is text for every
 * kind; {@link #encoded()} turns it into the JSON value the server expects. {@code value} is what the server holds;
 * a commit sends the draft and the field waits, pending, until the server answers.
 */
public final class Field {
  public static final int MAX_LENGTH = 256;

  /** The editor a field takes. */
  public enum Kind {
    BOOL,
    INT,
    DOUBLE,
    STRING,
    ENUM,
    SECTION,
    LANGUAGE,
    OTHER;

    /** Edited by typing. */
    public boolean typed() {
      return this == INT || this == DOUBLE || this == STRING;
    }

    public boolean numeric() {
      return this == INT || this == DOUBLE;
    }

    public static Kind of(String type) {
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
        case "decimal":
          return DOUBLE;
        case "string":
        case "text":
          return STRING;
        case "enum":
          return ENUM;
        case "section":
          return SECTION;
        case "language":
          return LANGUAGE;
        default:
          return OTHER;
      }
    }
  }

  private final String key;
  private final String label;
  private final String doc;
  private final Kind kind;
  private final List<String> options;
  private final boolean required;
  private String value;
  private String draft;
  private boolean pending;
  private double min = Double.NaN;
  private double max;
  private double step;
  private String unit = "";

  public Field(String key, String label, Kind kind, Object value, List<String> options, String doc, boolean required) {
    this.key = Objects.requireNonNull(key, "key");
    this.label = label == null || label.isBlank() ? key : label;
    this.doc = doc == null ? "" : doc;
    this.kind = kind;
    this.options = options == null ? List.of() : List.copyOf(options);
    this.required = required;
    this.value = text(kind, value);
    this.draft = this.value;
  }

  public static List<Field> knobs(KnobDto[] knobs) {
    List<Field> out = new ArrayList<>();
    if (knobs != null) {
      for (KnobDto knob : knobs) {
        if (knob != null && knob.key != null) {
          Kind kind = Kind.of(knob.type);
          out.add(new Field(knob.key, knob.label, kind, knob.value, options(knob.options), knob.doc,
              kind != Kind.STRING));
        }
      }
    }
    return out;
  }

  public static List<Field> nodes(ConfigNodeDto[] nodes) {
    List<Field> out = new ArrayList<>();
    if (nodes != null) {
      for (ConfigNodeDto node : nodes) {
        if (node != null && node.key != null) {
          Kind kind = Kind.of(node.type);
          out.add(new Field(node.key, node.label, kind, node.value, options(node.options), node.doc,
              kind != Kind.STRING));
        }
      }
    }
    return out;
  }

  public static List<Field> params(ActionParamDto[] params) {
    List<Field> out = new ArrayList<>();
    if (params != null) {
      for (ActionParamDto param : params) {
        if (param != null && param.key != null) {
          out.add(new Field(param.key, param.label, Kind.of(param.type), param.defaultValue, options(param.options),
              "", param.required));
        }
      }
    }
    return out;
  }

  private static List<String> options(String[] options) {
    return options == null ? List.of() : List.of(options);
  }

  /** Edits the number with a slider over {@code min..max} in {@code step}s, showing {@code unit} after the value. */
  public Field range(double low, double high, double by, String suffix) {
    min = low;
    max = high;
    step = by;
    unit = suffix == null ? "" : suffix;
    return this;
  }

  public boolean ranged() {
    return !Double.isNaN(min);
  }

  public double min() {
    return min;
  }

  public double max() {
    return max;
  }

  public double step() {
    return step;
  }

  public String unit() {
    return unit;
  }

  /** {@code number} as this field's text. */
  public String format(double number) {
    return kind == Kind.INT ? Long.toString(Math.round(number)) : text(Kind.DOUBLE, Math.round(number * 100.0) / 100.0);
  }

  public String key() {
    return key;
  }

  public String label() {
    return label;
  }

  public String doc() {
    return doc;
  }

  public Kind kind() {
    return kind;
  }

  public List<String> options() {
    return options;
  }

  public boolean required() {
    return required;
  }

  /** The server's value as text. */
  public String value() {
    return value;
  }

  public String draft() {
    return draft;
  }

  public boolean pending() {
    return pending;
  }

  public boolean editable() {
    return kind != Kind.OTHER && kind != Kind.SECTION;
  }

  public boolean dirty() {
    return !draft.equals(value);
  }

  public boolean blank() {
    return draft.isEmpty();
  }

  public boolean valid() {
    return valid(draft);
  }

  public boolean valid(String text) {
    if (text.isEmpty()) {
      return !required;
    }
    switch (kind) {
      case INT:
        return parseLong(text) != null;
      case DOUBLE:
        return parseDouble(text) != null;
      case BOOL:
        return text.equals("true") || text.equals("false");
      case ENUM:
        return options.isEmpty() || options.contains(text);
      default:
        return true;
    }
  }

  /** The draft as JSON: Boolean, Long, Double or String. */
  public Object encoded() {
    return encode(draft);
  }

  public Object encode(String text) {
    if (!valid(text)) {
      throw new IllegalStateException(key + " is not valid");
    }
    if (text.isEmpty() && kind != Kind.STRING) {
      return null;
    }
    switch (kind) {
      case BOOL:
        return Boolean.valueOf(text);
      case INT:
        return parseLong(text);
      case DOUBLE:
        return parseDouble(text);
      default:
        return text;
    }
  }

  public void draft(String text) {
    draft = text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
  }

  /** The draft is on its way to the server. */
  public void send() {
    pending = true;
  }

  /** The server took the draft. */
  public void accepted() {
    pending = false;
    value = draft;
  }

  /** The server refused; the draft returns to the server's value. */
  public void rejected() {
    pending = false;
    draft = value;
  }

  public void revert() {
    draft = value;
  }

  /** Takes a fresh server value; an untouched field follows it, an edited one keeps the edit. */
  public void reload(Object fresh) {
    String text = text(kind, fresh);
    if (!dirty() && !pending) {
      draft = text;
    }
    if (!pending) {
      value = text;
    }
  }

  /** The draft moved by {@code steps} of a sensible unit, or unchanged when it is not a number. */
  public String stepped(String text, int steps) {
    String trimmed = text.strip();
    try {
      if (kind == Kind.INT) {
        return Long.toString(Long.parseLong(trimmed) + steps);
      }
      if (kind == Kind.DOUBLE) {
        BigDecimal number = new BigDecimal(trimmed).stripTrailingZeros();
        BigDecimal unit = BigDecimal.ONE.movePointLeft(Math.max(1, number.scale()));
        return number.add(unit.multiply(BigDecimal.valueOf(steps))).stripTrailingZeros().toPlainString();
      }
    } catch (NumberFormatException invalid) {
      return text;
    }
    return text;
  }

  /** Whether {@code codePoint} may be typed into this field. */
  public boolean accepts(int codePoint) {
    if (Character.isISOControl(codePoint)) {
      return false;
    }
    if (kind == Kind.INT) {
      return Character.isDigit(codePoint) || codePoint == '-';
    }
    if (kind == Kind.DOUBLE) {
      return Character.isDigit(codePoint) || codePoint == '-' || codePoint == '.' || codePoint == 'e'
          || codePoint == 'E' || codePoint == '+';
    }
    return true;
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
      double number = Double.parseDouble(text.trim());
      return Double.isFinite(number) ? number : null;
    } catch (NumberFormatException invalid) {
      return null;
    }
  }

  public static String text(Kind kind, Object value) {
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
}
