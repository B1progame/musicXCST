package de.coulees.B1progame.musicxcst.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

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
        validate(png, png.length);
    }

    /** {@code header} is the start of a file of {@code length} bytes. */
    private static void validate(byte[] header, long length) throws IOException {
        if (header.length < 24 || length > MAX_BYTES) {
            throw new IOException("Disc art is too large or empty.");
        }
        ByteBuffer png = ByteBuffer.wrap(header);
        if (png.getLong(0) != 0x89504E470D0A1A0AL || png.getInt(12) != 0x49484452) {
            throw new IOException("Disc art must be a PNG.");
        }
        int width = png.getInt(16);
        int height = png.getInt(20);
        if (width != height || width < MIN_SIZE || width > MAX_SIZE) {
            throw new IOException("Disc art must be square, 16 to 2048 pixels.");
        }
    }

    /**
     * Takes over a file whose hash the caller has already verified, without reading or hashing it again.
     * The file is gone from its old place afterwards.
     */
    public String adopt(Path verified, String hash) throws IOException {
        try (InputStream input = Files.newInputStream(verified)) {
            validate(input.readNBytes(24), Files.size(verified));
        }
        Path file = file(hash);
        Files.createDirectories(file.getParent());
        Files.move(verified, file, StandardCopyOption.REPLACE_EXISTING);
        return hash;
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
