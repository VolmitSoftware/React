package art.arcane.react.api.web.relay;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class RelayLoopbackBridge implements RelayRequestBridge {

    /**
     * Not forwarded: the transport's own headers, which the JDK client sets itself, and {@code Origin}. The relay checks the
     * browser's origin when the browser connects, so the listener's origin gate applies to the direct path only.
     */
    private static final Set<String> DROPPED_HEADERS = Set.of("origin", "host", "connection", "content-length", "expect", "upgrade");

    private final String baseUrl;
    private final HttpClient client;

    public RelayLoopbackBridge(String baseUrl) {
        this.baseUrl = baseUrl;
        this.client = HttpClient.newHttpClient();
    }

    @Override
    public RelayResponse dispatch(String method, String path, Map<String, String> headers, String body) {
        return dispatch(method, path, headers, body, RelayClient.DEFAULT_REQUEST_TIMEOUT);
    }

    @Override
    public RelayResponse dispatch(String method, String path, Map<String, String> headers, String body, Duration timeout) {
        try {
            String upperMethod = method.toUpperCase();
            boolean hasBodyContent = body != null && !body.isEmpty();
            boolean isBodylessMethod = upperMethod.equals("GET") || upperMethod.equals("DELETE");
            HttpRequest.BodyPublisher publisher = (hasBodyContent && !isBodylessMethod)
                ? HttpRequest.BodyPublishers.ofString(body)
                : HttpRequest.BodyPublishers.noBody();

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(timeout)
                .method(upperMethod, publisher);

            if (headers != null) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    if (!DROPPED_HEADERS.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                        builder.header(entry.getKey(), entry.getValue());
                    }
                }
            }

            CompletableFuture<HttpResponse<String>> pending =
                client.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofString());
            try {
                HttpResponse<String> response = pending.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
                return new RelayResponse(response.statusCode(), parseBody(response.body()));
            } catch (TimeoutException failure) {
                pending.cancel(true);
                return timedOut();
            } catch (InterruptedException failure) {
                pending.cancel(true);
                throw failure;
            } catch (ExecutionException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof HttpTimeoutException) {
                    return timedOut();
                }
                String message = cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
                return new RelayResponse(502, buildError(message));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            return new RelayResponse(502, buildError(msg));
        }
    }

    private RelayResponse timedOut() {
        JsonObject body = buildError("The React server did not respond before the relay deadline.");
        body.getAsJsonObject("error").addProperty("code", "relay_timeout");
        return new RelayResponse(504, body);
    }

    private JsonElement parseBody(String raw) {
        if (raw == null || raw.isEmpty()) {
            return buildError("non-json response");
        }
        try {
            return JsonParser.parseString(raw);
        } catch (com.google.gson.JsonParseException e) {
            return buildError("non-json response");
        }
    }

    private JsonObject buildError(String message) {
        JsonObject error = new JsonObject();
        error.addProperty("message", message);
        JsonObject wrapper = new JsonObject();
        wrapper.add("error", error);
        return wrapper;
    }
}
