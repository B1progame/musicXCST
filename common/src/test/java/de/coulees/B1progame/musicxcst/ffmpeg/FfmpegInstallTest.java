package de.coulees.B1progame.musicxcst.ffmpeg;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class FfmpegInstallTest {
    @TempDir
    Path dir;

    @Test
    void picksTheReleaseArchiveForEachSystem() {
        assertEquals("ffmpeg-n9.1-latest-win64-lgpl-shared-9.1.zip", FfmpegInstall.assetName("Windows 11", "amd64").orElseThrow());
        assertEquals("ffmpeg-n9.1-latest-linux64-lgpl-shared-9.1.tar.xz", FfmpegInstall.assetName("Linux", "amd64").orElseThrow());
        assertEquals("ffmpeg-n9.1-latest-linuxarm64-lgpl-shared-9.1.tar.xz", FfmpegInstall.assetName("Linux", "aarch64").orElseThrow());
        assertTrue(FfmpegInstall.assetName("Mac OS X", "aarch64").isEmpty());
    }

    @Test
    void findsTheChecksumLine() {
        assertEquals("abc", FfmpegInstall.checksumFor("zzz  other.zip\nabc  wanted.zip\n", "wanted.zip").orElseThrow());
        assertTrue(FfmpegInstall.checksumFor("abc  other.zip", "wanted.zip").isEmpty());
    }

    @Test
    void unpacksBinAndLibOnlyAndNeverOutside() throws IOException {
        Path archive = dir.resolve("a.zip");
        try (OutputStream out = Files.newOutputStream(archive); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : new String[]{"r/bin/ffmpeg", "r/lib/libx.so", "r/doc/readme", "r/bin/../../escape"}) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(1);
            }
        }
        Path target = dir.resolve("out");
        FfmpegInstall.unpack(archive, target);
        assertTrue(Files.exists(target.resolve("bin/ffmpeg")));
        assertTrue(Files.exists(target.resolve("lib/libx.so")));
        assertFalse(Files.exists(target.resolve("doc")));
        assertFalse(Files.exists(dir.resolve("escape")));
    }

    @org.junit.jupiter.api.Test
    void gainBringsSongsToTheSameLoudness() {
        assertEquals("7.30", Ffmpeg.gain("    I:         -23.3 LUFS"));
        assertEquals("-6.00", Ffmpeg.gain("I: -40.0 LUFS\n    I:         -10.0 LUFS"));
        assertEquals("0.00", Ffmpeg.gain("    I:         -70.0 LUFS"));
    }
}
