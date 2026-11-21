package art.arcane.react.client.screen.menu;

import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Menu text with section-sign colour codes, split into runs. Server colours become roles: greens, reds and yellows are
 * the fixed status colours, white is text, greys are sub text, every other hue is the theme line colour.
 */
final class LegacyText {
  static final LegacyText EMPTY = new LegacyText(Collections.emptyList(), "");

  enum Role {
    TEXT,
    SUB,
    LINE,
    GOOD,
    WARN,
    BAD;

    int argb(Theme theme) {
      switch (this) {
        case SUB:
          return theme.sub();
        case LINE:
          return theme.line();
        case GOOD:
          return Tokens.GOOD;
        case WARN:
          return Tokens.WARN;
        case BAD:
          return Tokens.BAD;
        default:
          return theme.text();
      }
    }
  }

  record Run(String text, Role role, boolean strong) {
  }

  final List<Run> runs;
  final String plain;

  private LegacyText(List<Run> runs, String plain) {
    this.runs = runs;
    this.plain = plain;
  }

  static LegacyText parse(String raw, Role base) {
    if (raw == null || raw.isEmpty()) {
      return EMPTY;
    }
    List<Run> runs = new ArrayList<>();
    StringBuilder plain = new StringBuilder(raw.length());
    StringBuilder run = new StringBuilder();
    Role role = base;
    boolean strong = false;
    for (int index = 0; index < raw.length(); index++) {
      char c = raw.charAt(index);
      if (c == '§' && index + 1 < raw.length()) {
        char code = Character.toLowerCase(raw.charAt(++index));
        flush(runs, run, role, strong);
        if (code == 'x') {
          index = Math.min(raw.length() - 1, index + 12);
          role = Role.LINE;
          strong = false;
        } else if (code == 'l') {
          strong = true;
        } else if (code == 'r') {
          role = base;
          strong = false;
        } else if (role(code) != null) {
          role = role(code);
          strong = false;
        }
        continue;
      }
      run.append(c);
      plain.append(c);
    }
    flush(runs, run, role, strong);
    return runs.isEmpty() ? EMPTY : new LegacyText(Collections.unmodifiableList(runs), plain.toString());
  }

  /** The role of colour code {@code code}, or null for a format code. */
  static Role role(char code) {
    switch (code) {
      case 'a':
      case '2':
        return Role.GOOD;
      case 'c':
      case '4':
        return Role.BAD;
      case 'e':
      case '6':
        return Role.WARN;
      case 'f':
        return Role.TEXT;
      case '7':
      case '8':
      case '0':
        return Role.SUB;
      case '1':
      case '3':
      case '5':
      case '9':
      case 'b':
      case 'd':
        return Role.LINE;
      default:
        return null;
    }
  }

  boolean isBlank() {
    return plain.isBlank();
  }

  private static void flush(List<Run> runs, StringBuilder run, Role role, boolean strong) {
    if (run.length() > 0) {
      runs.add(new Run(run.toString(), role, strong));
      run.setLength(0);
    }
  }
}
