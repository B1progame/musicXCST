package de.coulees.B1progame.musicxcst.client;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.core.GrowingInput;
import de.coulees.B1progame.musicxcst.core.Levels;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Jukebox songs as ordinary streamed sounds, so Minecraft handles volume sliders and pausing and
 * audio mods such as Sound Physics apply to them.
 */
public final class Playback {
    /** Enough to start playing while the rest is still arriving. */
    private static final long START_BYTES = 96 * 1024;

    /** A block, or with {@code entity} >= 0 whoever carries a speaker (or the dropped item itself). */
    private record Source(BlockPos pos, int entity) {
        static Source block(BlockPos pos) {
            return new Source(pos, -1);
        }
    }

    private static final Map<Source, Track> TRACKS = new HashMap<>();
    private static final Map<Identifier, Track> STREAMS = new HashMap<>();
    private static int nextStream;
    private static volatile long pausedAt;
    private static volatile long pausedTotal;

    private static final class Track {
        private Packets.Play play;
        private volatile long startedAt;
        private volatile Levels levels;
        private boolean looping;
        private int volume;
        private Instance instance;

        private Source source() {
            return new Source(play.entity() < 0 ? play.pos() : BlockPos.ZERO, play.entity());
        }

        private Vec3 center() {
            if (play.entity() >= 0 && Minecraft.getInstance().level != null) {
                Entity entity = Minecraft.getInstance().level.getEntity(play.entity());
                if (entity != null) {
                    return entity.position().add(0, entity.getBbHeight() * 0.6, 0);
                }
            }
            return Vec3.atCenterOf(play.pos());
        }

        private Track(Packets.Play play) {
            this.play = play;
            this.startedAt = clock() - play.elapsedMillis();
            this.looping = play.looping();
            this.volume = play.volume();
        }
    }

    private Playback() {
    }

    static void play(Packets.Play play) {
        Track added = new Track(play);
        stop(added.source());
        TRACKS.put(added.source(), added);
        Downloads.request(Packets.AUDIO, play.hash(), play.size());
        if (!play.artHash().isEmpty()) {
            Downloads.request(Packets.ART, play.artHash(), -1);
        }
        tick();
    }

    /** The same sound carries on from somewhere else, without starting again. */
    static void move(Packets.Move move) {
        Track track = TRACKS.remove(new Source(move.fromEntity() < 0 ? move.from() : BlockPos.ZERO, move.fromEntity()));
        if (track != null) {
            Packets.Play play = track.play;
            track.play = new Packets.Play(move.pos(), play.name(), play.hash(), play.size(), play.elapsedMillis(),
                    play.radius(), play.looping(), play.volume(), play.artHash(), play.durationMillis(), move.entity());
            stop(track.source());
            TRACKS.put(track.source(), track);
        }
    }

    static void stop(BlockPos pos, int entity) {
        stop(new Source(entity < 0 ? pos : BlockPos.ZERO, entity));
    }

    private static void stop(Source source) {
        Track track = TRACKS.remove(source);
        if (track != null && track.instance != null) {
            Minecraft.getInstance().getSoundManager().stop(track.instance);
        }
    }

    /** A change from the server, or from the player's own slider, which must be heard at once. */
    public static void update(BlockPos pos, boolean looping, int volume) {
        Track track = TRACKS.get(Source.block(pos));
        if (track != null) {
            track.looping = looping;
            track.volume = volume;
        }
    }

    /** What one jukebox is playing right now; {@code bands} is what is being heard at this moment. */
    public record Now(BlockPos pos, String name, String artHash, long elapsedMillis, long durationMillis,
                      boolean looping, int volume, float[] bands) {
    }

    /** What this jukebox plays, or null. */
    public static Now now(BlockPos pos) {
        return now(TRACKS.get(Source.block(pos)));
    }

    private static Now now(Track track) {
        if (track == null) {
            return null;
        }
        long played = clock() - track.startedAt;
        long duration = track.play.durationMillis();
        long shown = duration <= 0 ? played : track.looping ? played % duration : Math.min(played, duration);
        Levels levels = track.levels;
        return new Now(track.play.pos(), track.play.name(), track.play.artHash(), Math.max(0, shown), duration, track.looping,
                track.volume, levels == null ? new float[Levels.BANDS] : levels.at(played));
    }

    /** The playing jukebox closest to the listener and within earshot, or null. */
    public static Now nearest(Vec3 from) {
        Track closest = null;
        double best = Double.MAX_VALUE;
        for (Track track : TRACKS.values()) {
            double distance = from.distanceToSqr(track.center());
            double range = Math.max(16, track.play.radius());
            if (track.instance != null && distance < best && distance <= range * range) {
                best = distance;
                closest = track;
            }
        }
        return now(closest);
    }

    /** Milliseconds that stand still while a singleplayer game is paused, as the sound does. */
    private static long clock() {
        long now = pausedAt > 0 ? pausedAt : System.nanoTime() / 1_000_000;
        return now - pausedTotal;
    }

    private static void followPause() {
        boolean paused = Minecraft.getInstance().isPaused();
        long now = System.nanoTime() / 1_000_000;
        if (paused && pausedAt == 0) {
            pausedAt = now;
        } else if (!paused && pausedAt > 0) {
            pausedTotal += now - pausedAt;
            pausedAt = 0;
        }
    }

    public static void clear() {
        TRACKS.keySet().stream().toList().forEach(source -> stop(source));
        STREAMS.clear();
    }

    /** The song title to show above a jukebox, or null. */
    public static String title(BlockPos pos) {
        Track track = TRACKS.get(Source.block(pos));
        return track == null ? null : track.play.name();
    }

    static void tick() {
        followPause();
        for (Track track : TRACKS.values()) {
            if (track.instance == null && ready(track)) {
                track.instance = new Instance(track);
                Minecraft.getInstance().getSoundManager().play(track.instance);
                if (track.play.elapsedMillis() < 3000) {
                    // Replaces Minecraft's "Now Playing: Blueprint CD" with the song's name.
                    Minecraft.getInstance().gui.hud.setNowPlaying(Component.literal(track.play.name()));
                }
            }
        }
    }

    private static boolean ready(Track track) {
        String hash = track.play.hash();
        if (Downloads.has(Packets.AUDIO, hash)) {
            return true;
        }
        // Joining in the middle needs the whole file, so that skipping ahead never stalls the sound thread.
        return track.play.elapsedMillis() < 3000 && Downloads.received(hash) >= Math.min(START_BYTES, track.play.size());
    }

    /** Called from the sound library in place of reading a resource pack file. */
    public static CompletableFuture<AudioStream> open(Identifier path) {
        Track track = STREAMS.get(path);
        if (track == null) {
            return CompletableFuture.failedFuture(new IOException("Unknown stream " + path));
        }
        String hash = track.play.hash();
        return CompletableFuture.supplyAsync(() -> {
            try {
                boolean fresh = track.play.elapsedMillis() < 3000;
                long skip = fresh ? 0 : clock() - track.startedAt;
                SongStream stream = new SongStream(() -> source(hash), () -> track.looping, skip);
                track.levels = stream.levels();
                if (fresh) {
                    track.startedAt = clock();
                }
                return (AudioStream) stream;
            } catch (IOException exception) {
                Musicxcst.LOGGER.warn("Cannot play '{}': {}", track.play.name(), exception.getMessage());
                throw new java.util.concurrent.CompletionException(exception);
            }
        }, net.minecraft.util.Util.nonCriticalIoPool());
    }

    private static InputStream source(String hash) throws IOException {
        if (!Downloads.has(Packets.AUDIO, hash) && Downloads.active(hash)) {
            return new GrowingInput(Downloads.part(hash), () -> Downloads.active(hash));
        }
        return Files.newInputStream(Downloads.path(Packets.AUDIO, hash));
    }

    private static final class Instance extends AbstractSoundInstance implements TickableSoundInstance {
        private final Track track;
        private final Identifier stream;

        private Instance(Track track) {
            super(Musicxcst.id("jukebox"), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.track = track;
            int number = nextStream++;
            this.stream = Musicxcst.id("stream/" + number);
            STREAMS.put(Musicxcst.id("sounds/stream/" + number + ".ogg"), track);
            follow();
            this.looping = track.looping;
            this.volume = track.volume / 100.0F;
            this.pitch = 1.0F;
            this.attenuation = Attenuation.LINEAR;
        }

        @Override
        public WeighedSoundEvents getOrResolve(SoundManager manager) {
            this.sound = new Sound(stream, ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), 1, Sound.Type.FILE,
                    true, false, Math.max(16, track.play.radius()));
            this.soundEvent = new WeighedSoundEvents(getIdentifier(), null);
            return soundEvent;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public boolean isStopped() {
            return TRACKS.get(track.source()) != track;
        }

        @Override
        public void tick() {
            this.volume = track.volume / 100.0F;
            follow();
        }

        private void follow() {
            Vec3 center = track.center();
            this.x = center.x;
            this.y = center.y;
            this.z = center.z;
        }
    }
}
