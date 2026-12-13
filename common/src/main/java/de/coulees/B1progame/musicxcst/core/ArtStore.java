package de.coulees.B1progame.musicxcst.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Disc art as PNG files named by their hash. */
public final class ArtStore {
    public static final int MAX_SIZE = 2048;
    public static final int MIN_SIZE = 16;
    public static final int MAX_BYTES = 20_000_000;

    private final Path root;

    public ArtStore(Path root) {
        this.root = root;
    }

    /** Rejects anything that is not a square PNG of 16 to 2048 pixels. */
    public static void validate(byte[] png) throws IOException {
        if (png.length < 24 || png.length > MAX_BYTES) {
            throw new IOException("Disc art is too large or empty.");
        }
        ByteBuffer header = ByteBuffer.wrap(png);
        if (header.getLong(0) != 0x89504E470D0A1A0AL || header.getInt(12) != 0x49484452) {
            throw new IOException("Disc art must be a PNG.");
        }
        int width = header.getInt(16);
        int height = header.getInt(20);
        if (width != height || width < MIN_SIZE || width > MAX_SIZE) {
            throw new IOException("Disc art must be square, 16 to 2048 pixels.");
        }
    }

    public String put(byte[] png) throws IOException {
        validate(png);
        String hash = Hashes.of(png);
        Path file = file(hash);
        if (!Files.isRegularFile(file)) {
            Files.createDirectories(file.getParent());
            Files.write(file, png);
        }
        return hash;
    }

    public Path file(String hash) {
        if (!Hashes.isValid(hash)) {
            throw new IllegalArgumentException("Invalid art id.");
        }
        return root.resolve(hash + ".png");
    }
}
