package de.coulees.B1progame.musicxcst.client;

import com.mojang.blaze3d.platform.NativeImage;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * The picture of the film that plays on the TV closest to the player. One FFmpeg decodes it into raw pictures,
 * which are drawn into one texture that every TV screen uses.
 */
public final class Films {
    public static int WIDTH = 480;
    public static int HEIGHT = 270;
    private static int FPS = 15;
    private static final double RANGE = 28;
    public static final Identifier SCREEN = Musicxcst.id("tv_screen");

    private static DynamicTexture texture;
    private static volatile byte[] latest;
    private static int shown;
    private static volatile int frameNumber;
    private static String running = "";
    private static volatile boolean stop;
    private static Process process;
    private static Playback.Film current;
    private static boolean ready;
    // the size and speed really decoded: the chosen quality, stepped down while the computer cannot keep up
    private static final int[] DIVIDE = {1, 1, 2, 2, 3, 4, 4};
    private static final int[] FPS_CAP = {999, 30, 30, 24, 20, 15, 10};
    private static volatile int level;
    private static int outW = 480;
    private static int outH = 270;
    private static int outFps = 15;
    private static String levelKey = "";
    // the film's own picture size: decoding it any bigger costs time and adds no detail
    private static volatile String sizedKey = "";
    private static volatile int sourceW;
    private static volatile int sourceH;
    private static volatile int sourceFps;

    private Films() {
    }

    /** True once the texture shows a picture of a film. */
    public static boolean hasPicture() {
        return ready;
    }

    /** The picture size and speed from the settings; a change starts the film again at the new quality. */
    private static void applyQuality() {
        int[] size = ClientSettings.filmDimensions();
        int fps = ClientSettings.filmFps();
        if (size[0] != WIDTH || size[1] != HEIGHT || fps != FPS) {
            halt();
            WIDTH = size[0];
            HEIGHT = size[1];
            FPS = fps;
            level = 0;
        }
        int step = Math.min(level, DIVIDE.length - 1);
        int w = Math.max(64, (WIDTH / DIVIDE[step]) & ~1);
        int h = Math.max(36, (HEIGHT / DIVIDE[step]) & ~1);
        if (sizedKey.equals(levelKey) && sourceW > 0 && (w > sourceW || h > sourceH)) {
            w = sourceW & ~1;
            h = sourceH & ~1;
        }
        if (w != outW || h != outH) {
            halt();
            outW = w;
            outH = h;
            if (texture != null) {
                texture.close();
                texture = null;
            }
        }
        outFps = Math.min(FPS, FPS_CAP[step]);
        if (sizedKey.equals(levelKey) && sourceFps > 0) {
            outFps = Math.min(outFps, sourceFps);
        }
    }

    private static void ensureTexture() {
        if (texture == null) {
            NativeImage image = new NativeImage(outW, outH, true);
            image.fillRect(0, 0, outW, outH, 0xFF000000);
            texture = new DynamicTexture(SCREEN::toString, image);
            Minecraft.getInstance().getTextureManager().register(SCREEN, texture);
        }
    }

    /** The film a TV near the player shows, or null. */
    /** Whether the decoded picture is this film: every screen that plays it shows it, not only the nearest one. */
    public static boolean showing(String videoHash) {
        return !videoHash.isEmpty() && videoHash.equals(running);
    }

    public static net.minecraft.core.BlockPos showingAt() {
        Playback.Film film = current;
        return film == null ? null : film.pos();
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            halt();
            return;
        }
        Playback.Film film = Playback.nearestFilm(mc.player.position(), RANGE);
        current = film;
        if (film == null) {
            halt();
            return;
        }
        applyQuality();
        ensureTexture();
        Downloads.request(Packets.VIDEO, film.videoHash(), -1);
        String key = film.videoHash();
        if (!key.equals(levelKey)) {
            levelKey = key;
            level = 0; // a new film starts at the chosen quality again
            applyQuality();
            ensureTexture();
        }
        if (!key.equals(running) && Downloads.has(Packets.VIDEO, key)) {
            halt();
            start(key, Downloads.path(Packets.VIDEO, key));
        }
        byte[] pixels = latest;
        if (pixels != null && pixels.length == outW * outH * 4 && texture.getPixels().getWidth() == outW && frameNumber != shown && texture != null) {
            shown = frameNumber;
            // RGBA bytes are exactly how the texture keeps its pixels, so they are copied in one go
            org.lwjgl.system.MemoryUtil.memByteBuffer(texture.getPixels().getPointer(), pixels.length).put(0, pixels);
            texture.upload();
            ready = true;
        }
    }

    private static void start(String key, Path file) {
        running = key;
        stop = false;
        Thread thread = new Thread(() -> {
            var ffmpeg = ClientFfmpeg.find();
            if (ffmpeg.isPresent()) {
                if (!sizedKey.equals(key)) {
                    measure(ffmpeg.get().executable(), file, key);
                    if (sourceW > 0 && (outW > sourceW || outH > sourceH)) {
                        if (key.equals(running)) {
                            running = ""; // the next tick starts again at the smaller size
                        }
                        return;
                    }
                }
                decode(ffmpeg.get().executable(), file, key);
            }
        }, "musicxcst-film");
        thread.setDaemon(true);
        thread.start();
    }

    /** Reads the film's width and height from what FFmpeg says about the file. */
    private static void measure(String executable, Path file, String key) {
        int w = 0;
        int h = 0;
        int rate = 0;
        try {
            Process probe = new ProcessBuilder(executable, "-hide_banner", "-i", file.toString()).redirectErrorStream(true).start();
            String said = new String(probe.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            probe.waitFor(5, TimeUnit.SECONDS);
            var found = java.util.regex.Pattern.compile("Video: [^\\n]*?[ ,](\\d{2,5})x(\\d{2,5})").matcher(said);
            if (found.find()) {
                w = Integer.parseInt(found.group(1));
                h = Integer.parseInt(found.group(2));
            }
            var speed = java.util.regex.Pattern.compile("Video: [^\\n]*?([0-9.]+) fps").matcher(said);
            if (speed.find()) {
                rate = (int) Math.round(Double.parseDouble(speed.group(1)));
            }
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Cannot read the film size: {}", exception.getMessage());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        sourceW = w;
        sourceH = h;
        sourceFps = rate;
        sizedKey = key;
    }

    private static void halt() {
        stop = true;
        running = "";
        Process old = process;
        if (old != null) {
            old.destroy();
        }
        process = null;
        latest = null;
        if (ready && texture != null) {
            NativeImage image = texture.getPixels();
            image.fillRect(0, 0, image.getWidth(), image.getHeight(), 0xFF000000);
            texture.upload();
        }
        ready = false;
    }

    public static void clear() {
        halt();
        current = null;
    }

    /** Reads pictures from FFmpeg and hands them over when the sound has reached their time. */
    private static void decode(String executable, Path file, String key) {
        final int w = outW;
        final int h = outH;
        final int fps = outFps;
        // three buffers take turns, so a picture is never copied again on its way to the screen
        byte[][] buffers = {new byte[w * h * 4], new byte[w * h * 4], new byte[w * h * 4]};
        int turn = 0;
        byte[] raw = buffers[0];
        while (!stop && key.equals(running)) {
            Playback.Film film = current;
            if (film == null || !film.videoHash().equals(key)) {
                break;
            }
            long start = film.positionMillis();
            try {
                Process ffmpeg = new ProcessBuilder(List.of(executable, "-v", "quiet", "-ss", String.format(java.util.Locale.ROOT, "%.3f", start / 1000.0),
                        "-i", file.toString(), "-an", "-vf", "fps=" + fps + ",scale=" + w + ":" + h + ":flags=fast_bilinear", "-f", "rawvideo", "-pix_fmt", "rgba", "-"))
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                process = ffmpeg;
                try (DataInputStream in = new DataInputStream(ffmpeg.getInputStream())) {
                    long number = 0;
                    boolean first = true;
                    long lastPublish = 0;
                    long startedAt = System.currentTimeMillis();
                    long lateSince = 0;
                    while (!stop && key.equals(running)) {
                        in.readFully(raw);
                        long due = start + number * 1000L / fps;
                        number++;
                        Playback.Film now = current;
                        if (now == null || !now.videoHash().equals(key)) {
                            break;
                        }
                        long late = now.positionMillis() - due;
                        long clock = System.currentTimeMillis();
                        // a slow computer (big pictures, many per second) still gets a picture now and then, never a black screen
                        // behind for two seconds running: this computer cannot do this quality, so step down once
                        if (late > 250) {
                            if (lateSince == 0) {
                                lateSince = clock;
                            } else if (clock - lateSince > 2000 && clock - startedAt > 3000 && level < DIVIDE.length - 1) {
                                level++;
                                running = "";
                                break;
                            }
                        } else if (late < 100) {
                            lateSince = 0;
                        }
                        boolean overdue = first || clock - lastPublish > 250;
                        if (late < -1500 && !first) {
                            break; // the sound jumped back: start again from where it is now
                        }
                        if (late > 1500 && !overdue && clock - startedAt > 5000) {
                            break; // far behind for a long time: jump ahead to where the sound is
                        }
                        if (late > 120 && !overdue) {
                            continue; // too late: skip this picture
                        }
                        first = false;
                        lastPublish = clock;
                        while (late < -8 && !stop) {
                            Thread.sleep(Math.min(-late, 30));
                            Playback.Film again = current;
                            if (again == null) {
                                break;
                            }
                            late = again.positionMillis() - due;
                        }
                        latest = raw;
                        frameNumber++;
                        turn = (turn + 1) % 3;
                        raw = buffers[turn];
                    }
                } catch (java.io.EOFException end) {
                    Playback.Film now = current;
                    if (now == null || !now.looping()) {
                        // the film is over: keep the last picture until the TV is left
                        ffmpeg.destroy();
                        while (!stop && key.equals(running)) {
                            Playback.Film wait = current;
                            if (wait != null && wait.positionMillis() < 2000) {
                                break;
                            }
                            Thread.sleep(500);
                        }
                    }
                } finally {
                    ffmpeg.destroy();
                    ffmpeg.waitFor(2, TimeUnit.SECONDS);
                }
            } catch (IOException exception) {
                Musicxcst.LOGGER.warn("Cannot show the film: {}", exception.getMessage());
                break;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}
