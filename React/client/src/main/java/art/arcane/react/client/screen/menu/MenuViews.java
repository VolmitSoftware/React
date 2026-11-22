package art.arcane.react.client.screen.menu;

/** The view for each server menu screen kind. */
final class MenuViews {
  private MenuViews() {
  }

  static MenuView create(String view) {
    switch (view) {
      case "settings.root":
        return new SettingsHomeView();
      case "settings.index":
        return new EntryListView();
      case "settings.fields":
        return new FieldListView();
      case "monitor.groups":
        return new GroupListView();
      case "monitor.group":
        return new GroupEditView();
      case "monitor.picker":
        return new SamplerPickerView();
      case "monitor.color":
        return new ColorView();
      case "language":
        return new LanguageView();
      default:
        return new TileListView();
    }
  }
}
