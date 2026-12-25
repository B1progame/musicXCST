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
import java.util.function.LongSupplier;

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
        private volatile long tone;
        /** What walls and water between here and the listener do: dullness for the stream, loudness for the game. */
        private volatile float muffle;
        private float open = 1;
        private float openTarget = 1;
        /** Where the sound seems to come from when it reaches the listener round a corner; null when it comes straight. */
        private Vec3 heardFrom;
        /** How far the sound really travels to the listener. */
        private float pathLength;
        private float lastBass;
        private long lastBeat;
        private Instance instance;
        private long instanceAt;
        private boolean joined;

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
        added.tone = play.tone();
        stop(added.source());
        // a box that joins a song others here already play goes by their clock, so that it is not an echo
        for (Track other : TRACKS.values()) {
            if (other.levels != null && other.play.hash().equals(added.play.hash())
                    && Math.abs(other.startedAt - added.startedAt) < 3000) {
                added.startedAt = other.startedAt;
                added.joined = true;
                break;
            }
        }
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
                    play.radius(), play.looping(), play.volume(), play.artHash(), play.durationMillis(), move.entity(), play.mode(), play.videoHash(), play.tone());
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

    static void volume(BlockPos pos, int entity, int volume, long tone) {
        Track track = TRACKS.get(new Source(entity < 0 ? pos : BlockPos.ZERO, entity));
        if (track != null) {
            track.volume = volume;
            track.tone = tone;
        }
    }

    /** Quieter the farther away, on top of the game's own straight fading, so that distance is really heard. */
    private static float near(Track track, Vec3 listener) {
        double range = Math.max(16, track.play.radius());
        double distance = Math.max(listener.distanceTo(track.center()), track.pathLength);
        return (float) Math.max(0, 1 - 0.85 * distance / range);
    }

    /** Counts the walls on a straight line; a thin block counts less than a full one. Water on the way is reported in {@code water}. */
    private static float wallsOnLine(net.minecraft.world.level.Level level, Vec3 from, Vec3 to, BlockPos source, boolean[] water) {
        Vec3 way = to.subtract(from);
        double length = way.length();
        float walls = 0;
        BlockPos last = BlockPos.containing(from);
        int steps = (int) Math.ceil(length / 0.3);
        for (int i = 1; i < steps && walls < 6; i++) {
            BlockPos pos = BlockPos.containing(from.add(way.scale(i / (double) steps)));
            if (pos.equals(last)) {
                continue;
            }
            last = pos;
            if (pos.equals(source)) {
                continue;
            }
            var state = level.getBlockState(pos);
            water[0] |= !state.getFluidState().isEmpty();
            if (state.getBlock() instanceof de.coulees.B1progame.musicxcst.block.SpeakerBlock || state.getCollisionShape(level, pos).isEmpty()) {
                continue;
            }
            walls += state.isCollisionShapeFullBlock(level, pos) ? 1 : 0.4F;
        }
        return walls;
    }

    private static boolean airAt(net.minecraft.world.level.Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof de.coulees.B1progame.musicxcst.block.SpeakerBlock || state.getCollisionShape(level, pos).isEmpty();
    }

    /**
     * The open air around the listener, searched once and shared by every box: however many boxes stand behind walls,
     * the cost stays that of one search. It grows only as far as somebody asks and starts again when the listener moves
     * or after a moment, so that doors opening are noticed.
     */
    private static final class Air {
        private static final int BUDGET = 6000;
        private static final int REACH = 56;
        private final net.minecraft.world.level.Level level;
        private final BlockPos start;
        private final long made = System.nanoTime() / 1_000_000;
        private final java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        private final java.util.HashMap<BlockPos, BlockPos> came = new java.util.HashMap<>();
        private int left = BUDGET;

        private Air(net.minecraft.world.level.Level level, BlockPos start) {
            this.level = level;
            this.start = start;
            queue.add(start);
            came.put(start, start);
        }

        /** The cells from the listener to the box, or null if no way through the air was found. */
        private java.util.List<BlockPos> path(BlockPos source) {
            BlockPos end = reached(source);
            while (end == null && !queue.isEmpty() && left-- > 0) {
                BlockPos at = queue.poll();
                for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                    BlockPos next = at.relative(side);
                    if (came.containsKey(next) || next.distManhattan(start) > REACH || !airAt(level, next)) {
                        continue;
                    }
                    came.put(next, at);
                    queue.add(next);
                    if (end == null && next.distManhattan(source) <= 1) {
                        end = next;
                    }
                }
            }
            if (end == null) {
                return null;
            }
            java.util.List<BlockPos> path = new java.util.ArrayList<>();
            for (BlockPos step = end; !step.equals(start); step = came.get(step)) {
                path.add(step);
            }
            path.add(start);
            java.util.Collections.reverse(path);
            path.add(source);
            return path;
        }

        private BlockPos reached(BlockPos source) {
            if (came.containsKey(source)) {
                return source;
            }
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                if (came.containsKey(source.relative(side))) {
                    return source.relative(side);
                }
            }
            return null;
        }
    }

    private static Air air;

    private static java.util.List<BlockPos> airPath(net.minecraft.world.level.Level level, BlockPos listener, BlockPos source) {
        if (air == null || air.level != level || !air.start.equals(listener) || System.nanoTime() / 1_000_000 - air.made > 400) {
            air = new Air(level, listener);
        }
        return air.path(source);
    }

    /**
     * Works out how loud and how dull a box sounds from here, and where the sound seems to come from: straight from
     * the box when it can be seen, or from the opening it comes through when it is behind a wall.
     */
    private static void listen(Track track, net.minecraft.client.player.LocalPlayer player) {
        var level = player.level();
        Vec3 from = player.getEyePosition();
        Vec3 center = track.center();
        Vec3 way = center.subtract(from);
        double length = way.length();
        boolean[] water = {player.isUnderWater()};
        float walls = 0;
        track.heardFrom = null;
        track.pathLength = (float) length;
        if (length > 0.8 && length < 160) {
            BlockPos source = BlockPos.containing(center);
            walls = wallsOnLine(level, from, center, source, water);
            if (walls > 0) {
                // a small gap beside or above the box lets some sound through
                Vec3 side = new Vec3(-way.z, 0, way.x).normalize().scale(0.8);
                for (Vec3 shift : new Vec3[] {side, side.scale(-1), new Vec3(0, 0.9, 0)}) {
                    walls = Math.min(walls, wallsOnLine(level, from, center.add(shift), source, water) + 0.25F);
                }
            }
            if (walls >= 0.9F && length < 48) {
                var path = airPath(level, BlockPos.containing(from), source);
                if (path != null) {
                    // the sound goes round: the longer the detour, the quieter and duller
                    double travelled = 0;
                    for (int i = 1; i < path.size(); i++) {
                        travelled += Math.sqrt(path.get(i).distSqr(path.get(i - 1)));
                    }
                    double detour = travelled / Math.max(1, length);
                    float around = (float) Math.min(5.5, 0.7 + 1.1 * (detour - 1) + travelled / 40);
                    if (around < walls) {
                        walls = around;
                        track.pathLength = (float) Math.max(length, travelled);
                        // it seems to come from the last opening the listener can see
                        Vec3 gap = null;
                        for (int i = path.size() - 1; i > 0 && gap == null; i--) {
                            Vec3 cell = Vec3.atCenterOf(path.get(i));
                            if (wallsOnLine(level, from, cell, path.get(i), new boolean[1]) < 0.3F) {
                                gap = cell;
                            }
                        }
                        if (gap != null && gap.distanceToSqr(from) > 1) {
                            Vec3 toGap = gap.subtract(from).normalize();
                            track.heardFrom = from.add(toGap.scale(Math.max(2, Math.min(travelled, 24))));
                        }
                    }
                }
            }
        }
        float wet = water[0] ? 1 : 0;
        track.openTarget = (float) Math.max(0.12, Math.pow(0.8, walls) * (wet > 0 ? 0.45 : 1));
        track.muffle = (float) Math.min(0.96, walls * 0.2 + (wet > 0 ? 0.8 : 0));
    }

    /** What one jukebox is playing right now; {@code bands} is what is being heard at this moment. */
    public record Now(BlockPos pos, String name, String artHash, long elapsedMillis, long durationMillis,
                      boolean looping, int volume, float[] bands) {
    }

    /** The film of what plays at this place, or an empty string. */
    public static String videoAt(BlockPos pos) {
        Track track = TRACKS.get(Source.block(pos));
        return track == null ? "" : track.play.videoHash();
    }

    /** One playing source as the sound finder draws it; front is the way it points in degrees, or NaN. */
    public record Heard(Vec3 at, String name, float loud, float[] bands, float front, boolean bent, float open, Vec3 seen) {
    }

    /** Everything that can be heard from here right now. */
    public static java.util.List<Heard> heard(Vec3 listener) {
        java.util.List<Heard> out = new java.util.ArrayList<>();
        for (Track track : TRACKS.values()) {
            if (track.instance == null || track.volume <= 0) {
                continue;
            }
            Vec3 at = track.center();
            double range = Math.max(16, track.play.radius());
            double distance = listener.distanceTo(at);
            if (distance >= range) {
                continue;
            }
            float loud = (float) (track.volume / 100.0 * aimed(track, listener) * (1 - distance / range) * near(track, listener) * track.open);
            Now now = now(track);
            out.add(new Heard(at, now.name(), loud, now.bands(), front(track), track.heardFrom != null, track.open, track.heardFrom != null ? track.heardFrom : at));
        }
        return out;
    }

    /** The way a placed device's speakers point; NaN for what sounds the same all round. */
    private static float front(Track track) {
        var level = Minecraft.getInstance().level;
        if (level == null || track.play.entity() >= 0) {
            return Float.NaN;
        }
        var state = level.getBlockState(track.play.pos());
        if (!(state.getBlock() instanceof de.coulees.B1progame.musicxcst.block.SpeakerBlock)
                || state.is(de.coulees.B1progame.musicxcst.init.Content.SUBWOOFER)) {
            return Float.NaN;
        }
        return state.getValue(de.coulees.B1progame.musicxcst.block.SpeakerBlock.FACING).toYRot()
                + de.coulees.B1progame.musicxcst.block.Turn.degrees(state);
    }

    /** Speakers are loudest in front of them: full there, about three quarters beside, a bit over half behind. */
    public static float aim(float front, double dx, double dz) {
        double length = Math.sqrt(dx * dx + dz * dz);
        if (Float.isNaN(front) || length < 1.5) {
            return 1F;
        }
        double turn = Math.toRadians(front);
        double cos = (-Math.sin(turn) * dx + Math.cos(turn) * dz) / length;
        return (float) (0.55 + 0.45 * (1 + cos) / 2);
    }

    private static float aimed(Track track, Vec3 listener) {
        Vec3 at = track.center();
        return aim(front(track), listener.x - at.x, listener.z - at.z);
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

    /** What the speaker somebody carries plays, or null. */
    public static Now carried(int entity) {
        return now(TRACKS.get(new Source(BlockPos.ZERO, entity)));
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
        Films.clear();
        TRACKS.keySet().stream().toList().forEach(source -> stop(source));
        air = null;
        STREAMS.clear();
    }

    /** A film that plays on a TV: its picture file and where in the film it is now. */
    public record Film(BlockPos pos, String videoHash, long positionMillis, long durationMillis, boolean looping) {
    }

    /** The playing film closest to the listener within {@code range} blocks, or null. */
    static Film nearestFilm(Vec3 from, double range) {
        Track closest = null;
        double best = Double.MAX_VALUE;
        for (Track track : TRACKS.values()) {
            if (track.instance == null || track.play.videoHash().isEmpty() || track.play.entity() >= 0) {
                continue;
            }
            double distance = from.distanceToSqr(track.center());
            // a picture can lie far from its device, so a film is shown as far as its sound carries and a little more
            double reach = Math.max(range, track.play.radius() + de.coulees.B1progame.musicxcst.core.Listeners.AHEAD_BLOCKS);
            if (distance < reach * reach && distance < best && screen(track.play.pos())) {
                best = distance;
                closest = track;
            }
        }
        if (closest == null) {
            return null;
        }
        long played = clock() - closest.startedAt;
        long duration = closest.play.durationMillis();
        long at = closest.looping && duration > 0 ? played % duration : played;
        return new Film(closest.play.pos(), closest.play.videoHash(), Math.max(0, at), duration, closest.looping);
    }

    /** Speakers and turntables that play along have the film too, but nothing to show it on. */
    private static boolean screen(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return false;
        }
        var state = level.getBlockState(pos);
        return de.coulees.B1progame.musicxcst.init.Content.isProjector(state) || state.is(de.coulees.B1progame.musicxcst.init.Content.VIDEO)
                || state.is(de.coulees.B1progame.musicxcst.init.Content.BIGTV);
    }

    /** The song title to show above a jukebox, or null. */
    public static String title(BlockPos pos) {
        Track track = TRACKS.get(Source.block(pos));
        return track == null ? null : track.play.name();
    }

    private static int effectTicks;

    /** Notes drift up from whatever plays nearby; more of them when the bass hits. */
    private static void notes(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused() || !ClientSettings.noteEffects()) {
            return;
        }
        effectTicks++;
        for (Track track : TRACKS.values()) {
            if (track.instance == null || !track.play.videoHash().isEmpty() || !audible(track) || track.play.entity() >= 0 && mc.player.getId() == track.play.entity()
                    && mc.options.getCameraType().isFirstPerson()) {
                continue;
            }
            Levels levels = track.levels;
            float bass = levels == null ? 0 : levels.at(clock() - track.startedAt)[0];
            if (effectTicks % (bass > 0.55F ? 3 : 9) != 0) {
                continue;
            }
            Vec3 at = track.center();
            double height = track.play.entity() >= 0 ? 0.9 : 0.55;
            var random = mc.level.getRandom();
            mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.NOTE,
                    at.x + (random.nextDouble() - 0.5) * 0.5, at.y + height, at.z + (random.nextDouble() - 0.5) * 0.5,
                    random.nextInt(24) / 24.0, 0, 0);
        }
    }

    /** Tells the server when the bass hits, so that redstone and beat lights can dance with the music. */
    private static void beats(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Track track : TRACKS.values()) {
            if (track.instance == null || track.levels == null || track.play.entity() >= 0) {
                continue;
            }
            float bass = track.levels.at(clock() - track.startedAt)[0];
            boolean hit = bass > 0.5F && track.lastBass <= 0.5F && now - track.lastBeat > 180;
            track.lastBass = bass;
            if (hit && mc.player.position().distanceToSqr(track.center()) < 48 * 48) {
                track.lastBeat = now;
                ClientMusic.send(new Packets.Beat(track.play.pos()));
            }
        }
    }

    /** Looking at a playing device shows the song and the time, like a tooltip. */
    private static void lookAt(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.gui.screen() != null || effectTicks % 5 != 0
                || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return;
        }
        Track track = TRACKS.get(Source.block(hit.getBlockPos()));
        if (track == null || track.instance == null) {
            return;
        }
        long played = Math.max(0, clock() - track.startedAt);
        long total = track.play.durationMillis();
        String time = total > 0 ? time(Math.min(played, total)) + " / " + time(total) : time(played);
        mc.gui.hud.setOverlayMessage(Component.literal(track.play.name() + "   " + time), false);
    }

    private static String time(long millis) {
        long seconds = millis / 1000;
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private static float shakeYaw;
    private static float shakePitch;

    /** A subwoofer at full volume makes the view tremble a little, more the closer and the harder the bass hits. */
    private static void shake(Minecraft mc) {
        var player = mc.player;
        if (player == null) {
            return;
        }
        // take back last tick's push, whatever the mouse did in between stays
        player.setYRot(player.getYRot() - shakeYaw);
        player.setXRot(player.getXRot() - shakePitch);
        shakeYaw = 0;
        shakePitch = 0;
        if (mc.isPaused() || !ClientSettings.bassShake()) {
            return;
        }
        float amount = 0;
        for (Track track : TRACKS.values()) {
            if (track.instance == null || track.play.mode() != Packets.Play.LOW || track.levels == null) {
                continue;
            }
            double distance = player.position().distanceTo(track.center());
            float near = (float) Math.max(0, 1 - distance / 14.0);
            float volume = track.volume / 100.0F;
            float loud = Math.max(0, (volume - 0.6F) / 0.4F);
            float bass = track.levels.at(clock() - track.startedAt)[0];
            amount = Math.max(amount, near * loud * loud * Math.max(0, bass - 0.35F) / 0.65F);
        }
        if (amount > 0.01F) {
            var random = player.getRandom();
            shakeYaw = (random.nextFloat() - 0.5F) * 0.45F * Math.min(1F, amount);
            shakePitch = (random.nextFloat() - 0.5F) * 0.3F * Math.min(1F, amount);
            player.setYRot(player.getYRot() + shakeYaw);
            player.setXRot(player.getXRot() + shakePitch);
        }
    }

    static void tick() {
        shake(Minecraft.getInstance());
        beats(Minecraft.getInstance());
        lookAt(Minecraft.getInstance());
        de.coulees.B1progame.musicxcst.client.render.WrenchOverlay.update(Minecraft.getInstance());
        WrenchView.tick(Minecraft.getInstance());
        notes(Minecraft.getInstance());
        Films.tick(Minecraft.getInstance());
        followPause();
        if (pausedAt > 0) {
            // a reload of shaders or textures drops every sound: started again now it would play on in the paused game
            return;
        }
        quietMinecraftMusic();
        for (Track track : TRACKS.values()) {
            // one that could not get a sound channel, or was dropped by the sound engine, is tried again
            if (track.instance != null && clock() - track.instanceAt > 2000
                    && !Minecraft.getInstance().getSoundManager().isActive(track.instance)
                    && (track.looping || clock() - track.startedAt < track.play.durationMillis() - 2000)) {
                track.instance = null;
            }
            if (track.instance == null && ready(track)) {
                track.instanceAt = clock();
                track.instance = new Instance(track);
                Minecraft.getInstance().getSoundManager().play(track.instance);
                if (track.play.elapsedMillis() < 3000 && audible(track)) {
                    // Replaces Minecraft's "Now Playing: Blueprint CD" with the song's name.
                    Minecraft.getInstance().gui.hud.setNowPlaying(Component.literal(track.play.name()));
                }
            }
        }
    }

    /** Whether the device at this place really makes sound right now. */
    public static boolean audibleAt(BlockPos pos) {
        Track track = TRACKS.get(Source.block(pos));
        return track != null && track.instance != null && track.volume > 0 && audible(track);
    }

    /** While one of our songs can be heard, Minecraft's own background music stays off. */
    private static void quietMinecraftMusic() {
        Minecraft mc = Minecraft.getInstance();
        for (Track track : TRACKS.values()) {
            if (track.instance != null && track.volume > 0 && audible(track)) {
                if (mc.getMusicManager().getCurrentMusicTranslationKey() != null) {
                    mc.getMusicManager().stopPlaying();
                }
                return;
            }
        }
    }

    /** Songs also run silently a little outside their range, so this is asked before naming one on screen. */
    private static boolean audible(Track track) {
        var player = Minecraft.getInstance().player;
        double range = Math.max(16, track.play.radius());
        return player != null && player.position().distanceToSqr(track.center()) <= range * range;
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
                boolean fresh = !track.joined && track.play.elapsedMillis() < 3000;
                long duration = track.play.durationMillis();
                LongSupplier skip = () -> {
                    long played = fresh ? 0 : clock() - track.startedAt;
                    return track.looping && duration > 0 ? played % duration : played;
                };
                SongStream stream = new SongStream(() -> source(hash), () -> track.looping, skip, track.play.mode(), () -> track.tone);
                stream.muffle = () -> track.muffle;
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
            SoundMods.leaveOurSoundsAlone();
            int number = nextStream++;
            this.stream = Musicxcst.id("stream/" + number);
            STREAMS.put(Musicxcst.id("sounds/stream/" + number + ".ogg"), track);
            follow();
            this.looping = track.looping;
            this.volume = track.volume / 100.0F;
            this.pitch = 1.0F;
            this.attenuation = Attenuation.LINEAR;
        }

        /** Sound mods tell sounds apart by this text. */
        @Override
        public String toString() {
            return SoundMods.OWN;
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
            var player = Minecraft.getInstance().player;
            if (player != null && --looked < 0) {
                // boxes nobody can hear yet are looked at less often
                looked = audible(track) ? 3 : 20;
                listen(track, player);
            }
            track.open += (track.openTarget - track.open) * 0.35F;
            this.volume = player == null ? track.volume / 100.0F
                    : track.volume / 100.0F * aimed(track, player.getEyePosition()) * near(track, player.getEyePosition()) * track.open;
            follow();
        }

        private int looked;
        private boolean placed;

        private void follow() {
            Vec3 target = track.heardFrom != null ? track.heardFrom : track.center();
            if (!placed) {
                // the first time it jumps to the box, then it glides, so that corners do not click
                placed = true;
                this.x = target.x;
                this.y = target.y;
                this.z = target.z;
                return;
            }
            this.x += (target.x - this.x) * 0.25;
            this.y += (target.y - this.y) * 0.25;
            this.z += (target.z - this.z) * 0.25;
        }
    }
}
