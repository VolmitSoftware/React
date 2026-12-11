package art.arcane.react.mod;

import art.arcane.react.mod.mixin.CommandBoxAccess;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import net.minecraft.commands.CommandBox;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.CompletableFuture;

/**
 * The server's live command tree. Commands are built against {@link CommandSourceStack}; the server keeps two converted
 * copies, one it parses and runs commands with and one it suggests from and sends to clients, so each change lands in
 * both. Argument types and suggestions must be the serializable kinds the conversion accepts.
 */
final class ModCommandTree {
    private final MinecraftServer server;
    private final ModCommandNodes<ParseContext> parsed = new ModCommandNodes<>();
    private final ModCommandNodes<SuggestionContext> suggested = new ModCommandNodes<>();

    ModCommandTree(MinecraftServer server) {
        this.server = server;
    }

    @FunctionalInterface
    interface Completer {
        CompletableFuture<Suggestions> complete(CommandSourceStack source, SuggestionsBuilder builder);
    }

    /** A greedy string argument completed on the server. */
    static RequiredArgumentBuilder<CommandSourceStack, String> greedyArgument(String name, Completer completer) {
        ServerOnlyCustomSuggestion suggestion = (MinecraftServer server, CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) ->
                completer.complete(source(server, context.getSource()), builder);
        return Commands.argument(name, StringArgument.greedyString()).suggests(suggestion.toBrigadier());
    }

    private static CommandSourceStack source(MinecraftServer server, SuggestionContext context) {
        return context.entity() instanceof ServerPlayer player ? player.createCommandSourceStack() : server.createCommandSourceStack();
    }

    boolean has(String label) {
        return parseRoot().getChild(label) != null;
    }

    /** Adds {@code command}, replacing a command with the same label until {@link #remove} restores it. */
    void put(LiteralArgumentBuilder<CommandSourceStack> command) {
        CommandDispatcher<CommandSourceStack> source = new CommandDispatcher<>();
        source.register(command);
        String label = command.getLiteral();
        parsed.put(parseRoot(), ModCommandTree.<ParseContext>root(ParseBox.fromFullTree(source)).getChild(label));
        suggested.put(suggestionRoot(), ModCommandTree.<SuggestionContext>root(SuggestionBox.fromFullTree(source)).getChild(label));
    }

    /** Adds {@code alias} with the requirement and arguments of the command at {@code label}. */
    void alias(String label, String alias) {
        parsed.put(parseRoot(), aliasOf(parseRoot().getChild(label), alias));
        suggested.put(suggestionRoot(), aliasOf(suggestionRoot().getChild(label), alias));
    }

    void remove(String label) {
        parsed.remove(parseRoot(), label);
        suggested.remove(suggestionRoot(), label);
    }

    /** Completions for a whole command line as typed by {@code source}; only players have a suggestion context. */
    CompletableFuture<Suggestions> suggest(CommandSourceStack source, String commandLine) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return Suggestions.empty();
        }
        return server.getCommands().suggestionBox().parse(commandLine, new ServerPlayerSuggestionContext(player)).computeSuggestions();
    }

    private static <S> CommandNode<S> aliasOf(CommandNode<S> original, String alias) {
        LiteralArgumentBuilder<S> builder = LiteralArgumentBuilder.<S>literal(alias).requires(original.getRequirement());
        for (CommandNode<S> child : original.getChildren()) {
            builder.then(child);
        }
        return builder.build();
    }

    private RootCommandNode<ParseContext> parseRoot() {
        return root(server.getCommands().parseBox());
    }

    private RootCommandNode<SuggestionContext> suggestionRoot() {
        return root(server.getCommands().suggestionBox());
    }

    /** The root of a command box's dispatcher, typed for the context the box was built for. */
    @SuppressWarnings("unchecked")
    private static <C> RootCommandNode<C> root(CommandBox<?> box) {
        return (RootCommandNode<C>) ((CommandBoxAccess) box).react$dispatcher().getRoot();
    }
}
