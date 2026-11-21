package art.arcane.react.client.screen;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TextTest {
  @Test
  void titleCapitalisesEachWordOfAKey() {
    Assertions.assertEquals("General", Text.title("general"));
    Assertions.assertEquals("Entity Ai", Text.title("entity-ai"));
    Assertions.assertEquals("Max Tick Ms", Text.title("max_tick__ms"));
  }
}
