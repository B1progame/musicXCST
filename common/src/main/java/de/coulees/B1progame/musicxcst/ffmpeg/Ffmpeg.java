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
        Files.createDirectories(output.getParent());
        String measured = run(List.of("-hide_banner", "-nostats", "-i", input.toString(), "-vn", "-map", "a:0",
                "-af", "ebur128=framelog=verbose", "-f", "null", "-"), true);
        run(List.of("-y", "-i", input.toString(), "-vn", "-map", "a:0",
                "-af", "volume=" + gain(measured) + "dB,alimiter=limit=0.84:level=false",
                "-c:a", "libvorbis", "-b:a", Math.max(64, Math.min(320, bitrateKbps)) + "k",
                "-ar", "48000", "-ac", "2", output.toString()), true);
    }

    private static final Pattern INTEGRATED = Pattern.compile("I:\\s+(-?[0-9.]+) LUFS");

    /** Decibels needed to reach -16 LUFS, from the last summary in FFmpeg's ebur128 report. */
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
        List<String> command = new ArrayList<>();
        command.add(executable);
        command.addAll(arguments);
        Path log = Files.createTempFile("musicxcst-ffmpeg", ".log");
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            if (!process.waitFor(10, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new IOException("FFmpeg took too long.");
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
        }
    }
}
