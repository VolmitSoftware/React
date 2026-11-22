package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.api.web.dto.ControlItemDto;
import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.ClientOperateApi;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Features and tweaks with their toggles and knobs, and actions with parameters and live ticket progress. */
public final class ControlsTab implements ConsoleTab {
  static final int SECTION = 1;
  static final int SELECT = 2;
  static final int TOGGLE = 3;
  static final int APPLY = 4;
  static final int REVERT = 5;
  static final int RUN = 6;
  static final long LIST_MS = 5000L;
  static final long TICKET_MS = 500L;
  private static final int BAR_H = 16;
  private static final int SCROLL_STEP = 24;
  private static final long NOTICE_MS = 4000L;
  private static final ControlItemDto[] NO_ITEMS = new ControlItemDto[0];
  private static final ActionDescriptorDto[] NO_ACTIONS = new ActionDescriptorDto[0];

  private final OperateApi api;
  private final Supplier<ClientRole> role;
  private final Hits hits = new Hits();
  private final ConfirmBox confirm = new ConfirmBox();
  private final FormView formView = new FormView();
  private final Fitter names = new Fitter();
  private final Fitter details = new Fitter();
  private final Fitter notes = new Fitter();
  private final String[] sectionLabels = new String[Section.values().length];
  private final String applyLabel = Lang.get("react.client.operate.controls.apply");
  private final String revertLabel = Lang.get("react.client.operate.controls.revert");
  private final String runLabel = Lang.get("react.client.operate.controls.run");
  private final String noKnobs = Lang.get("react.client.operate.controls.noknobs");
  private final String destructiveLabel = Lang.get("react.client.operate.controls.destructive");
  private final String nameCaption = Lang.get("react.client.operate.controls.col.name");
  private final String categoryCaption = Lang.get("react.client.operate.controls.col.category");
  private final String onCaption = Lang.get("react.client.operate.controls.col.on");
  private int x;
  private int y;
  private int w;
  private int h;
  private Section section = Section.FEATURES;
  private final String[] selectedIds = new String[Section.values().length];
  private int listScroll;
  private int listContent;
  private int listX;
  private int listY;
  private int listW;
  private int listH;
  private Object formSource;
  private Object descriptionSource;
  private String descriptionText = "";
  private String formId;
  private OperateApi.Resource<?> pending;
  private Section pendingSection;
  private int pendingKind;
  private String pendingId;
  private boolean pendingValue;
  private String ticketPath;
  private Bodies.TicketView ticket;
  private String ticketState = "";
  private String noticeText;
  private int noticeColor;
  private long noticeUntil;

  public ControlsTab() {
    this(new ClientOperateApi(), () -> ReactClient.session().role());
  }

  ControlsTab(OperateApi api, Supplier<ClientRole> role) {
    this.api = api;
    this.role = role;
    for (Section value : Section.values()) {
      sectionLabels[value.ordinal()] = Lang.get("react.client.operate.controls." + value.id);
    }
  }

  @Override
  public String id() {
    return "controls";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.controls";
  }

  @Override
  public Glyph glyph() {
    return Glyph.TWEAK;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
  }

  Form form() {
    return formView.form();
  }

  Bodies.TicketView ticket() {
    return ticket;
  }

  /** No toggle, apply or run is waiting for the server. */
  boolean idle() {
    return pending == null;
  }

  /** The id of the item or action the editor pane shows, null before the first render. */
  String formId() {
    return formId;
  }

  /** The last refusal shown in the bar, or null. */
  String notice() {
    return noticeText;
  }

  boolean ticketQueued() {
    return ticketPath != null;
  }

  /** The cached list of {@code value}, null until it loaded. */
  ControlItemDto[] listed(Section value) {
    OperateApi.Resource<Bodies.Controls> resource = api.get(value.path, Bodies.Controls.class, LIST_MS);
    return resource.value() == null ? null : controls(value);
  }

  ActionDescriptorDto[] listedActions() {
    OperateApi.Resource<Bodies.Actions> resource = api.get(Bodies.ACTIONS, Bodies.Actions.class, LIST_MS);
    return resource.value() == null ? null : actions();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    hits.clear();
    Theme theme = context.theme();
    finishPending(context);
    int tabX = x;
    for (Section value : Section.values()) {
      int tabW = Paint.buttonWidth(draw, sectionLabels[value.ordinal()], value.glyph) + 4;
      Paint.tab(draw, context, hits, tabX, y, tabW, BAR_H, sectionLabels[value.ordinal()], value.glyph, value == section,
          SECTION, value.ordinal());
      tabX += tabW + 2;
    }
    if (noticeText != null && context.nowMs() < noticeUntil) {
      Paint.rightText(draw, notes.fit(draw, noticeText, x + w - tabX - 8, UiFont.CAPTION, false, context.style()),
          x + w, Paint.textY(draw, y, BAR_H, UiFont.CAPTION), noticeColor, UiFont.CAPTION, false);
    }
    context.skin().divider(draw, x, x + w, y + BAR_H + 2, theme);
    int top = y + BAR_H + 6;
    int bodyH = y + h - top;
    listX = x;
    listY = top;
    listW = w * 42 / 100;
    listH = bodyH;
    int paneX = x + listW + 10;
    int paneW = x + w - paneX;
    if (section == Section.ACTIONS) {
      OperateApi.Resource<Bodies.Actions> actions = api.get(Bodies.ACTIONS, Bodies.Actions.class, LIST_MS);
      if (!Paint.state(draw, context, actions, listX, top, listW, bodyH)) {
        return;
      }
      ActionDescriptorDto[] items = actions.value().data() == null ? NO_ACTIONS : actions.value().data();
      int selected = renderActionList(draw, context, items);
      draw.hairlineV(paneX - 5, top, top + bodyH, theme.dim());
      if (selected >= 0) {
        renderActionPane(draw, context, items[selected], paneX, top, paneW, bodyH);
      }
    } else {
      OperateApi.Resource<Bodies.Controls> controls = api.get(section.path, Bodies.Controls.class, LIST_MS);
      if (!Paint.state(draw, context, controls, listX, top, listW, bodyH)) {
        return;
      }
      ControlItemDto[] items = controls.value().data() == null ? NO_ITEMS : controls.value().data();
      int selected = renderControlList(draw, context, items);
      draw.hairlineV(paneX - 5, top, top + bodyH, theme.dim());
      if (selected >= 0) {
        renderControlPane(draw, context, items[selected], paneX, top, paneW, bodyH);
      }
    }
    confirm.render(draw, context, hits, x, y, w, h, notes);
  }

  private int renderControlList(UiDraw draw, RenderContext context, ControlItemDto[] items) {
    Theme theme = context.theme();
    Style style = context.style();
    String selectedId = selectedIds[section.ordinal()];
    int selected = indexOf(items, selectedId);
    if (selected < 0 && items.length > 0) {
      selected = 0;
      selectedIds[section.ordinal()] = items[0].id;
    }
    boolean operate = Access.operate(role.get());
    int rowH = style == Style.SLAB ? 24 : style == Style.STRIP ? 13 : 15;
    int gap = style == Style.SLAB ? 3 : 0;
    int rowsTop = listY;
    if (style == Style.STRIP) {
      Paint.caption(draw, theme, nameCaption, listX, listY);
      Paint.caption(draw, theme, categoryCaption, listX + listW * 55 / 100, listY);
      Paint.rightText(draw, onCaption, listX + listW, listY, theme.sub(), UiFont.CAPTION, true);
      context.skin().divider(draw, listX, listX + listW, listY + 9, theme);
      rowsTop += 11;
    }
    draw.pushScissor(listX, rowsTop, listX + listW, listY + listH);
    for (int index = 0; index < items.length; index++) {
      ControlItemDto item = items[index];
      int ry = rowsTop + index * (rowH + gap) - listScroll;
      if (ry + rowH < rowsTop || ry > listY + listH) {
        continue;
      }
      boolean chosen = index == selected;
      if (style == Style.SLAB) {
        context.skin().tile(draw, listX, ry, listW, rowH, theme, 0);
      }
      if (chosen || Paint.hover(context, listX, ry, listW, rowH)) {
        draw.fill(listX, ry, listX + listW, ry + rowH, chosen ? Tokens.alpha(theme.lineRgb(), 0.16F) : theme.faint());
      }
      hits.add(listX, Math.max(ry, rowsTop), listW - Paint.SWITCH_W - 8, rowH, SELECT, index);
      boolean on = pending != null && pendingKind == TOGGLE && item.id.equals(pendingId) ? pendingValue : item.enabled;
      int switchX = listX + listW - Paint.SWITCH_W - 4;
      Paint.toggle(draw, context, hits, switchX, ry + (rowH - Paint.SWITCH_H) / 2, on, operate && pending == null,
          TOGGLE, index);
      int pad = style == Style.SLAB ? 5 : 2;
      String name = item.name == null ? item.id : item.name;
      if (style == Style.SLAB) {
        draw.text(names.fit(draw, name, listW - 40, UiFont.BODY, true, style), listX + pad, ry + 3, theme.text(),
            UiFont.BODY, true);
        draw.text(details.fit(draw, category(item), listW - 40, UiFont.CAPTION, false, style), listX + pad, ry + 14,
            theme.sub(), UiFont.CAPTION);
      } else {
        int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
        int categoryX = listX + listW * 55 / 100;
        draw.text(names.fit(draw, name, categoryX - listX - 8, UiFont.BODY, chosen, style), listX + pad, ty,
            theme.text(), UiFont.BODY, chosen);
        draw.text(details.fit(draw, category(item), switchX - categoryX - 6, UiFont.CAPTION, false, style), categoryX,
            ty + 1, theme.sub(), UiFont.CAPTION);
        if (style == Style.STRIP) {
          draw.hairlineH(listX, listX + listW, ry + rowH - 1, theme.faint());
        }
      }
    }
    draw.popScissor();
    listContent = rowsTop - listY + items.length * (rowH + gap);
    return selected;
  }

  private int renderActionList(UiDraw draw, RenderContext context, ActionDescriptorDto[] items) {
    Theme theme = context.theme();
    Style style = context.style();
    String selectedId = selectedIds[section.ordinal()];
    int selected = -1;
    for (int index = 0; index < items.length; index++) {
      if (items[index].id.equals(selectedId)) {
        selected = index;
      }
    }
    if (selected < 0 && items.length > 0) {
      selected = 0;
      selectedIds[section.ordinal()] = items[0].id;
    }
    int rowH = style == Style.SLAB ? 18 : style == Style.STRIP ? 13 : 15;
    int gap = style == Style.SLAB ? 3 : 0;
    draw.pushScissor(listX, listY, listX + listW, listY + listH);
    for (int index = 0; index < items.length; index++) {
      ActionDescriptorDto item = items[index];
      int ry = listY + index * (rowH + gap) - listScroll;
      if (ry + rowH < listY || ry > listY + listH) {
        continue;
      }
      boolean chosen = index == selected;
      if (style == Style.SLAB) {
        context.skin().tile(draw, listX, ry, listW, rowH, theme, item.destructive ? Tokens.WARN : 0);
      }
      if (chosen || Paint.hover(context, listX, ry, listW, rowH)) {
        draw.fill(listX, ry, listX + listW, ry + rowH, chosen ? Tokens.alpha(theme.lineRgb(), 0.16F) : theme.faint());
      }
      hits.add(listX, Math.max(ry, listY), listW, rowH, SELECT, index);
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      draw.glyph(Glyph.ACTION, listX + 3, ry + (rowH - 7) / 2, 7, theme.sub());
      draw.text(names.fit(draw, item.name == null ? item.id : item.name, listW - 30, UiFont.BODY, chosen, style),
          listX + 14, ty, theme.text(), UiFont.BODY, chosen);
      if (item.destructive) {
        draw.glyph(Glyph.WARN, listX + listW - 12, ry + (rowH - 8) / 2, 8, Tokens.WARN);
      }
      if (style == Style.STRIP) {
        draw.hairlineH(listX, listX + listW, ry + rowH - 1, theme.faint());
      }
    }
    draw.popScissor();
    listContent = items.length * (rowH + gap);
    return selected;
  }

  private void renderControlPane(UiDraw draw, RenderContext context, ControlItemDto item, int px, int py, int pw,
                                 int ph) {
    Theme theme = context.theme();
    if (item != formSource) {
      if (!item.id.equals(formId)) {
        formView.form(Form.knobs(item.knobs));
        formId = item.id;
      } else {
        formView.form().reload(item.knobs);
      }
      formSource = item;
    }
    draw.text(names.fit(draw, item.name == null ? item.id : item.name, pw, UiFont.TITLE, true, context.style()), px, py,
        theme.text(), UiFont.TITLE, true);
    String description = description(item, item.description);
    if (!description.isEmpty()) {
      draw.text(details.fit(draw, description, pw, UiFont.CAPTION, false, context.style()), px, py + 15, theme.sub(),
          UiFont.CAPTION);
    }
    int formY = description.isEmpty() ? py + 18 : py + 28;
    int footerY = py + ph - Paint.BUTTON_H;
    Form form = formView.form();
    if (form.size() == 0) {
      draw.text(noKnobs, px, formY + 2, theme.sub(), UiFont.BODY);
      return;
    }
    boolean operate = Access.operate(role.get());
    formView.render(draw, context, hits, px, formY, pw, footerY - formY - 4, operate);
    if (!operate) {
      return;
    }
    int applyW = Paint.buttonWidth(draw, applyLabel, Glyph.CHECK);
    int revertW = Paint.buttonWidth(draw, revertLabel, Glyph.RESET);
    boolean dirty = form.dirty();
    Paint.button(draw, context, hits, px + pw - applyW, footerY, applyW, Paint.BUTTON_H, applyLabel, Glyph.CHECK,
        dirty && form.valid() && pending == null, false, APPLY, 0);
    Paint.button(draw, context, hits, px + pw - applyW - revertW - 4, footerY, revertW, Paint.BUTTON_H, revertLabel,
        Glyph.RESET, dirty, false, REVERT, 0);
  }

  /** The shown description of {@code source}, worked out once per item. */
  private String description(Object source, String raw) {
    if (source != descriptionSource) {
      descriptionSource = source;
      descriptionText = Format.description(raw);
    }
    return descriptionText;
  }

  private void renderActionPane(UiDraw draw, RenderContext context, ActionDescriptorDto action, int px, int py, int pw,
                                int ph) {
    Theme theme = context.theme();
    if (!action.id.equals(formId)) {
      formView.form(Form.params(action.params));
      formId = action.id;
      formSource = action;
    }
    draw.text(names.fit(draw, action.name == null ? action.id : action.name, pw, UiFont.TITLE, true, context.style()),
        px, py, theme.text(), UiFont.TITLE, true);
    int detailY = py + 15;
    if (action.destructive) {
      draw.glyph(Glyph.WARN, px, detailY, 7, Tokens.WARN);
      draw.text(destructiveLabel, px + 10, detailY, Tokens.WARN, UiFont.CAPTION, true);
      detailY += 10;
    }
    String description = description(action, action.description);
    if (!description.isEmpty()) {
      draw.text(details.fit(draw, description, pw, UiFont.CAPTION, false, context.style()), px, detailY, theme.sub(),
          UiFont.CAPTION);
    }
    int formY = description.isEmpty() ? detailY + 3 : detailY + 13;
    int footerY = py + ph - Paint.BUTTON_H;
    boolean allowed = Access.run(role.get(), action);
    Form form = formView.form();
    if (form.size() > 0) {
      formView.render(draw, context, hits, px, formY, pw, footerY - formY - 4, allowed);
    }
    int runW = Paint.buttonWidth(draw, runLabel, Glyph.PLAY);
    renderTicket(draw, context, px, footerY, pw - runW - 8, Paint.BUTTON_H);
    boolean running = ticketPath != null && (ticket == null || !ticket.finished());
    Paint.button(draw, context, hits, px + pw - runW, footerY, runW, Paint.BUTTON_H, runLabel, Glyph.PLAY,
        allowed && form.valid() && pending == null && !running, false, RUN, 0);
  }

  private void renderTicket(UiDraw draw, RenderContext context, int tx, int ty, int tw, int th) {
    if (ticketPath == null) {
      return;
    }
    Theme theme = context.theme();
    if (ticket == null || !ticket.finished()) {
      OperateApi.Resource<Bodies.TicketView> resource = api.get(ticketPath, Bodies.TicketView.class, TICKET_MS);
      if (resource.value() != null && resource.value() != ticket) {
        ticket = resource.value();
        ticketState = Lang.get("react.client.operate.controls.ticket." + ticket.state());
      } else if (resource.value() == null && resource.state() == ApiHandle.State.ERROR) {
        Paint.error(draw, context, resource.status(), tx, Paint.textY(draw, ty, th, UiFont.CAPTION));
        return;
      }
    }
    int textY = Paint.textY(draw, ty, th, UiFont.CAPTION);
    if (ticket == null || !ticket.finished()) {
      Paint.loading(draw, context, tx, ty + th - 1, tw);
    }
    if (ticket == null) {
      return;
    }
    int color = ticket.failed() ? Tokens.BAD : ticket.finished() ? Tokens.GOOD : theme.sub();
    draw.glyph(ticket.failed() ? Glyph.BAD : ticket.finished() ? Glyph.GOOD : Glyph.PLAY, tx, textY, 7, color);
    draw.text(ticketState, tx + 10, textY, color, UiFont.CAPTION, true);
    int messageX = tx + 14 + draw.textWidth(ticketState, UiFont.CAPTION, true);
    if (ticket.message() != null) {
      draw.text(notes.fit(draw, ticket.message(), tx + tw - messageX, UiFont.CAPTION, false, context.style()), messageX,
          textY, theme.sub(), UiFont.CAPTION);
    }
  }

  private void finishPending(RenderContext context) {
    if (pending == null || pending.state() == ApiHandle.State.LOADING || pending.state() == ApiHandle.State.IDLE) {
      return;
    }
    if (pending.state() == ApiHandle.State.READY) {
      if (pendingKind == RUN) {
        Object value = pending.value();
        Bodies.Queued queued = value instanceof Bodies.Ticket ? ((Bodies.Ticket) value).data() : null;
        if (queued != null && queued.ticketId() != null) {
          ticketPath = Bodies.ACTIONS + "/tickets/" + URLEncoder.encode(queued.ticketId(), StandardCharsets.UTF_8);
          ticket = null;
        }
      } else {
        if (pendingKind == APPLY && pendingId != null && pendingId.equals(formId)) {
          formView.form().commit();
        }
        api.get(pendingSection.path, Bodies.Controls.class, LIST_MS).invalidate();
      }
    } else {
      noticeText = Paint.statusText(pending.status());
      noticeColor = Tokens.BAD;
      noticeUntil = context.nowMs() + NOTICE_MS;
    }
    pending = null;
  }

  void act(int code, int arg) {
    if (formView.act(code, arg)) {
      return;
    }
    formView.blur();
    switch (code) {
      case SECTION:
        section = Section.values()[arg];
        listScroll = 0;
        formId = null;
        formSource = null;
        break;
      case SELECT:
        selectRow(arg);
        break;
      case TOGGLE:
        toggle(arg);
        break;
      case REVERT:
        formView.form().revert();
        break;
      case APPLY:
        apply();
        break;
      case RUN:
        run(false);
        break;
      default:
        break;
    }
  }

  private void selectRow(int index) {
    if (section == Section.ACTIONS) {
      ActionDescriptorDto[] items = actions();
      if (index >= 0 && index < items.length) {
        selectedIds[section.ordinal()] = items[index].id;
      }
      return;
    }
    ControlItemDto[] items = controls(section);
    if (index >= 0 && index < items.length) {
      selectedIds[section.ordinal()] = items[index].id;
    }
  }

  private void toggle(int index) {
    ControlItemDto[] items = controls(section);
    if (index < 0 || index >= items.length || !Access.operate(role.get()) || pending != null) {
      return;
    }
    ControlItemDto item = items[index];
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("enabled", !item.enabled);
    pending = api.send(RequestMethod.PUT, section.path + "/" + encode(item.id), body, Bodies.Control.class);
    pendingSection = section;
    pendingKind = TOGGLE;
    pendingId = item.id;
    pendingValue = !item.enabled;
  }

  private void apply() {
    Form form = formView.form();
    if (section == Section.ACTIONS || formId == null || !form.dirty() || !form.valid() || !Access.operate(role.get())
        || pending != null) {
      return;
    }
    pending = api.send(RequestMethod.PUT, section.path + "/" + encode(formId) + "/config", form.changes(),
        Bodies.Control.class);
    pendingSection = section;
    pendingKind = APPLY;
    pendingId = formId;
  }

  private void run(boolean confirmed) {
    ActionDescriptorDto action = selectedAction();
    Form form = formView.form();
    if (action == null || !Access.run(role.get(), action) || !form.valid() || pending != null) {
      return;
    }
    if (action.destructive && !confirmed) {
      confirm.open(Lang.get("react.client.operate.controls.run.confirm", action.name == null ? action.id : action.name),
          description(action, action.description), runLabel, RUN, 0);
      return;
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("params", form.values());
    if (action.destructive) {
      body.put("confirm", Boolean.TRUE);
    }
    pending = api.send(RequestMethod.POST, Bodies.ACTIONS + "/" + encode(action.id) + "/execute", body,
        Bodies.Ticket.class);
    pendingSection = Section.ACTIONS;
    pendingKind = RUN;
    pendingId = action.id;
    ticketPath = null;
    ticket = null;
  }

  private ActionDescriptorDto selectedAction() {
    String id = selectedIds[Section.ACTIONS.ordinal()];
    for (ActionDescriptorDto action : actions()) {
      if (action.id.equals(id)) {
        return action;
      }
    }
    return null;
  }

  private ControlItemDto[] controls(Section value) {
    OperateApi.Resource<Bodies.Controls> resource = api.get(value.path, Bodies.Controls.class, LIST_MS);
    return resource.value() == null || resource.value().data() == null ? NO_ITEMS : resource.value().data();
  }

  private ActionDescriptorDto[] actions() {
    OperateApi.Resource<Bodies.Actions> resource = api.get(Bodies.ACTIONS, Bodies.Actions.class, LIST_MS);
    return resource.value() == null || resource.value().data() == null ? NO_ACTIONS : resource.value().data();
  }

  private static int indexOf(ControlItemDto[] items, String id) {
    for (int index = 0; index < items.length; index++) {
      if (items[index].id.equals(id)) {
        return index;
      }
    }
    return -1;
  }

  private static String category(ControlItemDto item) {
    return item.category == null ? "" : item.category;
  }

  private static String encode(String id) {
    return URLEncoder.encode(id, StandardCharsets.UTF_8);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return confirm.isOpen();
    }
    int hit = hits.find(event.x(), event.y());
    if (confirm.isOpen()) {
      int code = hit == Hits.NONE ? Hits.NONE : hits.code(hit);
      if (code == ConfirmBox.OK) {
        confirm.close();
        run(true);
      } else if (code == ConfirmBox.CANCEL) {
        confirm.close();
      }
      return true;
    }
    if (hit == Hits.NONE) {
      formView.blur();
      return false;
    }
    act(hits.code(hit), hits.arg(hit));
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (confirm.isOpen()) {
      return false;
    }
    if (formView.scroll(mouseX, mouseY, amount)) {
      return true;
    }
    if (mouseX < listX || mouseY < listY || mouseX >= listX + listW || mouseY >= listY + listH) {
      return false;
    }
    int max = Math.max(0, listContent - listH + 8);
    listScroll = Math.max(0, Math.min(max, listScroll - (int) Math.round(amount * SCROLL_STEP)));
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    int answer = confirm.key(event);
    if (answer == ConfirmBox.OK) {
      confirm.close();
      run(true);
      return true;
    }
    if (answer == ConfirmBox.CANCEL) {
      confirm.close();
      return true;
    }
    return confirm.isOpen() || formView.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return !confirm.isOpen() && formView.character(codePoint);
  }

  Hits hits() {
    return hits;
  }

  enum Section {
    FEATURES("features", Bodies.FEATURES, Glyph.FEATURE),
    TWEAKS("tweaks", Bodies.TWEAKS, Glyph.TWEAK),
    ACTIONS("actions", Bodies.ACTIONS, Glyph.ACTION);

    final String id;
    final String path;
    final Glyph glyph;

    Section(String id, String path, Glyph glyph) {
      this.id = id;
      this.path = path;
      this.glyph = glyph;
    }
  }
}
