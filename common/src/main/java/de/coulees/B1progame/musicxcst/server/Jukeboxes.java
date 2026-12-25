package de.coulees.B1progame.musicxcst.server;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.core.Listeners;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.MusicEntry;
import de.coulees.B1progame.musicxcst.data.MusicStatus;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Which jukeboxes play what, and who has been told. Players hear about changes only. */
public final class Jukeboxes {
    private static final Gson GSON = new Gson();

    private record Where(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private record Settings(boolean looping, int volume) {
        static final Settings DEFAULT = new Settings(false, 100);
    }

    private static final class Session {
        private final String musicId;
        private long startedAt = System.currentTimeMillis();
        private final Listeners listeners = new Listeners();

        private Session(String musicId) {
            this.musicId = musicId;
        }
    }

    private final MusicServer music;
    private final Map<Where, Session> sessions = new HashMap<>();
    private final Map<String, Settings> settings = new LinkedHashMap<>();

    Jukeboxes(MusicServer music) {
        this.music = music;
    }

    /** A jukebox holds this stack. Called often, so it does nothing when nothing changed. */
    public void holds(ServerLevel level, BlockPos pos, ItemStack stack) {
        Where where = new Where(level.dimension(), pos.immutable());
        Session session = sessions.get(where);
        DiscData disc = stack.is(Content.BLUEPRINT_CD) || de.coulees.B1progame.musicxcst.item.Albums.is(stack) ? DiscData.fromStack(stack) : null;
        if (disc == null) {
            if (session != null) {
                stop(level, pos);
            }
            // Vanilla discs: the loop setting restarts the vanilla song.
            if (!stack.isEmpty() && settings(where).looping
                    && level.getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox && !jukebox.getSongPlayer().isPlaying()) {
                jukebox.tryForcePlaySong();
            }
            return;
        }
        if (session != null && session.musicId.equals(disc.musicId())) {
            return;
        }
        if (session != null) {
            stop(level, pos);
        }
        MusicEntry entry = music.index().get(disc.musicId());
        if (entry == null || !MusicStatus.ACTIVE.equals(entry.status)) {
            invalidate(level, pos, stack, disc, entry == null ? MusicStatus.INVALID : entry.status);
            return;
        }
        sessions.put(where, new Session(entry.musicId));
        update(level.getServer(), where, sessions.get(where));
    }

    /** Everybody who hears a jukebox right now. */
    public Set<UUID> listeners() {
        Set<UUID> out = new java.util.HashSet<>();
        sessions.values().forEach(session -> out.addAll(session.listeners.all()));
        return out;
    }

    public void stop(ServerLevel level, BlockPos pos) {
        Session session = sessions.remove(new Where(level.dimension(), pos.immutable()));
        if (session != null) {
            for (UUID id : session.listeners.all()) {
                send(level.getServer(), id, new Packets.Stop(pos.immutable()));
            }
        }
    }

    void stopSong(MinecraftServer server, String musicId) {
        for (Where where : new ArrayList<>(sessions.keySet())) {
            ServerLevel level = server.getLevel(where.dimension);
            if (level != null && sessions.get(where).musicId.equals(musicId)) {
                stop(level, where.pos);
            }
        }
    }

    /** Every half second: who came into range, who left, which songs ended. */
    void tick(MinecraftServer server) {
        for (Where where : new ArrayList<>(sessions.keySet())) {
            Session session = sessions.get(where);
            ServerLevel level = server.getLevel(where.dimension);
            if (session == null) {
                continue;
            }
            if (level == null || !level.isLoaded(where.pos)) {
                // nobody is near: the song runs on in time, so coming back finds it further along
                session.listeners.update(Set.of(), id -> { }, id -> send(server, id, new Packets.Stop(where.pos)));
                continue;
            }
            MusicEntry entry = music.index().get(session.musicId);
            if (!(level.getBlockEntity(where.pos) instanceof JukeboxBlockEntity jukebox) || entry == null) {
                stop(level, where.pos);
                continue;
            }
            boolean album = de.coulees.B1progame.musicxcst.item.Albums.is(jukebox.getTheItem());
            boolean ended = (album || !settings(where).looping) && entry.durationMillis > 0
                    && System.currentTimeMillis() - session.startedAt >= entry.durationMillis;
            if (ended && album) {
                // an album never runs out: on to another of its discs
                de.coulees.B1progame.musicxcst.item.Albums.shuffle(jukebox.getTheItem());
                jukebox.setChanged();
                stop(level, where.pos);
                continue;
            }
            if (ended) {
                jukebox.popOutTheItem();
                stop(level, where.pos);
                continue;
            }
            update(server, where, session);
        }
    }

    private void update(MinecraftServer server, Where where, Session session) {
        MusicEntry entry = music.index().get(session.musicId);
        ServerLevel level = server.getLevel(where.dimension);
        if (entry == null || level == null) {
            return;
        }
        int radius = music.config().playbackRadiusBlocks;
        Vec3 center = Vec3.atCenterOf(where.pos);
        double reach = radius + Listeners.AHEAD_BLOCKS;
        Set<UUID> inRange = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            if (player.position().distanceToSqr(center) <= reach * reach) {
                inRange.add(player.getUUID());
            }
        }
        session.listeners.update(inRange, id -> {
            Packets.Play play = music.playPacket(entry, where.pos, System.currentTimeMillis() - session.startedAt,
                    radius, settings(where).looping, settings(where).volume);
            if (play != null) {
                send(server, id, play);
            }
        }, id -> send(server, id, new Packets.Stop(where.pos)));
    }

    void forget(UUID player) {
        sessions.values().forEach(session -> session.listeners.forget(player));
    }

    void openSettings(ServerPlayer player, BlockPos pos) {
        if (!canUse(player, pos)) {
            return;
        }
        Settings current = settings(new Where(player.level().dimension(), pos));
        Musicxcst.platform().send(player, new Packets.JukeboxState(pos.immutable(), current.looping, current.volume, true));
    }

    void changeSettings(ServerPlayer player, Packets.JukeboxSettings change) {
        if (!canUse(player, change.pos())) {
            return;
        }
        Where where = new Where(player.level().dimension(), change.pos().immutable());
        int volume = Math.max(0, Math.min(100, change.volume()));
        settings.put(key(where), new Settings(change.looping(), volume));
        music.saveJukeboxSettings(GSON.toJson(settings));
        Session session = sessions.get(where);
        if (session != null) {
            session.listeners.all().forEach(id -> send(player.level().getServer(), id,
                    new Packets.JukeboxState(where.pos, change.looping(), volume, false)));
        }
    }

    /** Jumps to a second of the song; everybody who hears it gets the song again from there. */
    void seek(ServerPlayer player, Packets.JukeboxSeek seek) {
        if (!canUse(player, seek.pos())) {
            return;
        }
        Where where = new Where(player.level().dimension(), seek.pos().immutable());
        Session session = sessions.get(where);
        MusicEntry entry = session == null ? null : music.index().get(session.musicId);
        if (entry == null || entry.durationMillis <= 0) {
            return;
        }
        long target = Math.max(0, Math.min(entry.durationMillis - 1500, seek.seconds() * 1000L));
        session.startedAt = System.currentTimeMillis() - target;
        MinecraftServer server = player.level().getServer();
        for (UUID id : session.listeners.all()) {
            send(server, id, new Packets.Stop(where.pos));
            session.listeners.forget(id);
        }
        update(server, where, session);
    }

    private static boolean canUse(ServerPlayer player, BlockPos pos) {
        return player.blockPosition().distSqr(pos) <= 64.0 && player.level().getBlockState(pos).is(Blocks.JUKEBOX);
    }

    private void invalidate(ServerLevel level, BlockPos pos, ItemStack stack, DiscData disc, String status) {
        if (de.coulees.B1progame.musicxcst.item.Albums.is(stack)) {
            // one song of the album is gone: try another one
            de.coulees.B1progame.musicxcst.item.Albums.shuffle(stack);
            return;
        }
        disc.withStatus(MusicStatus.ACTIVE.equals(status) ? MusicStatus.INVALID : status).writeTo(stack);
        if (level.getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox) {
            jukebox.setSongItemWithoutPlaying(stack);
            jukebox.popOutTheItem();
        }
    }

    private Settings settings(Where where) {
        return settings.getOrDefault(key(where), Settings.DEFAULT);
    }

    private static String key(Where where) {
        return where.dimension.identifier() + " " + where.pos.getX() + " " + where.pos.getY() + " " + where.pos.getZ();
    }

    private static void send(MinecraftServer server, UUID id, CustomPacketPayload payload) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) {
            Musicxcst.platform().send(player, payload);
        }
    }

    void loadSettings(Path file) {
        settings.clear();
        sessions.clear();
        if (Files.notExists(file)) {
            return;
        }
        try {
            JsonObject saved = GSON.fromJson(Files.readString(file), JsonObject.class);
            if (saved == null) {
                return;
            }
            if (saved.get("settings") instanceof JsonArray old) {
                loadOldSettings(old);
                return;
            }
            saved.entrySet().forEach(entry -> settings.put(entry.getKey(), GSON.fromJson(entry.getValue(), Settings.class)));
        } catch (IOException | RuntimeException exception) {
            Musicxcst.LOGGER.warn("Ignoring unreadable jukebox settings: {}", exception.getMessage());
        }
    }

    /** Version 0.x saved a list of "x,y,z" positions without a dimension; they meant the overworld. */
    private void loadOldSettings(JsonArray old) {
        for (JsonElement element : old) {
            JsonObject entry = element.getAsJsonObject();
            String[] pos = entry.get("pos").getAsString().split(",");
            Where where = new Where(Level.OVERWORLD, new BlockPos(Integer.parseInt(pos[0].strip()),
                    Integer.parseInt(pos[1].strip()), Integer.parseInt(pos[2].strip())));
            settings.put(key(where), new Settings(entry.has("looping") && entry.get("looping").getAsBoolean(),
                    entry.has("volumePercent") ? entry.get("volumePercent").getAsInt() : 100));
        }
    }
}
