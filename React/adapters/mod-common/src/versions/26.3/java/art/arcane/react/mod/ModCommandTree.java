package art.arcane.react.mod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;

import java.util.concurrent.CompletableFuture;

/** The server's live command tree: the dispatcher it parses, runs, suggests and sends commands from. */
final class ModCommandTree {
    private final MinecraftServer server;
    private final ModCommandNodes<CommandSourceStack> nodes = new ModCommandNodes<>();

    ModCommandTree(MinecraftServer server) {
        this.server = server;
    }

    @FunctionalInterface
    interface Completer {
        CompletableFuture<Suggestions> complete(CommandSourceStack source, SuggestionsBuilder builder);
    }

    /** A greedy string argument completed on the server. */
    static RequiredArgumentBuilder<CommandSourceStack, String> greedyArgument(String name, Completer completer) {
        return Commands.argument(name, StringArgumentType.greedyString())
                .suggests((CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) -> completer.complete(context.getSource(), builder));
    }

    boolean has(String label) {
        return root().getChild(label) != null;
    }

    /** Adds {@code command}, replacing a command with the same label until {@link #remove} restores it. */
    void put(LiteralArgumentBuilder<CommandSourceStack> command) {
        nodes.put(root(), command.build());
    }

    /** Adds {@code alias} with the requirement and arguments of the command at {@code label}. */
    void alias(String label, String alias) {
        CommandNode<CommandSourceStack> original = root().getChild(label);
        LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal(alias).requires(original.getRequirement());
        for (CommandNode<CommandSourceStack> child : original.getChildren()) {
            builder.then(child);
        }
        nodes.put(root(), builder.build());
    }

    void remove(String label) {
        nodes.remove(root(), label);
    }

    /** Completions for a whole command line as typed by {@code source}. */
    CompletableFuture<Suggestions> suggest(CommandSourceStack source, String commandLine) {
        CommandDispatcher<CommandSourceStack> dispatcher = server.getCommands().getDispatcher();
        return dispatcher.getCompletionSuggestions(dispatcher.parse(commandLine, source));
    }

    private RootCommandNode<CommandSourceStack> root() {
        return server.getCommands().getDispatcher().getRoot();
    }
}
