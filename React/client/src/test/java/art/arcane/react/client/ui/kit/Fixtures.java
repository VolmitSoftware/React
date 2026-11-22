package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

/** Sample data for offscreen shots, taken from the reference mockups. Never shown on a live screen. */
final class Fixtures {
  static final String[] OWNERS = {"Minecraft", "Create", "Applied Energistics 2", "Mekanism", "React", "Other"};
  static final String[] OWNER_IDS = {"minecraft", "create", "ae2", "mekanism", "react", "other"};
  static final String[] OWNER_MS = {"13.0", "7.2", "4.1", "3.1", "1.0", "5.7"};
  static final String[] OWNER_PCT = {"38%", "21%", "12%", "9%", "3%", "17%"};
  static final float[] SHARES = {38, 21, 12, 9, 3, 17};
  static final String[] METHODS = {"MinecraftServer.tickServer", "ServerLevel.tickChunks", "KineticNetwork.update",
      "GridNode.tick", "ChunkMap.tick"};
  static final String[] METHOD_OWNERS = {"Minecraft", "Minecraft", "Create", "AE2", "Minecraft"};
  static final int[] METHOD_DEPTH = {0, 1, 2, 1, 1};
  static final String[] METHOD_PCT = {"100.0%", "31.4%", "18.9%", "11.2%", "8.6%"};
  static final float[] METHOD_SHARE = {1.0F, 0.314F, 0.189F, 0.112F, 0.086F};
  static final String[] SELF = {"14.2%", "9.8%", "6.1%", "4.4%"};
  static final String[] TOTAL = {"31.4%", "18.9%", "11.2%", "8.6%"};
  static final Icon[] OWNER_ICONS = new Icon[OWNERS.length];

  static {
    for (int index = 0; index < OWNERS.length; index++) {
      OWNER_ICONS[index] = Icon.owner(OWNER_IDS[index]);
    }
  }

  private Fixtures() {
  }

  static FloatRing wave(int capacity, float base, float swing, int phase, int spikeAt, float spike) {
    FloatRing ring = new FloatRing(capacity);
    for (int index = 0; index < capacity; index++) {
      float value = base + (float) Math.sin((index + phase) / 7.0) * swing + (float) Math.sin((index + phase) / 2.3) * swing * 0.3F;
      ring.push(index == spikeAt ? value + spike : value);
    }
    return ring;
  }

  static Table costTable(boolean strip) {
    Table table = strip
        ? new Table(java.util.List.of(new Table.Column("Mod", 3, 0, Table.Align.LEFT),
            new Table.Column("ms / t", 0, 34, Table.Align.RIGHT), new Table.Column("Share", 0, 34, Table.Align.RIGHT)))
        : new Table(java.util.List.of(new Table.Column("Mod", 3, 0, Table.Align.LEFT),
            new Table.Column("ms", 1, 0, Table.Align.RIGHT), new Table.Column("Share", 1, 0, Table.Align.RIGHT)));
    table.rows(OWNERS.length, new Table.Cells() {
      @Override
      public String text(int row, int column) {
        return column == 0 ? OWNERS[row] : column == 1 ? OWNER_MS[row] : OWNER_PCT[row];
      }

      @Override
      public int status(int row, int column) {
        return row == 1 && column > 0 ? Tokens.WARN : 0;
      }

      @Override
      public Icon icon(int row, int column) {
        return column == 0 ? OWNER_ICONS[row] : null;
      }
    });
    return table;
  }

  static Table hotTable() {
    Table table = new Table(java.util.List.of(new Table.Column("Method", 2, 0, Table.Align.LEFT),
        new Table.Column("Owner", 1, 0, Table.Align.LEFT), new Table.Column("Self", 0, 30, Table.Align.RIGHT),
        new Table.Column("Total", 0, 30, Table.Align.RIGHT)));
    table.rows(4, new Table.Cells() {
      @Override
      public String text(int row, int column) {
        return column == 0 ? METHODS[row + 1] : column == 1 ? METHOD_OWNERS[row + 1] : column == 2 ? SELF[row] : TOTAL[row];
      }

      @Override
      public int status(int row, int column) {
        return row == 1 && column == 2 ? Tokens.WARN : 0;
      }
    });
    return table;
  }

  static TreeList hotTree() {
    TreeList tree = new TreeList();
    tree.rows(METHODS.length, new TreeList.Rows() {
      @Override
      public int depth(int row) {
        return METHOD_DEPTH[row];
      }

      @Override
      public String label(int row) {
        return METHODS[row];
      }

      @Override
      public String value(int row) {
        return METHOD_PCT[row];
      }

      @Override
      public float share(int row) {
        return METHOD_SHARE[row];
      }

      @Override
      public boolean expandable(int row) {
        return row < 2;
      }

      @Override
      public boolean expanded(int row) {
        return true;
      }

      @Override
      public int status(int row) {
        return row == 2 ? Tokens.WARN : 0;
      }
    });
    return tree;
  }

  /** The mockups' sky over dark ground, so translucent chrome reads as it does in game. */
  static void backdrop(UiDraw draw, int width, int height) {
    int horizon = Math.round(height * 0.56F);
    for (int row = 0; row < height; row++) {
      int colour;
      if (row < horizon) {
        colour = art.arcane.react.client.ui.Motion.mix(0xFF1C2630, 0xFF384550, row / (float) horizon);
      } else {
        colour = art.arcane.react.client.ui.Motion.mix(0xFF1A2118, 0xFF090C08, (row - horizon) / (float) (height - horizon));
      }
      draw.fill(0, row, width, row + 1, colour);
    }
  }

  /** A clear day sky over snow: the brightest backdrop the console and HUD must stay readable on. */
  static void daylight(UiDraw draw, int width, int height) {
    int horizon = Math.round(height * 0.5F);
    for (int row = 0; row < height; row++) {
      int colour = row < horizon ? art.arcane.react.client.ui.Motion.mix(0xFF78A7FF, 0xFFB8D4FF, row / (float) horizon)
          : art.arcane.react.client.ui.Motion.mix(0xFFFAFAFF, 0xFFE4ECF2, (row - horizon) / (float) (height - horizon));
      draw.fill(0, row, width, row + 1, colour);
    }
  }
}
