package de.coulees.B1progame.musicxcst.ffmpeg;

import de.coulees.B1progame.musicxcst.core.Hashes;
import org.tukaani.xz.XZInputStream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.DoubleConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Downloads one fixed FFmpeg release line (LGPL, shared) into the player's own game folder. */
public final class FfmpegInstall {
    private static final String RELEASE = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/";
    private static final String LINE = "9.1";

    private FfmpegInstall() {
    }

    /** The archive for this system, or empty if there is no automatic download for it. */
    public static Optional<String> assetName(String osName, String archName) {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = archName.toLowerCase(Locale.ROOT);
        boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
        boolean arm = arch.equals("aarch64") || arch.equals("arm64");
        String platform;
        if (os.startsWith("windows") && x64) {
            platform = "win64";
        } else if (os.startsWith("linux") && (x64 || arm)) {
            platform = x64 ? "linux64" : "linuxarm64";
        } else {
            return Optional.empty();
        }
        String extension = platform.equals("win64") ? ".zip" : ".tar.xz";
        return Optional.of("ffmpeg-n" + LINE + "-latest-" + platform + "-lgpl-shared-" + LINE + extension);
    }

    public static String executableName() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows") ? "ffmpeg.exe" : "ffmpeg";
    }

    public static Optional<Path> installed(Path folder) {
        Path executable = folder.resolve("bin").resolve(executableName());
        // The marker is written last, so a half-unpacked folder is never used.
        return Files.isRegularFile(executable) && Files.isRegularFile(folder.resolve("complete"))
                ? Optional.of(executable)
                : Optional.empty();
    }

    /** Blocking. Interrupt the thread to cancel. */
    public static Path install(Path folder, DoubleConsumer progress) throws IOException, InterruptedException {
        String name = assetName(System.getProperty("os.name", ""), System.getProperty("os.arch", ""))
                .orElseThrow(() -> new IOException("There is no automatic FFmpeg download for this system."));
        deleteTree(folder);
        Files.createDirectories(folder);
        Path archive = folder.resolve(name);
        try (HttpClient http = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(15))
                .build()) {
            String sums = http.send(request("checksums.sha256"), HttpResponse.BodyHandlers.ofString()).body();
            String expected = checksumFor(sums, name)
                    .orElseThrow(() -> new IOException("No checksum is published for " + name + "."));
            HttpResponse<InputStream> response = http.send(request(name), HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new IOException("Download failed: HTTP " + response.statusCode());
            }
            long total = response.headers().firstValueAsLong("content-length").orElse(0L);
            MessageDigest digest = Hashes.digest();
            try (InputStream input = response.body(); OutputStream output = Files.newOutputStream(archive)) {
                byte[] buffer = new byte[64 * 1024];
                long done = 0L;
                for (int read; (read = input.read(buffer)) >= 0; ) {
                    if (Thread.interrupted()) {
                        throw new InterruptedException("Cancelled.");
                    }
                    output.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    done += read;
                    progress.accept(total > 0L ? (double) done / total : 0.0);
                }
            }
            if (!Hashes.hex(digest).equalsIgnoreCase(expected)) {
                throw new IOException("The download is damaged (checksum mismatch). Try again.");
            }
        }
        unpack(archive, folder);
        Files.delete(archive);
        Path executable = folder.resolve("bin").resolve(executableName());
        if (!Files.isRegularFile(executable)) {
            throw new IOException("The archive did not contain FFmpeg.");
        }
        executable.toFile().setExecutable(true, true);
        if (!Ffmpeg.works(executable.toString())) {
            throw new IOException("The downloaded FFmpeg does not start on this computer.");
        }
        Files.createFile(folder.resolve("complete"));
        return executable;
    }

    private static HttpRequest request(String name) {
        return HttpRequest.newBuilder(URI.create(RELEASE + name)).header("User-Agent", "MusicXCST").build();
    }

    public static Optional<String> checksumFor(String sums, String name) {
        return sums.lines()
                .map(line -> line.trim().split("\\s+"))
                .filter(parts -> parts.length == 2 && parts[1].replaceFirst("^\\*", "").equals(name))
                .map(parts -> parts[0])
                .findFirst();
    }

    /** Unpacks only bin/ and lib/: the shared build needs both. */
    public static void unpack(Path archive, Path folder) throws IOException {
        if (archive.getFileName().toString().endsWith(".zip")) {
            try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
                for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                    Path target = target(folder, entry.getName());
                    if (target != null && !entry.isDirectory()) {
                        Files.createDirectories(target.getParent());
                        Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        } else {
            try (InputStream tar = new XZInputStream(Files.newInputStream(archive))) {
                unpackTar(tar, folder);
            }
        }
    }

    private static void unpackTar(InputStream tar, Path folder) throws IOException {
        record Link(Path at, String to) {
        }
        List<Link> links = new ArrayList<>();
        byte[] header = new byte[512];
        while (tar.readNBytes(header, 0, 512) == 512 && header[0] != 0) {
            String name = text(header, 0, 100);
            String prefix = text(header, 345, 155);
            if (!prefix.isEmpty()) {
                name = prefix + "/" + name;
            }
            long size = Long.parseLong("0" + text(header, 124, 12).trim(), 8);
            char type = (char) header[156];
            Path target = target(folder, name);
            if (target != null && (type == '0' || type == 0)) {
                Files.createDirectories(target.getParent());
                try (OutputStream output = Files.newOutputStream(target)) {
                    for (long left = size; left > 0; ) {
                        byte[] chunk = tar.readNBytes((int) Math.min(65536, left));
                        if (chunk.length == 0) {
                            throw new IOException("The archive ends too early.");
                        }
                        output.write(chunk);
                        left -= chunk.length;
                    }
                }
                tar.skipNBytes((512 - size % 512) % 512);
                continue;
            }
            if (target != null && type == '2') {
                links.add(new Link(target, text(header, 157, 100)));
            }
            tar.skipNBytes(size + (512 - size % 512) % 512);
        }
        // Library names are links to the versioned files; only links that stay inside lib/ or bin/ are made.
        for (int pass = 0; pass < 3 && !links.isEmpty(); pass++) {
            for (var iterator = links.iterator(); iterator.hasNext(); ) {
                Link link = iterator.next();
                Path source = link.at().resolveSibling(link.to()).normalize();
                if (source.startsWith(folder) && Files.isRegularFile(source)) {
                    Files.createDirectories(link.at().getParent());
                    try {
                        Files.createSymbolicLink(link.at(), link.at().getParent().relativize(source));
                    } catch (IOException | UnsupportedOperationException exception) {
                        Files.copy(source, link.at(), StandardCopyOption.REPLACE_EXISTING);
                    }
                    iterator.remove();
                }
            }
        }
    }

    /** "release-name/bin/x" becomes folder/bin/x; anything else, or anything escaping, is skipped. */
    private static Path target(Path folder, String entryName) {
        String name = entryName.replace('\\', '/');
        String relative = name.substring(name.indexOf('/') + 1);
        if (!(relative.startsWith("bin/") || relative.startsWith("lib/")) || relative.contains("..")) {
            return null;
        }
        Path target = folder.resolve(relative).normalize();
        return target.startsWith(folder) ? target : null;
    }

    private static String text(byte[] header, int offset, int length) {
        int end = offset;
        while (end < offset + length && header[end] != 0) {
            end++;
        }
        return new String(header, offset, end - offset, StandardCharsets.UTF_8);
    }

    private static void deleteTree(Path root) throws IOException {
        if (Files.notExists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }
}
