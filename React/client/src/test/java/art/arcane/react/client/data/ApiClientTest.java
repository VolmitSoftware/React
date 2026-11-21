package art.arcane.react.client.data;

import art.arcane.react.api.web.dto.SummaryDto;
import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.BodyEncoding;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.protocol.ServerFrame;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiClientTest {
  private static final String SUMMARY = "{\"data\":{\"serverName\":\"Lobby\",\"players\":3,\"tps\":19.5}}";

  private final List<ClientFrame> sent = new ArrayList<>();
  private long now = 10_000L;
  private boolean ready = true;
  private final ApiClient api = new ApiClient((ClientFrame frame) -> sent.add(frame), () -> ready, () -> now,
      Runnable::run);

  @Test
  void requestsOnlyWhileReadAndCachesPerPath() {
    ApiHandle<SummaryDto> handle = api.get("/api/v1/summary", SummaryDto.class, 5_000L);
    assertSame(handle, api.get("/api/v1/summary", SummaryDto.class, 1L));
    api.tick(now);
    assertTrue(sent.isEmpty());

    assertNull(handle.value());
    api.tick(now);
    ClientFrame.Request request = assertInstanceOf(ClientFrame.Request.class, sent.get(0));
    assertEquals("/api/v1/summary", request.path());
    assertEquals(RequestMethod.GET, request.method());
    assertEquals(ApiHandle.State.LOADING, handle.state());

    api.tick(now);
    assertEquals(1, sent.size());
    answer(request.id(), 200, SUMMARY);
    api.tick(now);
    assertEquals(ApiHandle.State.READY, handle.state());
    assertEquals("Lobby", handle.value().serverName);
    assertEquals(3, handle.value().players);
  }

  @Test
  void refreshesAfterMaxAgeAndStopsWhenNobodyReads() {
    ApiHandle<SummaryDto> handle = api.get("/api/v1/summary", SummaryDto.class, 5_000L);
    handle.value();
    api.tick(now);
    answer(last().id(), 200, SUMMARY);
    api.tick(now);
    now += 4_000L;
    handle.value();
    api.tick(now);
    assertEquals(1, sent.size());
    now += 1_000L;
    handle.value();
    api.tick(now);
    assertEquals(2, sent.size());
    answer(last().id(), 200, SUMMARY);
    api.tick(now);
    now += ApiClient.IDLE_MS + 10_000L;
    api.tick(now);
    assertEquals(2, sent.size());
  }

  @Test
  void deflatedBodiesDecode() {
    ApiHandle<WorldDto[]> handle = api.get("/api/v1/worlds", WorldDto[].class, 5_000L);
    handle.value();
    api.tick(now);
    StringBuilder json = new StringBuilder("{\"data\":[");
    for (int index = 0; index < 40; index++) {
      json.append(index == 0 ? "" : ",").append("{\"key\":\"minecraft:w").append(index)
          .append("\",\"name\":\"w").append(index).append("\",\"pressureMode\":\"NORMAL\",\"budgetMs\":35.0}");
    }
    json.append("]}");
    byte[] deflated = BodyCodec.deflate(json.toString().getBytes(StandardCharsets.UTF_8));
    api.received(new ServerFrame.Response(last().id(), 200, BodyEncoding.DEFLATE, deflated));
    api.tick(now);
    assertEquals(40, handle.value().length);
    assertEquals("w39", handle.value()[39].name);
  }

  @Test
  void errorsKeepStatusAndServerMessage() {
    ApiHandle<SummaryDto> handle = api.get("/api/v1/summary", SummaryDto.class, 5_000L);
    handle.value();
    api.tick(now);
    answer(last().id(), 403,
        "{\"error\":{\"code\":\"scope_missing\",\"message\":\"This pairing lacks console:execute.\"}}");
    api.tick(now);
    assertEquals(ApiHandle.State.ERROR, handle.state());
    assertEquals(403, handle.status());
    assertEquals("This pairing lacks console:execute.", handle.error());
  }

  @Test
  void timeoutCancelsAndFails() {
    ApiHandle<SummaryDto> handle = api.get("/api/v1/summary", SummaryDto.class, 5_000L);
    handle.value();
    api.tick(now);
    int id = last().id();
    now += ApiClient.TIMEOUT_MS;
    handle.value();
    api.tick(now);
    assertEquals(new ClientFrame.Cancel(id), sent.get(1));
    assertEquals(ApiHandle.State.ERROR, handle.state());
    assertEquals(ApiHandle.STATUS_UNREACHABLE, handle.status());
    answer(id, 200, SUMMARY);
    api.tick(now);
    assertNull(handle.value());
  }

  @Test
  void revisionsInvalidateOnlyTheirPaths() {
    ApiHandle<WorldDto[]> worlds = api.get("/api/v1/worlds", WorldDto[].class, 60_000L);
    ApiHandle<SummaryDto> summary = api.get("/api/v1/summary", SummaryDto.class, 60_000L);
    worlds.value();
    summary.value();
    api.tick(now);
    answer(((ClientFrame.Request) sent.get(0)).id(), 200, ((ClientFrame.Request) sent.get(0)).path().endsWith("worlds")
        ? "{\"data\":[]}" : SUMMARY);
    answer(((ClientFrame.Request) sent.get(1)).id(), 200, ((ClientFrame.Request) sent.get(1)).path().endsWith("worlds")
        ? "{\"data\":[]}" : SUMMARY);
    api.tick(now);
    api.revisions(revisions(1L));
    api.revisions(revisions(1L));
    worlds.value();
    summary.value();
    api.tick(now);
    assertEquals(2, sent.size());
    api.revisions(revisions(2L));
    worlds.value();
    summary.value();
    api.tick(now);
    assertEquals(3, sent.size());
    assertEquals("/api/v1/worlds", last().path());
  }

  @Test
  void sessionChangeForgetsValues() {
    ApiHandle<SummaryDto> handle = api.get("/api/v1/summary", SummaryDto.class, 5_000L);
    handle.value();
    api.tick(now);
    answer(last().id(), 200, SUMMARY);
    api.tick(now);
    long revision = handle.revision();
    api.sessionChanged();
    assertNull(handle.value());
    assertEquals(ApiHandle.State.IDLE, handle.state());
    assertTrue(handle.revision() > revision);
    ready = false;
    api.tick(now);
    assertEquals(1, sent.size());
  }

  @Test
  void sendSerializesTheBody() {
    ApiHandle<SummaryDto> handle = api.send(RequestMethod.POST, "/api/v1/profiler", Map.of("action", "start"),
        SummaryDto.class);
    ClientFrame.Request request = last();
    assertEquals(RequestMethod.POST, request.method());
    assertArrayEquals("{\"action\":\"start\"}".getBytes(StandardCharsets.UTF_8), request.body());
    answer(request.id(), 200, SUMMARY);
    api.tick(now);
    assertEquals(ApiHandle.State.READY, handle.state());
    ready = false;
    ApiHandle<SummaryDto> offline = api.send(RequestMethod.POST, "/api/v1/profiler", null, SummaryDto.class);
    assertEquals(ApiHandle.State.ERROR, offline.state());
  }

  @Test
  void atMostTwoRequestsAreOutAndBusyAnswersRetry() {
    ApiHandle<SummaryDto> one = api.send(RequestMethod.POST, "/api/v1/one", null, SummaryDto.class);
    api.send(RequestMethod.POST, "/api/v1/two", null, SummaryDto.class);
    ApiHandle<SummaryDto> three = api.send(RequestMethod.POST, "/api/v1/three", null, SummaryDto.class);
    ApiHandle<SummaryDto> polled = api.get("/api/v1/summary", SummaryDto.class, 60_000L);
    polled.value();
    api.tick(now);
    assertEquals(ApiClient.MAX_IN_FLIGHT, sent.size());
    answer(((ClientFrame.Request) sent.get(0)).id(), ApiClient.STATUS_BUSY,
        "{\"error\":{\"code\":\"busy\",\"message\":\"busy\"}}");
    api.tick(now);
    assertEquals("/api/v1/three", last().path());
    assertEquals(ApiHandle.State.LOADING, three.state());
    assertEquals(ApiHandle.State.LOADING, one.state());
    answer(last().id(), 200, SUMMARY);
    api.tick(now);
    assertEquals("/api/v1/summary", last().path());
    answer(last().id(), 200, SUMMARY);
    api.tick(now);
    assertEquals(4, sent.size());
    now += ApiClient.BUSY_RETRY_MS;
    api.tick(now);
    assertEquals("/api/v1/one", last().path());
  }

  @Test
  void jsonNodeHandlesKeepTheEnvelope() {
    ApiHandle<JsonNode> handle = api.get("/api/v1/summary", JsonNode.class, 5_000L);
    handle.value();
    api.tick(now);
    answer(last().id(), 200, SUMMARY);
    api.tick(now);
    assertEquals("Lobby", handle.value().path("data").path("serverName").asText());
  }

  private ServerFrame.Revisions revisions(long worlds) {
    String json = "{\"features\":1,\"tweaks\":1,\"config\":1,\"worlds\":" + worlds
        + ",\"packs\":1,\"actions\":1,\"owners\":1}";
    return new ServerFrame.Revisions(json.getBytes(StandardCharsets.UTF_8));
  }

  private void answer(int id, int status, String json) {
    api.received(new ServerFrame.Response(id, status, BodyEncoding.RAW, json.getBytes(StandardCharsets.UTF_8)));
  }

  private ClientFrame.Request last() {
    for (int index = sent.size() - 1; index >= 0; index--) {
      if (sent.get(index) instanceof ClientFrame.Request) {
        return (ClientFrame.Request) sent.get(index);
      }
    }
    throw new AssertionError("no request sent");
  }
}
