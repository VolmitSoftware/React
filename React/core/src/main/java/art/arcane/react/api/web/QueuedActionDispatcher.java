package art.arcane.react.api.web;

import art.arcane.react.api.action.Action;
import art.arcane.react.api.action.ActionParams;
import art.arcane.react.api.action.ActionTicket;
import io.javalin.http.NotFoundResponse;

import java.util.Map;
import java.util.function.Function;

/** Queues a registered action with its parameters coerced onto the defaults, and follows the ticket. */
public final class QueuedActionDispatcher implements ActionDispatcher {
  private final Function<String, Action<?>> actions;
  private final ActionTicketRegistry tickets;

  public QueuedActionDispatcher(Function<String, Action<?>> actions, ActionTicketRegistry tickets) {
    this.actions = actions;
    this.tickets = tickets;
  }

  @Override
  public DispatchResult dispatch(String actionId, Map<String, Object> params) {
    Action<?> action = actions.apply(actionId);
    if (action == null) {
      throw new NotFoundResponse("Unknown action: " + actionId);
    }
    ActionParams coerced = new ActionParamCoercer().coerce(action, params);
    ActionTicket<?> ticket = action.createForceful(coerced);
    String ticketId = track(tickets, ticket);
    ticket.queue();
    return new DispatchResult(ticketId, "queued");
  }

  static <T extends ActionParams> String track(ActionTicketRegistry tickets, ActionTicket<T> ticket) {
    String id = tickets.register();
    ticket.onStart(started -> tickets.update(id, ActionTicketRegistry.State.RUNNING, ""));
    ticket.onTerminal(finished -> {
      if (finished.isFailed()) {
        Throwable failure = finished.getFailure();
        String message = failure == null || failure.getMessage() == null ? "Action failed" : failure.getMessage();
        tickets.update(id, ActionTicketRegistry.State.FAILED, message);
        return;
      }
      tickets.update(id, ActionTicketRegistry.State.DONE, completedMessage(finished));
    });
    return id;
  }

  private static <T extends ActionParams> String completedMessage(ActionTicket<T> ticket) {
    try {
      return ticket.getAction().getCompletedMessage(ticket);
    } catch (Throwable ignored) {
      return "";
    }
  }
}
