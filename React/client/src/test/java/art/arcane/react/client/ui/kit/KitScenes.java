package art.arcane.react.client.ui.kit;

import art.arcane.react.client.testing.Scene;
import art.arcane.react.client.testing.SceneSet;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.Tokens;

import java.util.ArrayList;
import java.util.List;

/** The kit laid out in the three-pane split at each width class, and the full state gallery, for the parity check. */
public final class KitScenes implements SceneSet {
  @Override
  public List<Scene> scenes() {
    return List.of(new Scene("kit-wide", 640, 360, () -> split(640)), new Scene("kit-regular", 480, 300, () -> split(480)),
        new Scene("kit-compact", 320, 180, () -> split(320)),
        new Scene("kit-gallery", KitGallery.WIDTH, KitGallery.HEIGHT, () -> new KitGallery(Motion.now()).components()));
  }

  private static List<Component> split(int width) {
    Columns columns = new Columns();
    int frameW = width - 2 * Tokens.FRAME_INSET;
    columns.bounds(Tokens.FRAME_INSET + Tokens.PAD, 60, frameW - 2 * Tokens.PAD, 200, frameW);
    List<Component> out = new ArrayList<>();
    Columns.Split split = Columns.Split.NAV_STAGE_INSPECTOR;
    Pane nav = new Pane(PaneRole.NAV, true);
    nav.title("Owners");
    nav.meta("68.4 ms/s");
    nav.bounds(columns.paneX(split, 0), columns.y(), columns.paneW(split, 0), columns.h());
    out.add(nav);
    Pane stage = new Pane(PaneRole.STAGE, false);
    stage.title("Minecraft");
    stage.bounds(columns.paneX(split, 1), columns.y(), columns.paneW(split, 1), columns.h());
    out.add(stage);
    Inspector<String> inspector = new Inspector<>(true);
    inspector.title("Iris");
    inspector.bounds(columns.paneX(split, 2), columns.y(), columns.paneW(split, 2), columns.h());
    out.add(inspector);
    Segments segments = new Segments(List.of("All", "Entities", "Blocks", "Events"), (int index) -> {
    });
    segments.bounds(stage.bodyX(), stage.bodyY(), stage.bodyW(), Tokens.ROW);
    out.add(segments);
    Toggle toggle = new Toggle("Dynamic activation range", true, (Boolean on) -> {
    });
    toggle.bounds(stage.bodyX(), stage.bodyY() + Tokens.ROW, stage.bodyW(), Tokens.ROW_CONTROL);
    out.add(toggle);
    Metric metric = new Metric("Cost");
    metric.value("18.9", "ms/s");
    metric.bounds(stage.bodyX(), stage.bodyY() + Tokens.ROW + Tokens.ROW_CONTROL, stage.bodyW(), Tokens.ROW);
    out.add(metric);
    Button button = new Button("Profile", null, () -> {
    });
    button.bounds(nav.x() + Tokens.GRID, nav.footY(), Reserve.text("Profile") + 2 * Tokens.PAD, Tokens.ROW_CONTROL);
    out.add(button);
    Breadcrumbs crumbs = new Breadcrumbs((int index) -> {
    });
    crumbs.crumbs(List.of("LOAD", "Owner", "Minecraft"));
    crumbs.bounds(columns.x(), columns.y() - Tokens.CONTEXT, columns.w() / 2, Tokens.CONTEXT);
    out.add(crumbs);
    return out;
  }
}
