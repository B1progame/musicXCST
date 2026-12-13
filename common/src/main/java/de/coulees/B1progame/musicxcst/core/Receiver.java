package de.coulees.B1progame.musicxcst.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;

/** Receives one file in order, into {@code <target>.part}. Resumes a partial file and verifies the hash at the end. */
public final class Receiver implements AutoCloseable {
    public enum Result { MORE, DONE, IGNORED }

    private final Path target;
    private final Path part;
    private final long size;
    private final String sha256;
    private final MessageDigest digest = Hashes.digest();
    private FileChannel channel;
    private long received;

    public Receiver(Path target, long size, String sha256) throws IOException {
        if (size <= 0L || !Hashes.isValid(sha256)) {
            throw new IOException("Invalid transfer metadata.");
        }
        this.target = target;
        this.part = target.resolveSibling(target.getFileName() + ".part");
        this.size = size;
        this.sha256 = sha256;
        Files.createDirectories(target.getParent());
        if (Files.isRegularFile(part) && Files.size(part) < size) {
            byte[] buffer = new byte[64 * 1024];
            try (InputStream input = Files.newInputStream(part)) {
                for (int read; (read = input.read(buffer)) >= 0; ) {
                    digest.update(buffer, 0, read);
                    received += read;
                }
            }
        } else {
            Files.deleteIfExists(part);
        }
        this.channel = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
    }

    public long received() {
        return received;
    }

    public long size() {
        return size;
    }

    public Path part() {
        return part;
    }

    /** A chunk that is not the next one is ignored; one that overruns the file is an error. */
    public Result accept(long offset, byte[] data) throws IOException {
        if (channel == null || offset != received) {
            return Result.IGNORED;
        }
        if (data.length == 0 || received + data.length > size) {
            discard();
            throw new IOException("Transfer is longer than announced.");
        }
        ByteBuffer buffer = ByteBuffer.wrap(data);
        while (buffer.hasRemaining()) {
            channel.write(buffer);
        }
        digest.update(data);
        received += data.length;
        if (received < size) {
            return Result.MORE;
        }
        close();
        if (!Hashes.hex(digest).equals(sha256)) {
            Files.deleteIfExists(part);
            throw new IOException("Checksum does not match.");
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        return Result.DONE;
    }

    public void discard() {
        try {
            close();
            Files.deleteIfExists(part);
        } catch (IOException ignored) {
            // the partial file is replaced on the next attempt
        }
    }

    @Override
    public void close() throws IOException {
        if (channel != null) {
            channel.close();
            channel = null;
        }
    }
}
