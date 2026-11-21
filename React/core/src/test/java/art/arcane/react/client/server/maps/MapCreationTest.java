package art.arcane.react.client.server.maps;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MapCreationTest {
  @Test
  void aWallGivesOneMapPerTileUpToTheMegamapLimit() {
    assertEquals(1, MapCreation.copies(1, 1, 64));
    assertEquals(6, MapCreation.copies(3, 2, 64));
    assertEquals(16, MapCreation.copies(8, 8, 16));
    assertEquals(1, MapCreation.copies(0, 5, 0));
  }
}
