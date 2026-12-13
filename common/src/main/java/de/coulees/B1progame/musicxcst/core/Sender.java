package de.coulees.B1progame.musicxcst.core;

import java.util.Arrays;

/** Pushes one file to one receiver: at most {@code window} unacknowledged bytes, {@code perTick} bytes per tick. */
public final class Sender {
    public static final int CHUNK_BYTES = 30 * 1024;

    private final byte[] data;
    private final int window;
    private long sent;
    private long acked;

    public Sender(byte[] data, long offset, int window) {
        this.data = data;
        this.window = window;
        this.sent = Math.max(0L, Math.min(offset, data.length));
        this.acked = this.sent;
    }

    public interface ChunkSink {
        void accept(long offset, byte[] bytes);
    }

    /** Sends the next chunks and returns how many bytes went out. */
    public int pump(int perTick, ChunkSink sink) {
        int out = 0;
        while (sent < data.length && sent - acked < window && out < perTick) {
            int length = (int) Math.min(CHUNK_BYTES, data.length - sent);
            sink.accept(sent, Arrays.copyOfRange(data, (int) sent, (int) sent + length));
            sent += length;
            out += length;
        }
        return out;
    }

    public void ack(long received) {
        if (received > acked && received <= sent) {
            acked = received;
        }
    }

    public boolean finished() {
        return acked >= data.length;
    }

    public long size() {
        return data.length;
    }
}
