package art.arcane.react.client.data;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The client's JSON mapper; it ignores fields the client does not know, so newer servers stay readable. */
public final class Json {
  public static final ObjectMapper MAPPER = new ObjectMapper()
      .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  private static final Map<Class<?>, Boolean> ENVELOPED = new ConcurrentHashMap<>();

  private Json() {
  }

  /** True when {@code type} models the server's {@code {"data": ...}} envelope itself. */
  static boolean enveloped(Class<?> type) {
    return ENVELOPED.computeIfAbsent(type, (Class<?> key) -> {
      if (key.isArray() || key.isPrimitive()) {
        return false;
      }
      BeanDescription description = MAPPER.getDeserializationConfig().introspect(MAPPER.constructType(key));
      for (BeanPropertyDefinition property : description.findProperties()) {
        if ("data".equals(property.getName())) {
          return true;
        }
      }
      return false;
    });
  }
}
