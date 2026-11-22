package art.arcane.react.client.data;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class FormatTitleTest {
  @Test
  void titleCapitalisesEachWordOfAKey() {
    Assertions.assertEquals("General", Format.title("general"));
    Assertions.assertEquals("Entity Ai", Format.title("entity-ai"));
    Assertions.assertEquals("Max Tick Ms", Format.title("max_tick__ms"));
  }
}
