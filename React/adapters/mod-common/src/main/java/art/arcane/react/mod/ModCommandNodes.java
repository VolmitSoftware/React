package art.arcane.react.mod;

import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Swaps top-level command nodes in a live brigadier tree and puts back what a swap replaced. */
final class ModCommandNodes<S> {
    private final Map<String, CommandNode<S>> own = new HashMap<>();
    private final Map<String, CommandNode<S>> replaced = new HashMap<>();

    /** Puts {@code node} at the root under its name, keeping the first node it replaced for {@link #remove}. */
    void put(RootCommandNode<S> root, CommandNode<S> node) {
        String label = node.getName();
        CommandNode<S> previous = removeChild(root, label);
        if (previous != null && previous != own.get(label)) {
            replaced.putIfAbsent(label, previous);
        }
        root.addChild(node);
        own.put(label, node);
    }

    /** Removes the node {@link #put} added under {@code label}, if it is still there, and restores the one it replaced. */
    void remove(RootCommandNode<S> root, String label) {
        CommandNode<S> mine = own.remove(label);
        CommandNode<S> previous = replaced.remove(label);
        if (mine == null || root.getChild(label) != mine) {
            return;
        }
        removeChild(root, label);
        if (previous != null && root.getChild(label) == null) {
            root.addChild(previous);
        }
    }

    @SuppressWarnings("unchecked")
    static <S> CommandNode<S> removeChild(CommandNode<S> parent, String name) {
        CommandNode<S> existing = parent.getChild(name);
        if (existing == null) {
            return null;
        }
        for (String mapName : List.of("children", "literals", "arguments")) {
            try {
                Field field = CommandNode.class.getDeclaredField(mapName);
                field.setAccessible(true);
                ((Map<String, ?>) field.get(parent)).remove(name);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                throw new IllegalStateException("Could not remove command node /" + name, failure);
            }
        }
        return existing;
    }
}
