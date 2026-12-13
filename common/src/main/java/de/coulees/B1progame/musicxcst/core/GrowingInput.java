package de.coulees.B1progame.musicxcst.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/** Reads a file that is still being written, waiting for more while the writer is alive. */
public final class GrowingInput extends InputStream {
    private static final int STALL_MILLIS = 5_000;

    private final InputStream input;
    private final BooleanSupplier growing;

    public GrowingInput(Path file, BooleanSupplier growing) throws IOException {
        this.input = Files.newInputStream(file);
        this.growing = growing;
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int waited = 0;
        while (true) {
            // Ask first: a writer that finishes between the read and the question must not cut the end off.
            boolean more = growing.getAsBoolean();
            int read = input.read(buffer, offset, length);
            if (read > 0 || length == 0) {
                return read;
            }
            if (!more || waited >= STALL_MILLIS) {
                return -1;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return -1;
            }
            waited += 20;
        }
    }

    @Override
    public void close() throws IOException {
        input.close();
    }
}
