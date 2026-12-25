package de.coulees.B1progame.musicxcst.ffmpeg;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finding and running FFmpeg on the player's computer. Every method blocks: never call from the game thread. */
public final class Ffmpeg {
    private static final Pattern DURATION = Pattern.compile("Duration:\\s*(\\d+):(\\d+):(\\d+(?:\\.\\d+)?)");
    private static final Pattern TAG = Pattern.compile("(?im)^\\s*(title|artist)\\s*:\\s*(.+)$");

    private final String executable;

    private Ffmpeg(String executable) {
        this.executable = executable;
    }

    public String executable() {
        return executable;
    }

    public record Info(long durationMillis, String title, String artist) {
    }

    /** A configured path, then the copy this mod downloaded, then whatever is on PATH. */
    public static Optional<Ffmpeg> find(String configuredPath, Path installFolder) {
        List<String> candidates = new ArrayList<>();
        if (configuredPath != null && !configuredPath.isBlank() && !configuredPath.equals("ffmpeg")) {
            candidates.add(configuredPath);
        }
        FfmpegInstall.installed(installFolder).ifPresent(path -> candidates.add(path.toString()));
        candidates.add("ffmpeg");
        return candidates.stream().filter(Ffmpeg::works).findFirst().map(Ffmpeg::new);
    }

    public static boolean works(String executable) {
        try {
            Process process = new ProcessBuilder(executable, "-version")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (IOException exception) {
            return false;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public Info info(Path file) throws IOException {
        // "-i" without an output exits with an error but prints the file's details first.
        String log = run(List.of("-hide_banner", "-i", file.toString()), false);
        long millis = 0L;
        Matcher duration = DURATION.matcher(log);
        if (duration.find()) {
            millis = (long) ((Long.parseLong(duration.group(1)) * 3600 + Long.parseLong(duration.group(2)) * 60
                    + Double.parseDouble(duration.group(3))) * 1000);
        }
        String title = "";
        String artist = "";
        Matcher tag = TAG.matcher(log);
        while (tag.find()) {
            if (tag.group(1).equalsIgnoreCase("title") && title.isEmpty()) {
                title = tag.group(2).trim();
            } else if (tag.group(1).equalsIgnoreCase("artist") && artist.isEmpty()) {
                artist = tag.group(2).trim();
            }
        }
        return new Info(millis, title, artist);
    }

    /**
     * Converts to OGG Vorbis at one common loudness. Measuring first and then applying a fixed gain is
     * more than twice as fast as FFmpeg's loudnorm filter and keeps the song's dynamics.
     */
    public void convert(Path input, Path output, int bitrateKbps) throws IOException {
        convert(input, output, bitrateKbps, null);
    }

    /** {@code progress} counts 0 to 1 over both passes. */
    public void convert(Path input, Path output, int bitrateKbps, DoubleConsumer progress) throws IOException {
        long length = progress == null ? 0 : info(input).durationMillis();
        Files.createDirectories(output.getParent());
        String measured = run(List.of("-hide_banner", "-nostats", "-i", input.toString(), "-vn", "-map", "a:0",
                "-af", "ebur128=framelog=verbose:peak=sample", "-f", "null", "-"), true,
                progress == null ? null : value -> progress.accept(value * 0.2), length);
        run(List.of("-y", "-i", input.toString(), "-vn", "-map", "a:0",
                "-af", filter(measured),
                "-c:a", "libvorbis", "-b:a", Math.max(64, Math.min(320, bitrateKbps)) + "k",
                "-ar", "48000", "-ac", "2", output.toString()), true,
                progress == null ? null : value -> progress.accept(0.2 + value * 0.8), length);
    }

    private static final Pattern INTEGRATED = Pattern.compile("I:\\s+(-?[0-9.]+) LUFS");

    /** Decibels needed to reach -16 LUFS, from the last summary in FFmpeg's ebur128 report. */
    private static final Pattern PEAK = Pattern.compile("Peak:\\s+(-?\\d+(?:\\.\\d+)?)\\s+dBFS");

    /**
     * The gain, plus a limiter only where the louder song could clip: the limiter is slow, and most songs
     * are brought down or stay under the ceiling anyway.
     */
    static String filter(String report) {
        String gain = gain(report);
        Matcher matcher = PEAK.matcher(report);
        double peak = Double.NaN;
        while (matcher.find()) {
            peak = Double.parseDouble(matcher.group(1));
        }
        // 0.84 is about -1.5 dBFS
        if (!Double.isNaN(peak) && peak + Double.parseDouble(gain) <= -1.5) {
            return "volume=" + gain + "dB";
        }
        return "volume=" + gain + "dB,alimiter=limit=0.84:level=false";
    }

    static String gain(String report) {
        Matcher matcher = INTEGRATED.matcher(report);
        double loudness = -70;
        while (matcher.find()) {
            loudness = Double.parseDouble(matcher.group(1));
        }
        // -70 is what the meter reports for silence; leave that as it is.
        double gain = loudness <= -70 ? 0 : Math.max(-30, Math.min(30, -16 - loudness));
        return String.format(Locale.ROOT, "%.2f", gain);
    }

    /** True if the file has a real picture track (not just a cover). */
    public boolean hasVideo(Path input) throws IOException {
        String log = run(List.of("-hide_banner", "-i", input.toString()), false);
        for (String line : log.split("\\R")) {
            if (line.contains("Video:") && !line.contains("attached pic") && !line.contains("Video: mjpeg") && !line.contains("Video: png")) {
                return true;
            }
        }
        return false;
    }

    /** The film's own {width, height, pictures a second}; zeros where FFmpeg does not say. */
    public int[] picture(Path input) throws IOException {
        String log = run(List.of("-hide_banner", "-i", input.toString()), false);
        for (String line : log.split("\\R")) {
            if (line.contains("Video:") && !line.contains("attached pic")) {
                var size = Pattern.compile("[ ,](\\d{2,5})x(\\d{2,5})").matcher(line);
                var rate = Pattern.compile("([0-9.]+) fps").matcher(line);
                if (size.find()) {
                    int fps = rate.find() ? (int) Math.round(Double.parseDouble(rate.group(1))) : 0;
                    return new int[] {Integer.parseInt(size.group(1)), Integer.parseInt(size.group(2)), fps};
                }
            }
        }
        return new int[] {0, 0, 0};
    }

    /** The picture of a film at 480 x 270, 15 pictures a second, without sound. */
    public void video(Path input, Path output) throws IOException {
        video(input, output, null);
    }

    public void video(Path input, Path output, DoubleConsumer progress) throws IOException {
        video(input, output, progress, 480, 270, 15);
    }

    /** The picture of a film at the given size and speed (the client's film settings, up to 2560 x 1440). */
    public void video(Path input, Path output, DoubleConsumer progress, int width, int height, int fps) throws IOException {
        long length = progress == null ? 0 : info(input).durationMillis();
        Files.createDirectories(output.getParent());
        String scale = "fps=" + fps + ",scale=" + width + ":" + height + ":force_original_aspect_ratio=decrease,pad=" + width + ":" + height
                + ":(ow-iw)/2:(oh-ih)/2,format=yuv420p";
        List<List<String>> encoders = List.of(
                List.of("-c:v", "h264_nvenc", "-preset", "p1", "-rc", "vbr", "-cq", "32", "-b:v", "0"),
                List.of("-c:v", "h264_qsv", "-preset", "veryfast", "-global_quality", "31"),
                List.of("-c:v", "h264_amf", "-quality", "speed", "-rc", "cqp", "-qp_i", "30", "-qp_p", "31"),
                List.of("-c:v", "libx264", "-preset", "superfast", "-crf", "30"),
                List.of("-c:v", "mpeg4", "-q:v", "9"));
        IOException last = null;
        for (int i = Math.max(0, encoder); i < encoders.size(); i++) {
            // with many processor cores decoding there is quicker than handing each picture to the graphics card and back
            var command = new java.util.ArrayList<>(List.of("-y"));
            if (Runtime.getRuntime().availableProcessors() < 8) {
                command.addAll(List.of("-hwaccel", "auto"));
            }
            command.addAll(List.of("-i", input.toString(), "-an", "-sn", "-map", "0:v:0", "-vf", scale));
            command.addAll(encoders.get(i));
            command.addAll(List.of("-movflags", "+faststart", output.toString()));
            try {
                run(command, true, progress, length);
                encoder = i; // the one that works here is tried first next time
                return;
            } catch (IOException failed) {
                last = failed;
            }
        }
        throw last;
    }

    /** The embedded cover picture as a square PNG, if the file has one. */
    public boolean cover(Path input, Path output, int size) {
        try {
            run(List.of("-y", "-i", input.toString(), "-an", "-map", "0:v:0", "-frames:v", "1", "-vf",
                    "crop='min(iw,ih)':'min(iw,ih)',scale=" + size + ":" + size, output.toString()), true);
            return Files.isRegularFile(output) && Files.size(output) > 0;
        } catch (IOException exception) {
            return false;
        }
    }

    private String run(List<String> arguments, boolean mustSucceed) throws IOException {
        return run(arguments, mustSucceed, null, 0);
    }

    private static int encoder;

    private static final Pattern OUT_TIME = Pattern.compile("out_time_us=(\\d+)");

    /** {@code progress} is told how far the output is (0 to 1) while FFmpeg works, judged by {@code durationMillis}. */
    private String run(List<String> arguments, boolean mustSucceed, DoubleConsumer progress, long durationMillis) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(executable);
        Path report = progress == null ? null : Files.createTempFile("musicxcst-progress", ".txt");
        if (report != null) {
            command.add("-progress");
            command.add(report.toString());
            command.add("-nostats");
        }
        command.addAll(arguments);
        Path log = Files.createTempFile("musicxcst-ffmpeg", ".log");
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            long deadline = System.nanoTime() + TimeUnit.HOURS.toNanos(3);
            while (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime() > deadline) {
                    process.destroyForcibly();
                    throw new IOException("FFmpeg took too long.");
                }
                if (report != null && durationMillis > 0) {
                    Matcher time = OUT_TIME.matcher(new String(Files.readAllBytes(report), StandardCharsets.UTF_8));
                    long micros = -1;
                    while (time.find()) {
                        micros = Long.parseLong(time.group(1));
                    }
                    if (micros >= 0) {
                        progress.accept(Math.min(1.0, micros / 1000.0 / durationMillis));
                    }
                }
            }
            if (progress != null) {
                progress.accept(1.0);
            }
            String text = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
            if (mustSucceed && process.exitValue() != 0) {
                String tail = text.substring(Math.max(0, text.length() - 300)).replace('\n', ' ').trim();
                throw new IOException("FFmpeg could not convert the file: " + tail);
            }
            return text;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted.", exception);
        } finally {
            Files.deleteIfExists(log);
            if (report != null) {
                Files.deleteIfExists(report);
            }
        }
    }
}
