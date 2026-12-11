package art.arcane.react.mod;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ModCommandNodesTest {
    private static CommandNode<Object> literal(String name) {
        return LiteralArgumentBuilder.<Object>literal(name).executes(context -> 1).build();
    }

    @Test
    void putReplacesAndRemoveRestoresTheOriginal() {
        RootCommandNode<Object> root = new RootCommandNode<>();
        CommandNode<Object> original = literal("give");
        root.addChild(original);
        ModCommandNodes<Object> nodes = new ModCommandNodes<>();
        CommandNode<Object> mine = literal("give");

        nodes.put(root, mine);
        Assertions.assertSame(mine, root.getChild("give"));

        nodes.remove(root, "give");
        Assertions.assertSame(original, root.getChild("give"));
    }

    @Test
    void putTwiceStillRestoresTheFirstOriginal() {
        RootCommandNode<Object> root = new RootCommandNode<>();
        CommandNode<Object> original = literal("gms");
        root.addChild(original);
        ModCommandNodes<Object> nodes = new ModCommandNodes<>();

        nodes.put(root, literal("gms"));
        nodes.put(root, literal("gms"));
        nodes.remove(root, "gms");

        Assertions.assertSame(original, root.getChild("gms"));
    }

    @Test
    void removeLeavesANodeSomeoneElseInstalled() {
        RootCommandNode<Object> root = new RootCommandNode<>();
        ModCommandNodes<Object> nodes = new ModCommandNodes<>();
        nodes.put(root, literal("more"));
        CommandNode<Object> other = literal("more");
        ModCommandNodes.removeChild(root, "more");
        root.addChild(other);

        nodes.remove(root, "more");

        Assertions.assertSame(other, root.getChild("more"));
    }

    @Test
    void removeOfANewLabelLeavesItAbsent() {
        RootCommandNode<Object> root = new RootCommandNode<>();
        ModCommandNodes<Object> nodes = new ModCommandNodes<>();

        nodes.put(root, literal("rl"));
        nodes.remove(root, "rl");

        Assertions.assertNull(root.getChild("rl"));
    }
}
