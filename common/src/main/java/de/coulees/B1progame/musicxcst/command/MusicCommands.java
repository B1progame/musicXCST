package de.coulees.B1progame.musicxcst.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.data.MusicEntry;
import de.coulees.B1progame.musicxcst.data.MusicStatus;
import de.coulees.B1progame.musicxcst.server.MusicServer;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class MusicCommands {
    private MusicCommands() {
    }

    private interface Action {
        void run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, IOException;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("cstmusic")
                .executes(context -> run(context, MusicCommands::help))
                .then(Commands.literal("list").executes(context -> run(context, c -> list(c, false))))
                .then(Commands.literal("storage").executes(context -> run(context, c -> storage(c, false))))
                .then(Commands.literal("info").then(song(false).executes(context -> run(context, c -> info(c, false)))))
                .then(Commands.literal("delete").then(song(false).executes(context -> run(context, c -> delete(c, false)))))
                .then(Commands.literal("download").then(Commands.literal("all").executes(context -> run(context, c ->
                        say(c, "command.musicxcst.downloading", server().warm(c.getSource().getPlayerOrException()))))))
                .then(Commands.literal("create").requires(MusicCommands::admin)
                        .then(Commands.argument("name", StringArgumentType.string())
                                .then(Commands.argument("color", StringArgumentType.string())
                                        .then(Commands.argument("file", StringArgumentType.greedyString())
                                                .executes(context -> run(context, MusicCommands::create))))))
                .then(Commands.literal("admin").requires(MusicCommands::admin)
                        .then(Commands.literal("list").executes(context -> run(context, c -> list(c, true))))
                        .then(Commands.literal("storage").executes(context -> run(context, c -> storage(c, true))))
                        .then(Commands.literal("info").then(song(true).executes(context -> run(context, c -> info(c, true)))))
                        .then(Commands.literal("delete").then(song(true).executes(context -> run(context, c -> delete(c, true)))))
                        .then(Commands.literal("play").then(song(true).executes(context -> run(context, c -> {
                            ServerPlayer player = c.getSource().getPlayerOrException();
                            if (!server().playHere(player, find(c, true))) {
                                throw new IllegalArgumentException("message.musicxcst.invalid_disc");
                            }
                        }))))
                        .then(Commands.literal("reload").executes(context -> run(context, c -> {
                            server().load();
                            say(c, "command.musicxcst.reloaded");
                        })))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> song(boolean all) {
        return Commands.argument("song", StringArgumentType.greedyString())
                .suggests((context, builder) -> suggest(context, builder, all));
    }

    private static int run(CommandContext<CommandSourceStack> context, Action action) {
        try {
            action.run(context);
            return 1;
        } catch (IllegalArgumentException exception) {
            context.getSource().sendFailure(Component.translatable(exception.getMessage()));
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Command failed", exception);
            context.getSource().sendFailure(Component.translatable("message.musicxcst.failed"));
        } catch (CommandSyntaxException exception) {
            context.getSource().sendFailure(Component.literal(exception.getMessage()));
        }
        return 0;
    }

    private static boolean admin(CommandSourceStack source) {
        return source.permissions() instanceof LevelBasedPermissionSet levels
                && levels.level().isEqualOrHigherThan(PermissionLevel.GAMEMASTERS);
    }

    private static MusicServer server() {
        return Musicxcst.SERVER;
    }

    private static void say(CommandContext<CommandSourceStack> context, String key, Object... args) {
        context.getSource().sendSuccess(() -> Component.translatable(key, args), false);
    }

    private static List<MusicEntry> songs(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        return all ? server().library().all()
                : server().library().byOwner(context.getSource().getPlayerOrException().getUUID().toString());
    }

    /** By id, or by name among the songs the caller may see. */
    private static MusicEntry find(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        String reference = StringArgumentType.getString(context, "song").strip().replaceAll("^\"|\"$", "");
        return songs(context, all).stream()
                .filter(entry -> reference.equals(entry.musicId) || reference.equals(entry.displayName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("command.musicxcst.unknown_song"));
    }

    private static CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> context,
                                                          SuggestionsBuilder builder, boolean all) {
        try {
            return SharedSuggestionProvider.suggest(songs(context, all).stream().map(entry -> entry.displayName), builder);
        } catch (CommandSyntaxException exception) {
            return builder.buildFuture();
        }
    }

    private static void help(CommandContext<CommandSourceStack> context) {
        say(context, "command.musicxcst.help");
        if (admin(context.getSource())) {
            say(context, "command.musicxcst.help_admin");
        }
    }

    private static void list(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        List<MusicEntry> songs = songs(context, all);
        if (songs.isEmpty()) {
            say(context, "command.musicxcst.none");
        }
        for (MusicEntry entry : songs.stream().limit(30).toList()) {
            context.getSource().sendSuccess(() -> Component.literal("- " + entry.displayName).withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(all ? "  " + entry.ownerName + "  " + entry.status + "  " + entry.musicId : "")
                            .withStyle(ChatFormatting.GRAY)), false);
        }
    }

    private static void info(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        MusicEntry entry = find(context, all);
        say(context, "command.musicxcst.info", entry.displayName, entry.ownerName, entry.status,
                entry.fileSizeBytes / 1024, entry.durationMillis / 1000, entry.musicId);
    }

    private static void storage(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        String owner = all ? null : context.getSource().getPlayerOrException().getUUID().toString();
        long used = server().library().activeBytes(owner) / 1024 / 1024;
        long quota = (all ? server().settings().maxTotalServerStorageBytes : server().settings().maxStoragePerPlayerBytes) / 1024 / 1024;
        say(context, "command.musicxcst.storage", used, quota);
    }

    private static void delete(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        MusicEntry entry = find(context, all);
        if (!MusicStatus.ACTIVE.equals(entry.status)) {
            throw new IllegalArgumentException("command.musicxcst.unknown_song");
        }
        server().delete(entry);
        say(context, "command.musicxcst.deleted", entry.displayName);
    }

    private static void create(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, IOException {
        String name = StringArgumentType.getString(context, "name");
        server().createFromImport(context.getSource().getPlayerOrException(), name,
                StringArgumentType.getString(context, "color"),
                StringArgumentType.getString(context, "file").strip().replaceAll("^\"|\"$", ""));
        say(context, "message.musicxcst.written");
    }
}
