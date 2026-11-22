package art.arcane.react.client.screen;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouterTest {
  @Test
  void aPlaceIsEnteredWhereItWasLeft() {
    Router router = new Router();
    assertEquals(Route.of("load"), router.entry("load"));
    router.shown(Route.parse("load/owner/minecraft?window=1h"));
    assertEquals(Route.parse("load/owner/minecraft?window=1h"), router.entry("load"));
    assertEquals(Route.parse("load/owner/minecraft?window=1h"), router.last());
    assertEquals(Route.of("maps"), router.entry("maps"));
  }

  @Test
  void upDropsParametersThenSegments() {
    assertEquals(Route.of("load", "owner"), Router.up(Route.parse("load/owner/minecraft?window=1h")));
    assertEquals(Route.of("load"), Router.up(Route.parse("load?window=1h")));
    assertNull(Router.up(Route.of("load")));
    assertNull(Router.up(Route.EMPTY));
  }

  @Test
  void recentsKeepTheLastSevenWithoutRepeats() {
    Router router = new Router();
    for (int at = 0; at < 9; at++) {
      router.used("MAP:" + at);
    }
    router.used("MAP:4");
    assertEquals(List.of("MAP:4", "MAP:8", "MAP:7", "MAP:6", "MAP:5", "MAP:3", "MAP:2"), router.recents());
  }

  @Test
  void clearForgetsTheSession() {
    Router router = new Router();
    router.shown(Route.of("maps", "x"));
    router.used("PLACE:maps");
    router.memory("maps").window("1h");
    router.clear();
    assertTrue(router.last().isEmpty());
    assertTrue(router.recents().isEmpty());
    assertEquals("", router.memory("maps").window());
  }
}
