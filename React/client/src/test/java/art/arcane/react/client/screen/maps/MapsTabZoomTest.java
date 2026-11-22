package art.arcane.react.client.screen.maps;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class MapsTabZoomTest {
  @Test
  void opensAtTheLargestWholeZoomThatFitsAndStepsFromThere() {
    Assertions.assertEquals(2, MapsTab.zoomFactor(256, 256, 504, 256, 2.0, 0), "a 2x2 wall in the WIRE body");
    Assertions.assertEquals(4, MapsTab.zoomFactor(128, 128, 504, 256, 2.0, 0));
    Assertions.assertEquals(3, MapsTab.zoomFactor(128, 128, 504, 256, 2.0, -1));
    Assertions.assertEquals(1, MapsTab.zoomFactor(128, 128, 504, 256, 2.0, -3));
    Assertions.assertEquals(-2, MapsTab.zoomFactor(128, 128, 504, 256, 2.0, -4), "below 1x divides");
    Assertions.assertEquals(6, MapsTab.zoomFactor(256, 256, 504, 256, 3.0, 3));
    Assertions.assertEquals(-6, MapsTab.zoomFactor(1024, 1024, 200, 200, 1.0, 0));
    Assertions.assertEquals(-2 - MapsTab.MAX_ZOOM_STEPS, MapsTab.zoomFactor(1024, 1024, 200, 200, 1.0, -99));
  }

  @Test
  void sentMarkShowsOnlyBrieflyAfterACreate() {
    Assertions.assertFalse(MapsTab.showsCreated(5_000L, Long.MIN_VALUE), "nothing created yet");
    Assertions.assertTrue(MapsTab.showsCreated(5_000L, 4_000L));
    Assertions.assertFalse(MapsTab.showsCreated(5_000L, 5_000L - MapsTab.CREATED_MS));
  }
}
