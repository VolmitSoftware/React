package art.arcane.react.api.web.relay;

import com.google.gson.JsonElement;
import java.time.Duration;
import java.util.Map;

public interface RelayRequestBridge {

    RelayResponse dispatch(String method, String path, Map<String, String> headers, String body);

    default RelayResponse dispatch(String method, String path, Map<String, String> headers, String body, Duration timeout) {
        return dispatch(method, path, headers, body);
    }

    record RelayResponse(int status, JsonElement body) {}
}
