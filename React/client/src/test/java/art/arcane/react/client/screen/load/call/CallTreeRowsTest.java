package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.ProfileDtos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CallTreeRowsTest {
  private static ProfileDtos.Tree tree() {
    return TraceApi.read("profiler-tree.json", TraceBodies.Tree.class).data();
  }

  @Test
  void flattensRootsAndOpensHeavyNodesOnly() {
    CallTreeRows rows = new CallTreeRows();
    ProfileDtos.Tree tree = tree();
    rows.tree(tree);
    assertEquals(tree.samples(), rows.samples());
    int roots = 0;
    for (CallTreeRows.Row row : rows.rows()) {
      if (row.depth == 0) {
        roots++;
      }
      if (row.expanded) {
        assertTrue(row.node.total() >= CallTreeRows.AUTO_EXPAND_SHARE * tree.samples());
      }
      if (row.depth > 0) {
        assertTrue(row.depth <= CallTreeRows.AUTO_EXPAND_DEPTH);
      }
    }
    assertEquals(tree.roots().size(), roots);
    assertTrue(rows.size() > roots, "the heaviest thread opens by itself");
  }

  @Test
  void childrenFollowTheirParentAndConnectorsTrackSiblings() {
    CallTreeRows rows = new CallTreeRows();
    rows.tree(tree());
    for (int index = 1; index < rows.size(); index++) {
      CallTreeRows.Row row = rows.row(index);
      CallTreeRows.Row previous = rows.row(index - 1);
      assertTrue(row.depth <= previous.depth + 1);
      if (row.depth == previous.depth + 1) {
        assertTrue(previous.expanded);
        assertEquals(previous.node.children().get(0), row.node);
      }
    }
    CallTreeRows.Row firstRoot = rows.row(0);
    assertFalse(firstRoot.last);
    CallTreeRows.Row child = rows.row(1);
    assertEquals(1, child.depth);
    assertFalse(child.continuesAt(1));
  }

  @Test
  void toggleSurvivesAFreshTreeFromTheServer() {
    CallTreeRows rows = new CallTreeRows();
    rows.tree(tree());
    int openRoot = -1;
    for (int index = 0; index < rows.size(); index++) {
      if (rows.row(index).expanded) {
        openRoot = index;
        break;
      }
    }
    String key = rows.row(openRoot).key;
    int before = rows.size();
    rows.toggle(openRoot);
    assertFalse(rows.row(openRoot).expanded);
    assertTrue(rows.size() < before);
    rows.tree(tree());
    assertEquals(key, rows.row(openRoot).key);
    assertFalse(rows.row(openRoot).expanded, "expansion is kept by path, not by node identity");
    rows.toggle(openRoot);
    assertEquals(before, rows.size());
  }

  @Test
  void ownerFilterKeepsOnlyPathsThroughThatOwner() {
    CallTreeRows rows = new CallTreeRows();
    rows.tree(tree());
    rows.owner("React");
    assertTrue(rows.size() > 0);
    List<CallTreeRows.Row> roots = new ArrayList<>();
    for (CallTreeRows.Row row : rows.rows()) {
      if (row.depth == 0) {
        roots.add(row);
      }
    }
    for (CallTreeRows.Row root : roots) {
      assertTrue(holds(root.node, "React"), root.node.method());
    }
    rows.owner(null);
    assertEquals(tree().roots().size(), countRoots(rows));
  }

  @Test
  void flameBarsNestInsideTheirParents() {
    FlameLayout flame = new FlameLayout((String owner) -> "minecraft".equals(owner) ? 0 : -1);
    flame.tree(tree(), 12);
    assertTrue(flame.size() > 0);
    float rowZero = 0.0F;
    for (int index = 0; index < flame.size(); index++) {
      FlameLayout.Bar bar = flame.bar(index);
      assertTrue(bar.width >= FlameLayout.MIN_WIDTH);
      assertTrue(bar.start >= 0.0F && bar.start + bar.width <= 1.0001F);
      assertTrue(bar.row < 12);
      if (bar.row == 0) {
        rowZero += bar.width;
      }
    }
    assertEquals(1.0F, rowZero, 0.01F);
    int deep = -1;
    for (int index = 0; index < flame.size(); index++) {
      if (flame.bar(index).row == 2) {
        deep = index;
        break;
      }
    }
    flame.focus(deep);
    assertTrue(flame.focused());
    assertEquals(0, flame.bar(0).row);
    assertEquals(1.0F, flame.bar(0).width, 0.0001F);
    flame.focus(-1);
    assertFalse(flame.focused());
  }

  private static int countRoots(CallTreeRows rows) {
    int roots = 0;
    for (CallTreeRows.Row row : rows.rows()) {
      if (row.depth == 0) {
        roots++;
      }
    }
    return roots;
  }

  private static boolean holds(ProfileDtos.Node node, String owner) {
    if (owner.equals(node.owner())) {
      return true;
    }
    for (ProfileDtos.Node child : node.children()) {
      if (holds(child, owner)) {
        return true;
      }
    }
    return false;
  }
}
