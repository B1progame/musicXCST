package de.coulees.B1progame.musicxcst.client;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.core.Hashes;
import de.coulees.B1progame.musicxcst.core.Pictures;
import de.coulees.B1progame.musicxcst.core.Sender;
import de.coulees.B1progame.musicxcst.ffmpeg.Ffmpeg;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

/** Prepares a disc on this computer, sends what the server lacks, then asks it to write the disc. */
public final class Uploads {
    /** How much of a file leaves per tick at most: about 30 MB per second. */
    private static final int BYTES_PER_TICK = 1536 * 1024;

    private static final class Job {
        private final int kind;
        private final String hash;
        private final byte[] data;
        private Sender sender;

        private Job(int kind, byte[] data) {
            this.kind = kind;
            this.data = data;
            this.hash = Hashes.of(data);
        }
    }

    private static final Deque<Job> JOBS = new ArrayDeque<>();
    private static Runnable whenDone;
    private static Consumer<Component> status = text -> { };
    private static boolean busy;
    private static long totalBytes;
    private static long finishedBytes;
    private static long currentBytes;
    private static String preparedKey = "";
    /** How far the conversion is (0 to 1), or -1 if not known; and when it began. */
    private static volatile double convertFraction = -1;
    private static volatile long convertStart;
    private static long uploadStart;

    public static double convertFraction() {
        return convertFraction;
    }

    /** "Converting... 40% - about 2 min left", or null while nothing is known yet. */
    public static Component convertLine() {
        double done = convertFraction;
        if (done < 0.02) {
            return null;
        }
        double seconds = (System.currentTimeMillis() - convertStart) / 1000.0 * (1 - done) / done;
        return Component.translatable("screen.musicxcst.writer.converting_eta", (int) (done * 100), left(seconds));
    }

    public static Component left(double seconds) {
        return seconds < 90 ? Component.translatable("screen.musicxcst.time.seconds", Math.max(1, (int) Math.round(seconds)))
                : Component.translatable("screen.musicxcst.time.minutes", (int) Math.ceil(seconds / 60));
    }
    private static CompletableFuture<Prepared> prepared;
    /** What this computer managed last time, to make the estimates better: picture points converted per second, bytes uploaded per second. */
    private static volatile double filmRate;
    private static volatile double uploadRate;

    /**
     * A guess for a film of this length with the film settings: {convert seconds, bytes to upload, upload seconds}.
     * Uses the speed of the last film converted and uploaded here, or a middling computer and 4 MB/s before that.
     */
    public static double[] estimate(long durationMillis, int[] size, int fps) {
        double seconds = durationMillis / 1000.0;
        double points = (double) size[0] * size[1] * fps;
        double rate = filmRate > 0 ? filmRate : 1.2e8;
        double convert = seconds / 30 + points * seconds / rate;
        double bytes = (points * 0.05 / 8 + 16000) * seconds;
        double upload = bytes / (uploadRate > 0 ? uploadRate : 4.0 * 1024 * 1024);
        return new double[] {convert, bytes, upload};
    }

    private Uploads() {
    }

    /** What the player chose in the CD Writer. {@code song} is a file, or null to reuse {@code songHash}. */
    public record Disc(BlockPos pos, String name, String hexColor, Path song, String songHash, byte[] art,
                       boolean replaceOldest, int style) {
    }

    public static boolean busy() {
        return busy;
    }

    /** How far the running upload is, from 0 to 1, or -1 while the song is still being converted. */
    public static double progress() {
        return totalBytes == 0 ? -1 : (finishedBytes + currentBytes) / (double) totalBytes;
    }

    /**
     * Converts the song as soon as it is chosen, so that pressing Write only has to send it. Call on the game
     * thread.
     */
    public static CompletableFuture<?> warm(Path song) {
        String key;
        try {
            key = song + "|" + Files.size(song) + "|" + Files.getLastModifiedTime(song).toMillis() + "|" + ClientSettings.filmName() + ClientSettings.filmFps();
        } catch (IOException exception) {
            key = song.toString();
        }
        if (!key.equals(preparedKey) || prepared.isCompletedExceptionally()) {
            preparedKey = key;
            prepared = CompletableFuture.supplyAsync(() -> {
                try {
                    return prepare(song);
                } catch (IOException exception) {
                    throw new CompletionException(exception);
                }
            }, Util.nonCriticalIoPool());
        }
        return prepared;
    }

    public static void write(Disc disc, Consumer<Component> report) {
        if (busy) {
            return;
        }
        busy = true;
        totalBytes = 0;
        finishedBytes = 0;
        currentBytes = 0;
        status = report;
        report.accept(Component.translatable("screen.musicxcst.writer.preparing"));
        uploadStart = 0;
        CompletableFuture<Prepared> song = CompletableFuture.completedFuture(null);
        if (disc.song() != null) {
            warm(disc.song());
            song = prepared;
        }
        song.thenApplyAsync(converted -> {
            byte[] art = disc.art() != null || converted == null ? disc.art() : converted.cover;
            return new Job[] {converted == null ? null : new Job(Packets.AUDIO, converted.ogg),
                    art == null ? null : new Job(Packets.ART, art),
                    converted == null || converted.video == null ? null : new Job(Packets.VIDEO, converted.video)};
        }, Util.nonCriticalIoPool()).whenCompleteAsync((jobs, failure) -> {
            if (failure != null) {
                Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                Musicxcst.LOGGER.warn("Could not prepare a disc", cause);
                preparedKey = "";
                fail(Component.literal(String.valueOf(cause.getMessage())));
            } else if (busy) {
                start(disc, jobs[0], jobs[1], jobs[2]);
            }
        }, Minecraft.getInstance());
    }

    /** Sends one picture (an album page) and answers with its fingerprint once the server has it. */
    public static CompletableFuture<String> picture(byte[] png) {
        CompletableFuture<String> done = new CompletableFuture<>();
        if (busy) {
            done.completeExceptionally(new IOException("Another upload is running."));
            return done;
        }
        busy = true;
        Job job = new Job(Packets.ART, png);
        JOBS.clear();
        JOBS.add(job);
        totalBytes = png.length;
        finishedBytes = 0;
        currentBytes = 0;
        uploadStart = 0;
        // the same report carries progress and, once the upload has been given up, the reason
        status = reason -> {
            if (!busy) {
                done.completeExceptionally(new IOException(reason.getString()));
            }
        };
        whenDone = () -> {
            busy = false;
            try {
                Path own = Downloads.path(Packets.ART, job.hash);
                Files.createDirectories(own.getParent());
                Files.write(own, png);
            } catch (IOException ignored) {
                // it is fetched from the server again when it is needed
            }
            done.complete(job.hash);
        };
        next();
        return done;
    }

    private record Prepared(byte[] ogg, byte[] cover, byte[] video) {
    }

    private static Prepared prepare(Path song) throws IOException {
        if (!Files.isRegularFile(song)) {
            throw new IOException("File not found: " + song);
        }
        Ffmpeg ffmpeg = ClientFfmpeg.find().orElse(null);
        boolean ogg = song.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".ogg");
        if (ffmpeg == null) {
            if (!ogg) {
                throw new IOException("FFmpeg is needed for this file type.");
            }
            return new Prepared(Files.readAllBytes(song), null, null);
        }
        Path work = Files.createTempDirectory("musicxcst");
        try {
            convertStart = System.currentTimeMillis();
            convertFraction = 0;
            boolean isFilm = ffmpeg.hasVideo(song);
            Path converted = work.resolve("song.ogg");
            // a film's sound and picture are converted side by side
            double[] done = new double[2];
            Runnable progress = () -> convertFraction = Math.min(1.0, isFilm ? 0.2 * done[0] + 0.8 * done[1] : done[0]);
            CompletableFuture<Void> sound = CompletableFuture.runAsync(() -> {
                try {
                    ffmpeg.convert(song, converted, 128, value -> {
                        done[0] = value;
                        progress.run();
                    });
                } catch (IOException exception) {
                    throw new CompletionException(exception);
                }
            });
            byte[] cover = null;
            byte[] film = null;
            try {
                Path picture = work.resolve("cover.png");
                if (ffmpeg.cover(song, picture, 512)) {
                    cover = Pictures.squarePng(picture);
                }
                if (isFilm) {
                    Path video = work.resolve("film.mp4");
                    int[] own = ffmpeg.picture(song);
                    int[] size = ClientSettings.filmDimensions(ClientSettings.largestSize(own[0], own[1]));
                    int rate = ClientSettings.filmFps(ClientSettings.largestRate(own[2]));
                    long videoStart = System.currentTimeMillis();
                    ffmpeg.video(song, video, value -> {
                        done[1] = value;
                        progress.run();
                    }, size[0], size[1], rate);
                    long took = Math.max(1, System.currentTimeMillis() - videoStart);
                    long length = ffmpeg.info(song).durationMillis();
                    if (length > 5000) {
                        filmRate = (double) size[0] * size[1] * rate * (length / 1000.0) / (took / 1000.0);
                    }
                    film = Files.readAllBytes(video);
                }
            } finally {
                // also when the picture failed: the sound must be done before the folder is cleared
                sound.handle((ok, failure) -> ok).join();
            }
            if (sound.isCompletedExceptionally()) {
                try {
                    sound.join();
                } catch (CompletionException failed) {
                    throw failed.getCause() != null && failed.getCause().getCause() instanceof IOException inner ? inner
                            : new IOException(failed.getCause());
                }
            }
            return new Prepared(Files.readAllBytes(converted), cover, film);
        } finally {
            try (var files = Files.list(work)) {
                for (Path file : files.toList()) {
                    Files.delete(file);
                }
            }
            Files.delete(work);
        }
    }

    private static void start(Disc disc, Job audio, Job picture, Job film) {
        JOBS.clear();
        if (audio != null) {
            JOBS.add(audio);
        }
        if (picture != null) {
            JOBS.add(picture);
        }
        if (film != null) {
            JOBS.add(film);
        }
        totalBytes = JOBS.stream().mapToLong(job -> job.data.length).sum();
        String songHash = audio != null ? audio.hash : disc.songHash();
        String artHash = picture != null ? picture.hash : "";
        String filmHash = film != null ? film.hash : "";
        whenDone = () -> {
            busy = false;
            ClientMusic.send(new Packets.WriteDisc(disc.pos(), disc.name(), disc.hexColor(), songHash, artHash,
                    disc.replaceOldest(), disc.style(), filmHash));
        };
        next();
    }

    private static void next() {
        Job job = JOBS.peek();
        if (job == null) {
            whenDone.run();
            return;
        }
        ClientMusic.send(new Packets.UploadStart(job.kind, job.hash, job.data.length));
    }

    /** True if the message belongs to the running upload. */
    static boolean ack(Packets.FileAck ack) {
        Job job = JOBS.peek();
        if (job == null || !job.hash.equals(ack.hash())) {
            return false;
        }
        if (ack.received() < 0) {
            fail(Component.translatable("screen.musicxcst.writer.refused"));
        } else if (ack.received() >= job.data.length) {
            finishedBytes += job.data.length;
            currentBytes = 0;
            JOBS.poll();
            next();
        } else if (job.sender == null) {
            currentBytes = ack.received();
            job.sender = new Sender(job.data, ack.received(), 12 * 1024 * 1024);
        } else {
            currentBytes = ack.received();
            job.sender.ack(ack.received());
        }
        return true;
    }

    static void tick() {
        Job job = JOBS.peek();
        if (job == null || job.sender == null) {
            return;
        }
        int sent = job.sender.pump(BYTES_PER_TICK, (offset, data) ->
                ClientMusic.send(new Packets.FileChunk(job.hash, offset, data, job.data.length)));
        if (sent > 0) {
            if (uploadStart == 0) {
                uploadStart = System.currentTimeMillis();
            }
            double done = progress();
            double elapsed = (System.currentTimeMillis() - uploadStart) / 1000.0;
            if (elapsed > 2 && finishedBytes + currentBytes > 200 * 1024) {
                uploadRate = (finishedBytes + currentBytes) / elapsed;
            }
            double seconds = (System.currentTimeMillis() - uploadStart) / 1000.0 * (1 - done) / Math.max(0.01, done);
            status.accept(seconds < 3 || done < 0.03 ? Component.translatable("screen.musicxcst.writer.uploading", (int) (done * 100))
                    : Component.translatable("screen.musicxcst.writer.uploading_eta", (int) (done * 100), left(seconds)));
        }
    }

    private static void fail(Component reason) {
        JOBS.clear();
        busy = false;
        status.accept(reason);
    }

    static void clear() {
        JOBS.clear();
        busy = false;
    }
}
