package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.screen.Memory;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.kit.FocusChain;
import art.arcane.react.client.ui.kit.Slip;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A console shell for one dimension: routes go straight back to it and are recorded. */
final class TraceHost implements PlaceHost {
  final List<Route> routes = new ArrayList<>();
  private final Slip slip = new Slip();
  private final FocusChain focus = new FocusChain();
  private final Memory memory = new Memory();
  private final ClientSession session = new ClientSession();
  private CallDimension dimension;

  void dimension(CallDimension value) {
    dimension = value;
  }

  @Override
  public void go(Route route) {
    routes.add(route);
    if (dimension != null) {
      dimension.navigate(route);
    }
  }

  @Override
  public void palette(String kindFilter, Consumer<PaletteEntry> onPick) {
  }

  @Override
  public Slip slip() {
    return slip;
  }

  @Override
  public FocusChain focus() {
    return focus;
  }

  @Override
  public Memory memory() {
    return memory;
  }

  @Override
  public ClientSession session() {
    return session;
  }

  @Override
  public void closeConsole() {
  }
}
