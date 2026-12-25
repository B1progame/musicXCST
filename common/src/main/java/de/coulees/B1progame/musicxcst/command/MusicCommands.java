package de.coulees.B1progame.musicxcst.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.MusicEntry;
import de.coulees.B1progame.musicxcst.data.MusicStatus;
import de.coulees.B1progame.musicxcst.server.MusicServer;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;

import java.io.IOException;
import java.util.Locale;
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
                .then(Commands.literal("help").executes(context -> run(context, MusicCommands::help)))
                .then(Commands.literal("list").executes(context -> run(context, c -> list(c, false))))
                .then(Commands.literal("storage").executes(context -> run(context, c -> storage(c, false))))
                .then(Commands.literal("info").then(song(false).executes(context -> run(context, c -> info(c, false)))))
                .then(Commands.literal("delete").then(song(false).executes(context -> run(context, c -> delete(c, false)))))
                .then(Commands.literal("download").then(Commands.literal("all").executes(context -> run(context, c ->
                        done(c, "command.musicxcst.downloading", server().warm(c.getSource().getPlayerOrException()))))))
                .then(Commands.literal("create").requires(MusicCommands::admin)
                        .then(Commands.argument("name", StringArgumentType.string())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("\"My song\""), builder))
                                .then(Commands.argument("color", StringArgumentType.string())
                                        .suggests((context, builder) -> colors(builder))
                                        .then(Commands.argument("file", StringArgumentType.greedyString())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        server().importFiles(), builder))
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
                        .then(Commands.literal("films")
                                .then(Commands.literal("on").executes(context -> run(context, c -> {
                                    server().setFilms(true);
                                    done(c, "command.musicxcst.films_on");
                                })))
                                .then(Commands.literal("off").executes(context -> run(context, c -> {
                                    server().setFilms(false);
                                    done(c, "command.musicxcst.films_off");
                                }))))
                        .then(Commands.literal("reload").executes(context -> run(context, c -> {
                            server().load();
                            done(c, "command.musicxcst.reloaded");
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
            fail(context, Component.translatable(exception.getMessage()));
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Command failed", exception);
            fail(context, Component.translatable("message.musicxcst.failed"));
        } catch (CommandSyntaxException exception) {
            fail(context, Component.literal(exception.getMessage()));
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
            return SharedSuggestionProvider.suggest(songs(context, all), builder, entry -> entry.displayName,
                    entry -> Component.literal(entry.ownerName + "  " + time(entry.durationMillis)));
        } catch (CommandSyntaxException exception) {
            return builder.buildFuture();
        }
    }

    private static CompletableFuture<Suggestions> colors(SuggestionsBuilder builder) {
        List.of("#C93A3A", "#E8862E", "#F2D13B", "#59B84A", "#4FD6C8", "#3B73D8", "#7B4FD0", "#D454B5")
                .forEach(color -> builder.suggest('"' + color + '"', Component.literal(color).withColor(DiscData.rgb(color, -1))));
        return builder.buildFuture();
    }

    private static final int BRAND = 0xE0A84A;

    private static void line(CommandContext<CommandSourceStack> context, Component line) {
        context.getSource().sendSuccess(() -> line, false);
    }

    private static MutableComponent gray(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    private static void header(CommandContext<CommandSourceStack> context, Component title) {
        line(context, Component.literal("\u266a ").withColor(BRAND).append(title.copy().withColor(BRAND).withStyle(ChatFormatting.BOLD)));
    }

    private static void done(CommandContext<CommandSourceStack> context, String key, Object... args) {
        line(context, Component.literal("\u266a ").withColor(BRAND)
                .append(Component.translatable(key, args).withStyle(ChatFormatting.GREEN)));
    }

    private static void fail(CommandContext<CommandSourceStack> context, Component reason) {
        context.getSource().sendFailure(Component.literal("\u266a ").append(reason));
    }

    /** A clickable word. Commands that change something are only typed into the chat box, not run. */
    private static MutableComponent button(String key, ChatFormatting color, String command, boolean run) {
        ClickEvent click = run ? new ClickEvent.RunCommand(command) : new ClickEvent.SuggestCommand(command);
        return Component.literal(" [").withStyle(color)
                .append(Component.translatable(key))
                .append("]")
                .withStyle(style -> style.withClickEvent(click)
                        .withHoverEvent(new HoverEvent.ShowText(gray(command))));
    }

    private static void help(CommandContext<CommandSourceStack> context) {
        header(context, Component.literal("musicXCST"));
        entry(context, "list", "list", ChatFormatting.AQUA);
        entry(context, "info ", "info", ChatFormatting.AQUA);
        entry(context, "delete ", "delete", ChatFormatting.RED);
        entry(context, "storage", "storage", ChatFormatting.GREEN);
        entry(context, "download all", "download", ChatFormatting.GREEN);
        if (admin(context.getSource())) {
            line(context, Component.translatable("command.musicxcst.help.admin").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            entry(context, "create ", "create", ChatFormatting.LIGHT_PURPLE);
            entry(context, "admin list", "admin_list", ChatFormatting.LIGHT_PURPLE);
            entry(context, "admin play ", "admin_play", ChatFormatting.LIGHT_PURPLE);
            entry(context, "admin storage", "admin_storage", ChatFormatting.LIGHT_PURPLE);
            entry(context, "admin reload", "admin_reload", ChatFormatting.LIGHT_PURPLE);
        }
        line(context, Component.translatable("command.musicxcst.help.tip").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static void entry(CommandContext<CommandSourceStack> context, String command, String key, ChatFormatting color) {
        String full = "/cstmusic " + command;
        line(context, Component.literal("  " + full.strip()).withStyle(color)
                .append(gray("  ").append(Component.translatable("command.musicxcst.help." + key)))
                .withStyle(style -> style.withClickEvent(new ClickEvent.SuggestCommand(full))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("command.musicxcst.click")))));
    }

    private static final int PER_LIST = 30;

    private static void list(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        List<MusicEntry> songs = songs(context, all);
        if (songs.isEmpty()) {
            line(context, Component.translatable("command.musicxcst.none").withStyle(ChatFormatting.YELLOW));
            return;
        }
        header(context, Component.translatable("command.musicxcst.songs", songs.size()));
        String admin = all ? "admin " : "";
        int number = 1;
        for (MusicEntry entry : songs.stream().limit(PER_LIST).toList()) {
            MutableComponent row = Component.literal((number++) + ". ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(name(entry))
                    .append(gray("  " + time(entry.durationMillis) + (all ? "  " + entry.ownerName : "")));
            if (MusicStatus.ACTIVE.equals(entry.status)) {
                row.append(button("command.musicxcst.button.info", ChatFormatting.AQUA,
                        "/cstmusic " + admin + "info " + entry.musicId, true));
                if (all) {
                    row.append(button("command.musicxcst.button.play", ChatFormatting.GREEN,
                            "/cstmusic admin play " + entry.musicId, true));
                }
                row.append(button("command.musicxcst.button.delete", ChatFormatting.RED,
                        "/cstmusic " + admin + "delete " + entry.musicId, false));
            } else {
                row.append(Component.literal("  " + entry.status).withStyle(ChatFormatting.RED));
            }
            line(context, row);
        }
        if (songs.size() > PER_LIST) {
            line(context, Component.translatable("command.musicxcst.more", songs.size() - PER_LIST).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** The song's name in its disc colour, lightened if that would be unreadable on the chat background. */
    private static MutableComponent name(MusicEntry entry) {
        int color = DiscData.rgb(entry.hexColor, 0xFFFFFF);
        int light = ((color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255)) / 10;
        if (light < 100) {
            color = (color & 0xFEFEFE) / 2 + 0x7F7F7F;
        }
        return Component.literal(entry.displayName).withColor(color);
    }

    private static String time(long millis) {
        long seconds = millis / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static void info(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        MusicEntry entry = find(context, all);
        header(context, name(entry));
        row(context, "owner", Component.literal(entry.ownerName).withStyle(ChatFormatting.AQUA));
        row(context, "length", Component.literal(time(entry.durationMillis)).withStyle(ChatFormatting.GREEN));
        row(context, "size", Component.literal(String.format(Locale.ROOT, "%.1f MB", entry.fileSizeBytes / 1048576.0))
                .withStyle(ChatFormatting.YELLOW));
        row(context, "status", Component.literal(entry.status).withStyle(
                MusicStatus.ACTIVE.equals(entry.status) ? ChatFormatting.GREEN : ChatFormatting.RED));
        row(context, "id", Component.literal(entry.musicId).withStyle(style -> style.withColor(ChatFormatting.GRAY)
                .withClickEvent(new ClickEvent.CopyToClipboard(entry.musicId))
                .withHoverEvent(new HoverEvent.ShowText(Component.translatable("command.musicxcst.copy")))));
    }

    private static void row(CommandContext<CommandSourceStack> context, String key, Component value) {
        line(context, Component.literal("  ").append(Component.translatable("command.musicxcst.info." + key)
                .withStyle(ChatFormatting.GRAY)).append("  ").append(value));
    }

    private static final int BAR = 30;

    private static void storage(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        String owner = all ? null : context.getSource().getPlayerOrException().getUUID().toString();
        long used = server().library().activeBytes(owner);
        long quota = Math.max(1, all ? server().settings().maxTotalServerStorageBytes : server().settings().maxStoragePerPlayerBytes);
        double share = Math.min(1, used / (double) quota);
        // at least one block once anything is stored, so that an almost empty store does not look empty
        int filled = used == 0 ? 0 : (int) Math.max(1, Math.round(share * BAR));
        ChatFormatting color = share > 0.9 ? ChatFormatting.RED : share > 0.7 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
        header(context, Component.translatable(all ? "command.musicxcst.storage.server" : "command.musicxcst.storage.mine"));
        line(context, Component.literal("  " + "|".repeat(filled)).withStyle(color)
                .append(Component.literal("|".repeat(BAR - filled)).withStyle(ChatFormatting.DARK_GRAY))
                .append(gray("  ").append(Component.translatable("command.musicxcst.storage", used / 1024 / 1024,
                        quota / 1024 / 1024))));
    }

    private static void delete(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        MusicEntry entry = find(context, all);
        if (!MusicStatus.ACTIVE.equals(entry.status)) {
            throw new IllegalArgumentException("command.musicxcst.unknown_song");
        }
        server().delete(entry);
        done(context, "command.musicxcst.deleted", entry.displayName);
    }

    private static void create(CommandContext<CommandSourceStack> context) throws CommandSyntaxException, IOException {
        String name = StringArgumentType.getString(context, "name");
        server().createFromImport(context.getSource().getPlayerOrException(), name,
                StringArgumentType.getString(context, "color"),
                StringArgumentType.getString(context, "file").strip().replaceAll("^\"|\"$", ""));
        done(context, "message.musicxcst.written");
    }
}
