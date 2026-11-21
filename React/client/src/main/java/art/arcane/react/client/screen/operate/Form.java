package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.dto.ActionParamDto;
import art.arcane.react.api.web.dto.ConfigNodeDto;
import art.arcane.react.api.web.dto.KnobDto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An ordered set of {@link FormField}s with one focused field for typing. */
final class Form {
  static final Form EMPTY = new Form(List.of());

  private final List<FormField> fields;
  private int focused = -1;

  private Form(List<FormField> fields) {
    this.fields = fields;
  }

  static Form knobs(KnobDto[] knobs) {
    List<FormField> fields = new ArrayList<>();
    if (knobs != null) {
      for (KnobDto knob : knobs) {
        if (knob != null && knob.key != null) {
          fields.add(new FormField(knob.key, knob.label, knob.type, knob.value, knob.options, knob.doc,
              FormField.Kind.of(knob.type) != FormField.Kind.STRING));
        }
      }
    }
    return new Form(Collections.unmodifiableList(fields));
  }

  static Form nodes(ConfigNodeDto[] nodes) {
    List<FormField> fields = new ArrayList<>();
    if (nodes != null) {
      for (ConfigNodeDto node : nodes) {
        if (node != null && node.key != null) {
          fields.add(new FormField(node.key, node.label, node.type, node.value, node.options, node.doc,
              FormField.Kind.of(node.type) != FormField.Kind.STRING));
        }
      }
    }
    return new Form(Collections.unmodifiableList(fields));
  }

  static Form params(ActionParamDto[] params) {
    List<FormField> fields = new ArrayList<>();
    if (params != null) {
      for (ActionParamDto param : params) {
        if (param != null && param.key != null) {
          fields.add(new FormField(param.key, param.label, param.type, param.defaultValue, param.options, "",
              param.required));
        }
      }
    }
    return new Form(Collections.unmodifiableList(fields));
  }

  List<FormField> fields() {
    return fields;
  }

  int size() {
    return fields.size();
  }

  FormField field(int index) {
    return fields.get(index);
  }

  int focused() {
    return focused;
  }

  void focus(int index) {
    focused = index >= 0 && index < fields.size() && fields.get(index).kind().typed() ? index : -1;
  }

  FormField focusedField() {
    return focused < 0 ? null : fields.get(focused);
  }

  boolean dirty() {
    for (FormField field : fields) {
      if (field.dirty()) {
        return true;
      }
    }
    return false;
  }

  boolean valid() {
    for (FormField field : fields) {
      if (!field.valid()) {
        return false;
      }
    }
    return true;
  }

  /** Edited fields only, encoded, in field order. */
  Map<String, Object> changes() {
    Map<String, Object> out = new LinkedHashMap<>();
    for (FormField field : fields) {
      if (field.dirty()) {
        out.put(field.key(), field.encoded());
      }
    }
    return out;
  }

  /** Every field with a value, encoded; blank optional fields are left out. */
  Map<String, Object> values() {
    Map<String, Object> out = new LinkedHashMap<>();
    for (FormField field : fields) {
      if (!field.blank() || field.required()) {
        out.put(field.key(), field.encoded());
      }
    }
    return out;
  }

  void revert() {
    for (FormField field : fields) {
      field.revert();
    }
    focused = -1;
  }

  void commit() {
    for (FormField field : fields) {
      field.commit();
    }
    focused = -1;
  }

  /** Follows fresh knob values by key, keeping edits. */
  void reload(KnobDto[] knobs) {
    if (knobs == null) {
      return;
    }
    for (KnobDto knob : knobs) {
      FormField field = byKey(knob == null ? null : knob.key);
      if (field != null) {
        field.reload(knob.value);
      }
    }
  }

  void reloadNodes(ConfigNodeDto[] nodes) {
    if (nodes == null) {
      return;
    }
    for (ConfigNodeDto node : nodes) {
      FormField field = byKey(node == null ? null : node.key);
      if (field != null) {
        field.reload(node.value);
      }
    }
  }

  private FormField byKey(String key) {
    if (key == null) {
      return null;
    }
    for (FormField field : fields) {
      if (field.key().equals(key)) {
        return field;
      }
    }
    return null;
  }
}
