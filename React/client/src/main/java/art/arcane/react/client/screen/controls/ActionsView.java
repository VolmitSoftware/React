package art.arcane.react.client.screen.controls;

import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.client.Lang;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The server's actions: the list in the stage, and in the inspector the parameter form, the line that says why RUN is
 * refused, the ticket's progress and RUN, each in a reserved row. RUN confirms inline, or through the modal sheet when
 * the action is destructive; the ticket is polled until it ends.
 */
final class ActionsView extends ControlView implements Rows.Listener, Editors.Listener {
  static final long TICKET_MS = 500L;
  private static final int RUN_W = 72;

  private final Rows rows = new Rows(this);
  private final Editors editors = new Editors(this);
  private final Button run = new Button(Lang.get("react.client.controls.run"), Glyph.PLAY, this::run);
  private final Map<String, List<Field>> forms = new HashMap<>();
  private final TextFit ticketFit = new TextFit();
  private final String running = Lang.get("react.client.controls.verb.running");
  private ActionDescriptorDto[] builtFrom;
  private String selected;
  private String ticketPath;
  private String ticketAction;
  private ControlBodies.TicketView ticket;
  private Request sending;
  private ActionDescriptorDto armedFor;
  private String ticketText = "";

  ActionsView(ControlsHost host) {
    super(host);
    rows.empty(Lang.get("react.client.controls.empty"));
    run.primary(true);
  }

  private OperateApi.Resource<ControlBodies.Actions> resource() {
    return host.api().get(ControlBodies.ACTIONS, ControlBodies.Actions.class, ApiControlSource.LIST_MS);
  }

  /** The actions, null until they arrive. */
  ActionDescriptorDto[] actions() {
    ControlBodies.Actions value = resource().value();
    return value == null ? null : value.data() == null ? new ActionDescriptorDto[0] : value.data();
  }

  ActionDescriptorDto action(String id) {
    ActionDescriptorDto[] actions = actions();
    if (actions == null || id == null) {
      return null;
    }
    for (ActionDescriptorDto action : actions) {
      if (action.id.equals(id)) {
        return action;
      }
    }
    return null;
  }

  List<Field> form(ActionDescriptorDto action) {
    return forms.computeIfAbsent(action.id, (String id) -> Field.params(action.params));
  }

  @Override
  String stageTitle() {
    return Lang.get("react.client.controls.node.actions");
  }

  @Override
  String stageMeta() {
    ActionDescriptorDto[] actions = actions();
    return actions == null ? "" : Integer.toString(actions.length);
  }

  @Override
  String inspectorTitle() {
    ActionDescriptorDto action = action(selected);
    return action == null ? "" : name(action);
  }

  static String name(ActionDescriptorDto action) {
    return action.name == null ? Format.title(action.id) : action.name;
  }

  @Override
  boolean inspectorFoot() {
    return true;
  }

  @Override
  void layout() {
    rows.bounds(sx, sy, sw, sh);
    editors.bounds(ix, iy, iw, Math.max(0, ih - 2 * Tokens.ROW));
    run.bounds(ix + iw - RUN_W - Tokens.GRID, iFoot + (Tokens.ROW_CONTROL - Tokens.ROW) / 2, RUN_W, Tokens.ROW);
  }

  private void sync() {
    ActionDescriptorDto[] actions = actions();
    if (actions == null) {
      return;
    }
    if (actions != builtFrom) {
      builtFrom = actions;
      List<Rows.Row> list = new ArrayList<>();
      for (ActionDescriptorDto action : actions) {
        list.add(Rows.Row.of(action.id, name(action), ""));
      }
      rows.rows(list);
    }
    if (selected == null && actions.length > 0) {
      selected = actions[0].id;
    }
    rows.select(selected);
    ActionDescriptorDto action = action(selected);
    editors.fields(action == null ? List.of() : form(action));
    editors.locked(refusal(action) != null && !busy());
    if (action != armedFor) {
      armedFor = action;
      run.weight(action != null && action.destructive ? ButtonWeight.DESTRUCTIVE : ButtonWeight.PRIMARY);
      run.confirm(action != null && !action.destructive);
    }
    run.state(action == null || refusal(action) != null ? busy() ? ControlState.PENDING : ControlState.DISABLED
        : ControlState.NORMAL);
    pollTicket();
  }

  private boolean busy() {
    return sending != null && sending.state() == Request.State.PENDING
        || ticketPath != null && (ticket == null || !ticket.finished());
  }

  /** Why RUN is refused for {@code action}, null when it may run. */
  String refusal(ActionDescriptorDto action) {
    if (action == null) {
      return null;
    }
    if (!Access.run(host.role(), action)) {
      return role(action.destructive ? "admin" : "operator");
    }
    if (busy()) {
      return Lang.get("react.client.controls.ticket.running");
    }
    for (Field field : form(action)) {
      if (!field.valid()) {
        return Lang.get("react.client.controls.invalid", field.label());
      }
    }
    return null;
  }

  private void pollTicket() {
    if (ticketPath == null || ticket != null && ticket.finished()) {
      return;
    }
    OperateApi.Resource<ControlBodies.TicketView> resource = host.api().get(ticketPath,
        ControlBodies.TicketView.class, TICKET_MS);
    if (resource.value() != null && resource.value() != ticket) {
      ticket = resource.value();
      String state = Lang.get("react.client.controls.ticket." + ticket.state());
      ticketText = ticket.message() == null ? state : state + "  " + ticket.message();
    }
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    sync();
    OperateApi.Resource<ControlBodies.Actions> resource = resource();
    if (resource.value() == null) {
      if (resource.state() == ApiHandle.State.ERROR) {
        line(draw, context, Glyph.BAD, Request.status(resource.status()), sx, sy, sw);
      } else {
        loading(draw, context, sx, sy, sw, sh);
      }
      return;
    }
    rows.render(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    sync();
    ActionDescriptorDto action = action(selected);
    if (action == null) {
      return;
    }
    editors.render(draw, context);
    String refusal = refusal(action);
    int refusalY = iy + ih - 2 * Tokens.ROW;
    if (refusal != null && !busy()) {
      line(draw, context, Glyph.LOCK, refusal, ix, refusalY, iw);
    }
    renderTicket(draw, context, action, iy + ih - Tokens.ROW);
    run.render(draw, context);
  }

  private void renderTicket(UiDraw draw, RenderContext context, ActionDescriptorDto action, int top) {
    if (ticketPath == null || !action.id.equals(ticketAction)) {
      return;
    }
    Theme theme = context.theme();
    if (ticket == null || !ticket.finished()) {
      Skeleton.sweep(draw, ix + Tokens.GRID, top + Tokens.ROW - 2, iw - 2 * Tokens.GRID, theme, context.nowMs());
    }
    if (ticket == null) {
      return;
    }
    int ink = ticket.failed() ? Tokens.BAD : ticket.finished() ? Tokens.GOOD : theme.sub();
    Glyph glyph = ticket.failed() ? Glyph.BAD : ticket.finished() ? Glyph.GOOD : Glyph.PLAY;
    draw.glyph(glyph, ix + Tokens.GRID, top + (Tokens.ROW - 6) / 2, 6, ink);
    draw.text(ticketFit.fit(draw, 0, ticketText, iw - 3 * Tokens.GRID - 6, UiFont.BODY, false),
        ix + 2 * Tokens.GRID + 6, Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY), ink, UiFont.BODY);
  }

  /** RUN was pressed (and confirmed inline when the action asks for it). */
  void run() {
    ActionDescriptorDto action = action(selected);
    if (action == null || refusal(action) != null) {
      return;
    }
    if (action.destructive) {
      host.sheet(Lang.get("react.client.controls.run.title", name(action)), Format.description(action.description),
          Lang.get("react.client.controls.run"), ButtonWeight.DESTRUCTIVE, () -> execute(action));
      return;
    }
    execute(action);
  }

  private void execute(ActionDescriptorDto action) {
    Map<String, Object> params = new LinkedHashMap<>();
    for (Field field : form(action)) {
      if (!field.blank() || field.required()) {
        params.put(field.key(), field.encoded());
      }
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("params", params);
    if (action.destructive) {
      body.put("confirm", Boolean.TRUE);
    }
    OperateApi.Resource<ControlBodies.Ticket> sent = host.api().send(RequestMethod.POST,
        ControlBodies.ACTIONS + "/" + ApiControlSource.encode(action.id) + "/execute", body,
        ControlBodies.Ticket.class);
    sending = Request.of(sent);
    ticketPath = null;
    ticket = null;
    host.track(sending, running, () -> {
      ControlBodies.Ticket value = sent.value();
      ControlBodies.Queued queued = value == null ? null : value.data();
      if (queued != null && queued.ticketId() != null) {
        ticketPath = ControlBodies.ACTIONS + "/tickets/" + ApiControlSource.encode(queued.ticketId());
        ticketAction = action.id;
      }
      sending = null;
    }, () -> sending = null);
  }

  /** The action's last ticket, null before one. */
  ControlBodies.TicketView ticket() {
    return ticket;
  }

  boolean ticketQueued() {
    return ticketPath != null;
  }

  boolean idle() {
    return sending == null;
  }

  String selected() {
    return selected;
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    if (run.mouse(event)) {
      return true;
    }
    if (editors.mouse(event)) {
      return true;
    }
    return rows.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return editors.scroll(mouseX, mouseY, amount) || rows.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (pane == PANE_INSPECTOR) {
      if (run.key(event)) {
        return true;
      }
      if (!editors.editing() && down(event) && event.key() == UiKeys.ENTER && event.control()) {
        run.activate();
        return true;
      }
      return editors.key(event);
    }
    return rows.key(event);
  }

  private static boolean down(UiKeyEvent event) {
    return event.action() != UiKeyEvent.Action.RELEASE;
  }

  @Override
  boolean character(int codePoint, int modifiers) {
    return editors.character(codePoint, modifiers);
  }

  @Override
  boolean back() {
    if (run.confirming()) {
      run.cancelConfirm();
      return true;
    }
    if (editors.editing()) {
      editors.stopEditing(false);
      return true;
    }
    return false;
  }

  @Override
  void navigate(List<String> rest, Route route) {
    selected = rest.isEmpty() ? null : rest.get(0);
  }

  @Override
  List<String> rest() {
    return selected == null ? List.of() : List.of(selected);
  }

  @Override
  List<String> crumbs() {
    ActionDescriptorDto action = action(selected);
    return selected == null ? List.of() : List.of(action == null ? Format.title(selected) : name(action));
  }

  @Override
  public void preview(String id) {
  }

  @Override
  public void commit(String id) {
    selected = id;
    run.cancelConfirm();
  }

  @Override
  public void flip(String id, boolean on) {
  }

  @Override
  public void commit(Field field, String text) {
    if (field.valid(text)) {
      field.draft(text);
      field.accepted();
    }
  }

  /** Presses RUN the way the mouse would, confirming inline; the sheet is answered by the caller. */
  boolean pressRun() {
    if (!run.enabled()) {
      return false;
    }
    run.activate();
    if (run.confirming()) {
      run.activate();
    }
    return true;
  }
}
