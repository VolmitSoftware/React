package art.arcane.react.client.screen.controls;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldTest {
  private static Field field(Field.Kind kind, Object value) {
    return new Field("k", "Label", kind, value, List.of("A", "B"), "", kind != Field.Kind.STRING);
  }

  @Test
  void numbersEncodeAndStep() {
    Field number = field(Field.Kind.DOUBLE, 0.25);
    assertEquals("0.25", number.value());
    assertEquals("0.26", number.stepped("0.25", 1));
    assertEquals(0.5, number.encode("0.5"));
    assertFalse(number.valid("x"));
    assertEquals(41L, field(Field.Kind.INT, 40).encode("41"));
  }

  @Test
  void aCommitIsPendingUntilAnsweredAndARefusalReverts() {
    Field number = field(Field.Kind.INT, 40);
    number.draft("50");
    number.send();
    number.reload(45);
    assertTrue(number.pending());
    assertEquals("50", number.draft());
    number.rejected();
    assertEquals("40", number.draft());
    number.draft("60");
    number.send();
    number.accepted();
    assertEquals("60", number.value());
  }

  @Test
  void enumsOnlyTakeTheirOptions() {
    Field choice = field(Field.Kind.ENUM, "A");
    assertTrue(choice.valid("B"));
    assertFalse(choice.valid("C"));
    assertFalse(choice.accepts('\n'));
  }

  @Test
  void theUndoStackKeepsThirtyTwo() {
    Undo undo = new Undo();
    int[] reverted = {0};
    for (int index = 0; index < 40; index++) {
      undo.push("c" + index, () -> reverted[0]++);
    }
    assertEquals(Undo.DEPTH, undo.size());
    assertEquals("c39", undo.pop());
    assertEquals(1, reverted[0]);
  }
}
