package de.coulees.B1progame.musicxcst.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CoreTest {
    @TempDir
    Path dir;

    private static byte[] random(int length) {
        byte[] data = new byte[length];
        new Random(1).nextBytes(data);
        return data;
    }

    @Test
    void wholeFileArrivesOnce() throws IOException {
        byte[] song = random(500_000);
        Sender sender = new Sender(song, 0, 100_000);
        Receiver receiver = new Receiver(dir.resolve("a.ogg"), song.length, Hashes.of(song));
        long[] bytes = {0};
        List<long[]> acks = new ArrayList<>();
        while (!sender.finished()) {
            sender.pump(64_000, (offset, data) -> {
                bytes[0] += data.length;
                try {
                    receiver.accept(offset, data);
                } catch (IOException exception) {
                    throw new AssertionError(exception);
                }
            });
            sender.ack(receiver.received());
        }
        assertEquals(song.length, bytes[0]);
        assertArrayEquals(song, Files.readAllBytes(dir.resolve("a.ogg")));
    }

    @Test
    void windowStopsSendingWithoutAcks() {
        Sender sender = new Sender(random(500_000), 0, 60_000);
        assertEquals(60 * 1024, sender.pump(1_000_000, (offset, data) -> { }));
        assertEquals(0, sender.pump(1_000_000, (offset, data) -> { }));
    }

    @Test
    void partialDownloadResumes() throws IOException {
        byte[] song = random(100_000);
        Path target = dir.resolve("b.ogg");
        try (Receiver first = new Receiver(target, song.length, Hashes.of(song))) {
            first.accept(0, java.util.Arrays.copyOf(song, 40_000));
        }
        Receiver second = new Receiver(target, song.length, Hashes.of(song));
        assertEquals(40_000, second.received());
        assertEquals(Receiver.Result.DONE, second.accept(40_000, java.util.Arrays.copyOfRange(song, 40_000, song.length)));
    }

    @Test
    void wrongOffsetIsIgnoredAndBadContentRejected() throws IOException {
        byte[] song = random(1000);
        Receiver receiver = new Receiver(dir.resolve("c.ogg"), song.length, Hashes.of(song));
        assertEquals(Receiver.Result.IGNORED, receiver.accept(500, new byte[10]));
        assertThrows(IOException.class, () -> receiver.accept(0, new byte[1000]));
        assertFalse(Files.exists(dir.resolve("c.ogg")));
        assertThrows(IOException.class, () -> new Receiver(dir.resolve("d.ogg"), -1, Hashes.of(song)));
    }

    @Test
    void listenerIsToldOnceAndOnceMoreAfterReturning() {
        Listeners listeners = new Listeners();
        UUID player = UUID.randomUUID();
        List<String> events = new ArrayList<>();
        for (Set<UUID> inRange : List.of(Set.of(player), Set.of(player), Set.<UUID>of(), Set.<UUID>of(), Set.of(player))) {
            listeners.update(inRange, id -> events.add("in"), id -> events.add("out"));
        }
        assertEquals(List.of("in", "out", "in"), events);
    }

    @Test
    void artSizeIsLimited() throws IOException {
        ArtStore store = new ArtStore(dir);
        assertEquals(64, store.put(png(2048)).length());
        assertThrows(IOException.class, () -> store.put(png(2049)));
        assertThrows(IOException.class, () -> store.put(new byte[100]));
        assertThrows(IllegalArgumentException.class, () -> store.file("../x"));
    }

    @Test
    void oldIndexLoads() throws IOException {
        Path file = dir.resolve("music-index.json");
        Files.writeString(file, "{\"entries\":[{\"musicId\":\"abc\",\"displayName\":\"Song\",\"ownerUuid\":\"u\",\"status\":\"ACTIVE\",\"previewRelativePath\":\"x\",\"designId\":\"MXC1:0\"}]}");
        SongIndex index = new SongIndex(file, Runnable::run);
        index.load();
        assertEquals("Song", index.get("abc").displayName);
        assertTrue(Files.exists(dir.resolve("music-index.json.before-1.0")));
    }

    @Test
    void artIsAdoptedWithoutReadingItAll() throws IOException {
        ArtStore store = new ArtStore(dir.resolve("art"));
        Path upload = Files.write(dir.resolve("upload"), png(64));
        String hash = Hashes.of(upload);
        assertEquals(hash, store.adopt(upload, hash));
        assertTrue(Files.exists(store.file(hash)));
        assertTrue(Files.notExists(upload));
        Path wrong = Files.write(dir.resolve("wrong"), new byte[100]);
        assertThrows(IOException.class, () -> store.adopt(wrong, hash));
    }

    @Test
    void longSongsAreMeasuredFromTheEndsOfTheFile() throws IOException {
        // an ID header at the start, one last page near the end, much more in between than is read
        byte[] data = new byte[600_000];
        java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        buffer.put(0, "OggS".getBytes()).put(28, "\u0001vorbis".getBytes()).putInt(40, 48_000);
        buffer.put(590_000, "OggS".getBytes()).putLong(590_006, 48_000L * 185);
        Path file = Files.write(dir.resolve("song.ogg"), data);
        assertEquals(185_000L, Ogg.durationMillis(file));
        assertEquals(185_000L, Ogg.durationMillis(data));
    }

    private static byte[] png(int size) {
        ByteBuffer buffer = ByteBuffer.allocate(33);
        buffer.putLong(0x89504E470D0A1A0AL).putInt(13).putInt(0x49484452).putInt(size).putInt(size);
        return buffer.array();
    }
}
