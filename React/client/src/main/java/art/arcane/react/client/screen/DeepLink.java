package art.arcane.react.client.screen;

/**
 * Where a server menu lands in the console: each MENU view opens the CONTROLS pane that serves it
 * ({@code /react config gui}, {@code /react config monitor}, {@code /react language}). Open the route with
 * {@link ConsoleScreen#open(Route)}, which navigates a console already on display.
 */
public final class DeepLink {
  public static final String SETTINGS_ROOT = "settings.root";
  public static final String SETTINGS_INDEX = "settings.index";
  public static final String SETTINGS_FIELDS = "settings.fields";
  public static final String LANGUAGE = "language";
  private static final String MONITOR = "monitor.";
  private static final String MONITOR_GROUPS = "monitor.groups";

  private DeepLink() {
  }

  /**
   * The route of server menu view {@code view}. {@code path} is the settings path the server opened (empty at the
   * root) and {@code scope} the language menu's scope; either may be null.
   */
  public static Route menu(String view, String path, String scope) {
    String name = view == null ? "" : view;
    if (name.equals(SETTINGS_ROOT)) {
      return Route.of("controls", "server");
    }
    if (name.equals(SETTINGS_INDEX) || name.equals(SETTINGS_FIELDS)) {
      Route route = Route.of("controls", "features");
      return path == null || path.isBlank() ? route : route.with("path", path);
    }
    if (name.startsWith(MONITOR)) {
      Route route = Route.of("controls", "client", "monitor");
      return name.equals(MONITOR_GROUPS) ? route : route.with("view", name.substring(MONITOR.length()));
    }
    if (name.equals(LANGUAGE)) {
      Route route = Route.of("controls", "client", "language");
      return scope == null || scope.isBlank() ? route : route.with("scope", scope);
    }
    return Route.of("controls", "server", "menu");
  }
}
