package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.api.web.dto.ConfigNodeDto;
import art.arcane.react.api.web.dto.ConfigSectionDto;
import art.arcane.react.api.web.dto.ControlItemDto;
import art.arcane.react.api.web.dto.KnobDto;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormTest {
  private static FormField knob(String type, Object value, String... options) {
    KnobDto knob = new KnobDto();
    knob.key = "k";
    knob.label = "K";
    knob.type = type;
    knob.value = value;
    knob.options = options;
    return Form.knobs(new KnobDto[] {knob}).field(0);
  }

  @Test
  void everyServerKnobTypeMapsToAnEditor() {
    Set<FormField.Kind> kinds = EnumSet.noneOf(FormField.Kind.class);
    for (ControlItemDto item : FakeOperateApi.read("tweaks.json", Bodies.Controls.class).data()) {
      for (FormField field : Form.knobs(item.knobs).fields()) {
        kinds.add(field.kind());
        assertTrue(field.valid(), item.id + "." + field.key());
        assertFalse(field.dirty());
      }
    }
    for (ConfigSectionDto section : FakeOperateApi.read("config.json", Bodies.Config.class).data().sections()) {
      for (FormField field : Form.nodes(section.nodes).fields()) {
        kinds.add(field.kind());
        assertTrue(field.valid(), field.key());
      }
    }
    assertEquals(EnumSet.of(FormField.Kind.BOOL, FormField.Kind.INT, FormField.Kind.DOUBLE, FormField.Kind.STRING,
        FormField.Kind.ENUM), kinds);
  }

  @Test
  void boolTogglesAndEncodesAsBoolean() {
    FormField field = knob("bool", true);
    field.toggle();
    assertTrue(field.dirty());
    assertEquals(Boolean.FALSE, field.encoded());
    field.append('x');
    assertEquals("false", field.draft());
  }

  @Test
  void intAcceptsDigitsAndEncodesAsLong() {
    FormField field = knob("int", 5600);
    assertEquals("5600", field.draft());
    field.backspace();
    field.append('9');
    field.append('q');
    assertEquals("5609", field.draft());
    assertEquals(5609L, field.encoded());
    field.type("12.5");
    assertFalse(field.valid());
    assertThrows(IllegalStateException.class, field::encoded);
    field.type("");
    assertFalse(field.valid(), "a knob always needs a number");
  }

  @Test
  void doubleKeepsPlainDigitsAndEncodesAsDouble() {
    FormField field = knob("double", 1.5E-4);
    assertEquals("0.00015", field.draft());
    field.type("48");
    assertInstanceOf(Double.class, field.encoded());
    assertEquals(48.0D, field.encoded());
    field.type("NaN");
    assertFalse(field.valid());
    field.type("1e3");
    assertEquals(1000.0D, field.encoded());
  }

  @Test
  void enumCyclesThroughOptionsOnly() {
    FormField field = knob("enum", "en_US", "en_US", "de_DE", "fr_FR");
    field.cycle(1);
    assertEquals("de_DE", field.draft());
    field.cycle(-1);
    field.cycle(-1);
    assertEquals("fr_FR", field.draft());
    field.type("xx");
    assertEquals("fr_FR", field.draft());
    assertEquals("fr_FR", field.encoded());
  }

  @Test
  void stringMayBeEmptyAndIsCapped() {
    FormField field = knob("string", "abc");
    field.type("");
    assertTrue(field.valid());
    assertEquals("", field.encoded());
    field.type("x".repeat(400));
    assertEquals(FormField.MAX_LENGTH, field.draft().length());
  }

  @Test
  void unknownTypesAreReadOnly() {
    FormField field = knob("list", "[a, b]");
    assertFalse(field.editable());
    field.type("c");
    field.append('d');
    assertEquals("[a, b]", field.draft());
  }

  @Test
  void changesHoldOnlyEditedKnobsAndReloadKeepsEdits() {
    ControlItemDto tweak = FakeOperateApi.read("tweak-config.json", Bodies.Control.class).data();
    Form form = Form.knobs(tweak.knobs);
    assertTrue(form.changes().isEmpty());
    form.field(0).type("6000");
    form.field(2).toggle();
    Map<String, Object> changes = form.changes();
    assertEquals(Map.of("targetTicksLived", 6000L, "ignoreNamedItems", false), changes);
    form.reload(tweak.knobs);
    assertEquals("6000", form.field(0).draft());
    form.revert();
    assertFalse(form.dirty());
    form.field(1).type("50");
    form.commit();
    assertFalse(form.dirty());
    assertEquals("50", form.field(1).draft());
  }

  @Test
  void configNodesReloadUntouchedValues() {
    ConfigNodeDto node = new ConfigNodeDto();
    node.key = "main.metrics";
    node.type = "bool";
    node.value = true;
    Form form = Form.nodes(new ConfigNodeDto[] {node});
    node.value = false;
    form.reloadNodes(new ConfigNodeDto[] {node});
    assertEquals("false", form.field(0).draft());
    assertFalse(form.dirty());
  }

  @Test
  void actionParametersEncodeWithRequiredWorld() {
    ActionDescriptorDto quarantine = null;
    for (ActionDescriptorDto action : FakeOperateApi.read("actions.json", Bodies.Actions.class).data()) {
      if (action.id.equals("action-quarantine-hot-chunks")) {
        quarantine = action;
      }
    }
    Form form = Form.params(quarantine.params);
    assertFalse(form.valid(), "world is required and has no default");
    FormField world = form.field(0);
    assertEquals("world", world.key());
    form.focus(0);
    assertEquals(world, form.focusedField());
    world.type("world");
    assertTrue(form.valid());
    Map<String, Object> values = form.values();
    assertEquals("world", values.get("world"));
    assertEquals(24L, values.get("maxChunks"));
    assertEquals(90.0D, values.get("minimumChunkScore"));
    assertEquals(Boolean.TRUE, values.get("unloadChunk"));
    assertEquals(quarantine.params.length, values.size());
  }

  @Test
  void blankOptionalParametersAreLeftOut() {
    ActionDescriptorDto capture = FakeOperateApi.read("actions.json", Bodies.Actions.class).data()[0];
    Form form = Form.params(capture.params);
    form.field(0).type("");
    assertTrue(form.valid());
    assertTrue(form.values().isEmpty());
    form.field(0).type("5");
    assertEquals(Map.of("seconds", 5L), form.values());
  }

  @Test
  void focusSkipsFieldsThatAreNotTyped() {
    Form form = Form.knobs(FakeOperateApi.read("tweak-config.json", Bodies.Control.class).data().knobs);
    form.focus(2);
    assertEquals(-1, form.focused());
    form.focus(1);
    assertEquals(1, form.focused());
  }
}
