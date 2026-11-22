package art.arcane.react.client.screen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteTest {
  @Test
  void parseAndFormatRoundTrip() {
    Route route = Route.parse("controls/client/monitor/Tick?scope=server&x=a b");
    assertEquals("controls", route.place());
    assertEquals(4, route.depth());
    assertEquals("Tick", route.segment(3));
    assertNull(route.segment(4));
    assertEquals("a b", route.param("x"));
    assertEquals(route, Route.parse(route.format()));
  }

  @Test
  void childParentAndWith() {
    Route route = Route.of("load", "owner").with("window", "1h");
    assertEquals(Route.parse("load/owner/minecraft?window=1h"), route.child("minecraft"));
    assertEquals(Route.of("load"), route.parent());
    assertEquals(Route.of("load"), Route.of("load").with("a", "b").parent());
    assertEquals(Route.of("load"), Route.of("load").parent());
    assertNull(route.with("window", null).param("window"));
  }

  @Test
  void blankTextIsTheEmptyRoute() {
    assertTrue(Route.parse("  ").isEmpty());
    assertEquals(Route.of("maps"), Route.parse("/maps//"));
  }
}
