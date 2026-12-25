package de.coulees.B1progame.musicxcst.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;

/** Just enough OGG Vorbis reading to check an upload and measure its length, without any audio library. */
public final class Ogg {
    private Ogg() {
    }

    private static final int HEAD = 4096;
    /** More than the largest possible OGG page, so the last page header is always inside. */
    private static final int TAIL = 128 * 1024;

    /** The same, reading only the start and the end of the file, however long the song is. */
    public static long durationMillis(Path file) throws IOException {
        try (FileChannel channel = FileChannel.open(file)) {
            long size = channel.size();
            if (size <= HEAD + TAIL) {
                return durationMillis(Files.readAllBytes(file));
            }
            ByteBuffer ends = ByteBuffer.allocate(HEAD + TAIL);
            ends.limit(HEAD);
            fill(channel, ends, 0);
            ends.limit(HEAD + TAIL);
            fill(channel, ends, size - TAIL - HEAD);
            return durationMillis(ends.array());
        }
    }

    /** Fills the buffer to its limit; a buffer position p is read from {@code start + p}. */
    private static void fill(FileChannel channel, ByteBuffer into, long start) throws IOException {
        while (into.hasRemaining()) {
            if (channel.read(into, start + into.position()) < 0) {
                throw new IOException("The OGG file is cut off.");
            }
        }
    }

    /** The length of the file. Fails if it is not OGG Vorbis. */
    public static long durationMillis(byte[] data) throws IOException {
        int header = find(data, "\u0001vorbis", 0, Math.min(data.length, 4096));
        if (data.length < 58 || find(data, "OggS", 0, 4) != 0 || header < 0 || header + 16 > data.length) {
            throw new IOException("Not an OGG Vorbis file.");
        }
        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int sampleRate = buffer.getInt(header + 12);
        for (int at = data.length - 27; at >= 0; at--) {
            if (data[at] == 'O' && data[at + 1] == 'g' && data[at + 2] == 'g' && data[at + 3] == 'S') {
                long samples = buffer.getLong(at + 6);
                if (samples > 0 && sampleRate > 0) {
                    return samples * 1000L / sampleRate;
                }
            }
        }
        throw new IOException("The OGG file has no length.");
    }

    private static int find(byte[] data, String text, int from, int to) {
        outer:
        for (int i = from; i + text.length() <= to; i++) {
            for (int j = 0; j < text.length(); j++) {
                if (data[i + j] != (byte) text.charAt(j)) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
