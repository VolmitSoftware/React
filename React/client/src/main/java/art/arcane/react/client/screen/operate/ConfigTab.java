package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.dto.ConfigSectionDto;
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

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** The server's global configuration by section, and the bundled presets. Admin only. */
public final class ConfigTab implements ConsoleTab {
  static final int PRESET = 1;
  static final int SECTION = 2;
  static final int APPLY = 3;
  static final int REVERT = 4;
  static final String[] PRESETS = {"off", "light", "balanced", "high"};
  static final long CONFIG_MS = 5000L;
  private static final int BAR_H = 16;
  private static final long NOTICE_MS = 4000L;
  private static final ConfigSectionDto[] NO_SECTIONS = new ConfigSectionDto[0];

  private final OperateApi api;
  private final Supplier<ClientRole> role;
  private final Hits hits = new Hits();
  private final ConfirmBox confirm = new ConfirmBox();
  private final FormView formView = new FormView();
  private final Map<String, Form> forms = new HashMap<>();
  private final Map<Form, String> counts = new HashMap<>();
  private final Map<String, String> titles = new HashMap<>();
  private final Fitter names = new Fitter();
  private final Fitter notes = new Fitter();
  private final String[] presetLabels = new String[PRESETS.length];
  private final String presetCaption = Lang.get("react.client.operate.config.preset");
  private final String applyLabel = Lang.get("react.client.operate.controls.apply");
  private final String revertLabel = Lang.get("react.client.operate.controls.revert");
  private final String adminOnly = Lang.get("react.client.operate.config.admin");
  private final String appliedText = Lang.get("react.client.operate.config.applied");
  private int x;
  private int y;
  private int w;
  private int h;
  private int section;
  private ConfigSectionDto[] shownSections;
  private OperateApi.Resource<?> pending;
  private int pendingKind;
  private String noticeText;
  private int noticeColor;
  private long noticeUntil;

  public ConfigTab() {
    this(new ClientOperateApi(), () -> ReactClient.session().role());
  }

  ConfigTab(OperateApi api, Supplier<ClientRole> role) {
    this.api = api;
    this.role = role;
    for (int index = 0; index < PRESETS.length; index++) {
      presetLabels[index] = Lang.get("react.client.operate.config.preset." + PRESETS[index]);
    }
  }

  @Override
  public String id() {
    return "config";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.config";
  }

  @Override
  public Glyph glyph() {
    return Glyph.CONFIG;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.ADMIN;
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

  /** No apply or preset is waiting for the server. */
  boolean idle() {
    return pending == null;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    hits.clear();
    Theme theme = context.theme();
    if (!Access.admin(role.get())) {
      draw.glyph(Glyph.LOCK, x, y + 2, 9, theme.sub());
      draw.text(adminOnly, x + 14, y + 2, theme.sub(), UiFont.BODY, true);
      return;
    }
    finishPending(context);
    int textY = Paint.textY(draw, y, BAR_H, UiFont.CAPTION);
    Paint.caption(draw, theme, presetCaption, x, textY);
    int presetX = x + draw.textWidth(presetCaption, UiFont.CAPTION, true) + 8;
    for (int index = 0; index < PRESETS.length; index++) {
      int presetW = Paint.buttonWidth(draw, presetLabels[index], null);
      Paint.button(draw, context, hits, presetX, y + 1, presetW, BAR_H - 2, presetLabels[index], null, pending == null,
          false, PRESET, index);
      presetX += presetW + 3;
    }
    if (noticeText != null && context.nowMs() < noticeUntil) {
      Paint.rightText(draw, notes.fit(draw, noticeText, x + w - presetX - 8, UiFont.CAPTION, false, context.style()),
          x + w, textY, noticeColor, UiFont.CAPTION, false);
    }
    context.skin().divider(draw, x, x + w, y + BAR_H + 2, theme);
    int top = y + BAR_H + 6;
    int bodyH = y + h - top;
    OperateApi.Resource<Bodies.Config> config = api.get(Bodies.CONFIG, Bodies.Config.class, CONFIG_MS);
    if (!Paint.state(draw, context, config, x, top, w, bodyH)) {
      confirm.render(draw, context, hits, x, y, w, h, notes);
      return;
    }
    ConfigSectionDto[] sections = sections(config.value());
    load(sections);
    if (sections.length == 0) {
      draw.text(Tokens.MISSING, x, top + 2, theme.sub(), UiFont.BODY);
      return;
    }
    section = Math.min(section, sections.length - 1);
    int listW = Math.min(130, w * 28 / 100);
    renderSections(draw, context, sections, top, listW, bodyH);
    int paneX = x + listW + 10;
    int paneW = x + w - paneX;
    draw.hairlineV(paneX - 5, top, top + bodyH, theme.dim());
    formView.form(forms.get(sections[section].name));
    int footerY = top + bodyH - Paint.BUTTON_H;
    formView.render(draw, context, hits, paneX, top, paneW, footerY - top - 4, true);
    boolean dirty = dirty();
    int applyW = Paint.buttonWidth(draw, applyLabel, Glyph.CHECK);
    int revertW = Paint.buttonWidth(draw, revertLabel, Glyph.RESET);
    Paint.button(draw, context, hits, paneX + paneW - applyW, footerY, applyW, Paint.BUTTON_H, applyLabel, Glyph.CHECK,
        dirty && valid() && pending == null, false, APPLY, 0);
    Paint.button(draw, context, hits, paneX + paneW - applyW - revertW - 4, footerY, revertW, Paint.BUTTON_H,
        revertLabel, Glyph.RESET, dirty, false, REVERT, 0);
    confirm.render(draw, context, hits, x, y, w, h, notes);
  }

  private void renderSections(UiDraw draw, RenderContext context, ConfigSectionDto[] sections, int top, int listW,
                              int bodyH) {
    Theme theme = context.theme();
    Style style = context.style();
    int rowH = style == Style.SLAB ? 18 : style == Style.STRIP ? 13 : 15;
    int gap = style == Style.SLAB ? 3 : 0;
    for (int index = 0; index < sections.length; index++) {
      int ry = top + index * (rowH + gap);
      if (ry + rowH > top + bodyH) {
        break;
      }
      boolean chosen = index == section;
      if (style == Style.SLAB) {
        context.skin().tile(draw, x, ry, listW, rowH, theme, 0);
      }
      if (chosen || Paint.hover(context, x, ry, listW, rowH)) {
        draw.fill(x, ry, x + listW, ry + rowH, chosen ? Tokens.alpha(theme.lineRgb(), 0.16F) : theme.faint());
      }
      Form form = forms.get(sections[index].name);
      if (form != null && form.dirty()) {
        draw.fill(x + 2, ry + rowH / 2 - 2, x + 5, ry + rowH / 2 + 1, theme.line());
      }
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      draw.text(names.fit(draw, titles.getOrDefault(sections[index].name, sections[index].name), listW - 30, UiFont.BODY, chosen, style), x + 8, ty, theme.text(),
          UiFont.BODY, chosen);
      Paint.rightText(draw, form == null ? Tokens.MISSING : countText(form), x + listW - 4, ty + 1, theme.sub(),
          UiFont.CAPTION, false);
      if (style == Style.STRIP) {
        draw.hairlineH(x, x + listW, ry + rowH - 1, theme.faint());
      }
      hits.add(x, ry, listW, rowH, SECTION, index);
    }
  }

  private String countText(Form form) {
    String text = counts.get(form);
    if (text == null) {
      text = Integer.toString(form.size());
      counts.put(form, text);
    }
    return text;
  }

  private void load(ConfigSectionDto[] sections) {
    if (sections == shownSections) {
      return;
    }
    shownSections = sections;
    for (ConfigSectionDto dto : sections) {
      titles.computeIfAbsent(dto.name, Format::title);
      Form form = forms.get(dto.name);
      if (form == null) {
        forms.put(dto.name, Form.nodes(dto.nodes));
      } else {
        form.reloadNodes(dto.nodes);
      }
    }
  }

  private static ConfigSectionDto[] sections(Bodies.Config config) {
    if (config == null || config.data() == null || config.data().sections() == null) {
      return NO_SECTIONS;
    }
    return config.data().sections();
  }

  private boolean dirty() {
    for (Form form : forms.values()) {
      if (form.dirty()) {
        return true;
      }
    }
    return false;
  }

  private boolean valid() {
    for (Form form : forms.values()) {
      if (!form.valid()) {
        return false;
      }
    }
    return true;
  }

  private void finishPending(RenderContext context) {
    if (pending == null || pending.state() == ApiHandle.State.LOADING || pending.state() == ApiHandle.State.IDLE) {
      return;
    }
    if (pending.state() == ApiHandle.State.READY) {
      if (pendingKind == APPLY) {
        for (Form form : forms.values()) {
          form.commit();
        }
      }
      Object value = pending.value();
      if (value instanceof Bodies.Config) {
        load(sections((Bodies.Config) value));
      }
      api.get(Bodies.CONFIG, Bodies.Config.class, CONFIG_MS).invalidate();
      noticeText = appliedText;
      noticeColor = Tokens.GOOD;
    } else {
      noticeText = Paint.statusText(pending.status());
      noticeColor = Tokens.BAD;
    }
    noticeUntil = context.nowMs() + NOTICE_MS;
    pending = null;
  }

  void act(int code, int arg) {
    if (formView.act(code, arg)) {
      return;
    }
    formView.blur();
    switch (code) {
      case PRESET:
        if (arg >= 0 && arg < PRESETS.length) {
          confirm.open(Lang.get("react.client.operate.config.preset.confirm", presetLabels[arg]), null,
              presetLabels[arg], PRESET, arg);
        }
        break;
      case SECTION:
        section = arg;
        break;
      case APPLY:
        apply();
        break;
      case REVERT:
        for (Form form : forms.values()) {
          form.revert();
        }
        break;
      default:
        break;
    }
  }

  private void apply() {
    if (!Access.admin(role.get()) || pending != null || !dirty() || !valid()) {
      return;
    }
    Map<String, Object> changes = new LinkedHashMap<>();
    ConfigSectionDto[] sections = shownSections == null ? NO_SECTIONS : shownSections;
    for (ConfigSectionDto dto : sections) {
      titles.computeIfAbsent(dto.name, Format::title);
      Form form = forms.get(dto.name);
      if (form != null) {
        changes.putAll(form.changes());
      }
    }
    pending = api.send(RequestMethod.PUT, Bodies.CONFIG, changes, Bodies.Config.class);
    pendingKind = APPLY;
  }

  private void preset(int index) {
    if (!Access.admin(role.get()) || pending != null) {
      return;
    }
    for (Form form : forms.values()) {
      form.revert();
    }
    pending = api.send(RequestMethod.POST, Bodies.CONFIG + "/preset/" + PRESETS[index], null, Bodies.Config.class);
    pendingKind = PRESET;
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
        preset(confirm.arg());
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
    return !confirm.isOpen() && formView.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    int answer = confirm.key(event);
    if (answer == ConfirmBox.OK) {
      confirm.close();
      preset(confirm.arg());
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
}
