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
    /** About 4 MB per second. */
    private static final int BYTES_PER_TICK = 200 * 1024;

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
    private static CompletableFuture<Prepared> prepared;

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
            key = song + "|" + Files.size(song) + "|" + Files.getLastModifiedTime(song).toMillis();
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
        CompletableFuture<Prepared> song = CompletableFuture.completedFuture(null);
        if (disc.song() != null) {
            warm(disc.song());
            song = prepared;
        }
        song.thenApplyAsync(converted -> {
            byte[] art = disc.art() != null || converted == null ? disc.art() : converted.cover;
            return new Job[] {converted == null ? null : new Job(Packets.AUDIO, converted.ogg),
                    art == null ? null : new Job(Packets.ART, art)};
        }, Util.nonCriticalIoPool()).whenCompleteAsync((jobs, failure) -> {
            if (failure != null) {
                Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                Musicxcst.LOGGER.warn("Could not prepare a disc", cause);
                preparedKey = "";
                fail(Component.literal(String.valueOf(cause.getMessage())));
            } else if (busy) {
                start(disc, jobs[0], jobs[1]);
            }
        }, Minecraft.getInstance());
    }

    private record Prepared(byte[] ogg, byte[] cover) {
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
            return new Prepared(Files.readAllBytes(song), null);
        }
        Path work = Files.createTempDirectory("musicxcst");
        try {
            Path converted = work.resolve("song.ogg");
            ffmpeg.convert(song, converted, 128);
            byte[] cover = null;
            Path picture = work.resolve("cover.png");
            if (ffmpeg.cover(song, picture, 512)) {
                cover = Pictures.squarePng(picture);
            }
            return new Prepared(Files.readAllBytes(converted), cover);
        } finally {
            try (var files = Files.list(work)) {
                for (Path file : files.toList()) {
                    Files.delete(file);
                }
            }
            Files.delete(work);
        }
    }

    private static void start(Disc disc, Job audio, Job picture) {
        JOBS.clear();
        if (audio != null) {
            JOBS.add(audio);
        }
        if (picture != null) {
            JOBS.add(picture);
        }
        totalBytes = JOBS.stream().mapToLong(job -> job.data.length).sum();
        String songHash = audio != null ? audio.hash : disc.songHash();
        String artHash = picture != null ? picture.hash : "";
        whenDone = () -> {
            busy = false;
            ClientMusic.send(new Packets.WriteDisc(disc.pos(), disc.name(), disc.hexColor(), songHash, artHash,
                    disc.replaceOldest(), disc.style()));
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
            job.sender = new Sender(job.data, ack.received(), 1024 * 1024);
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
            status.accept(Component.translatable("screen.musicxcst.writer.uploading"));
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
