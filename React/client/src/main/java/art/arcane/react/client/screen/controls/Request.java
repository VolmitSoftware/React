package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.OperateApi;

/** One request a control sent: pending until the server answers, then accepted or refused with a message. */
public interface Request {
  /** Where the request stands. */
  enum State {
    PENDING,
    OK,
    ERROR
  }

  Request REFUSED = of(State.ERROR, "");

  State state();

  /** Why the server refused, empty when it gave no reason. */
  String message();

  static Request of(State state, String message) {
    return new Request() {
      @Override
      public State state() {
        return state;
      }

      @Override
      public String message() {
        return message;
      }
    };
  }

  /** A request answered by {@code resource}. */
  static Request of(OperateApi.Resource<?> resource) {
    return new Request() {
      @Override
      public State state() {
        ApiHandle.State state = resource.state();
        return state == ApiHandle.State.READY ? State.OK : state == ApiHandle.State.ERROR ? State.ERROR
            : State.PENDING;
      }

      @Override
      public String message() {
        return status(resource.status());
      }
    };
  }

  /** The words for an HTTP status the server answered with. */
  static String status(int code) {
    if (code == 0) {
      return Lang.get("react.client.ui.not_connected");
    }
    String key = code == 401 || code == 403 ? "react.client.controls.status.denied"
        : code == 404 ? "react.client.controls.status.missing" : code == 409 ? "react.client.controls.status.busy"
        : code >= 500 ? "react.client.controls.status.failed" : "react.client.controls.status.refused";
    return Lang.get(key, code);
  }
}
