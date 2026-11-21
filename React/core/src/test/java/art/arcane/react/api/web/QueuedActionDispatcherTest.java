package art.arcane.react.api.web;

import io.javalin.http.NotFoundResponse;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;

class QueuedActionDispatcherTest {
  @Test
  void unknownActionIsNotFound() {
    QueuedActionDispatcher dispatcher = new QueuedActionDispatcher((String id) -> null, new ActionTicketRegistry(() -> {
    }));
    assertThrows(NotFoundResponse.class, () -> dispatcher.dispatch("missing", Map.of()));
  }
}
