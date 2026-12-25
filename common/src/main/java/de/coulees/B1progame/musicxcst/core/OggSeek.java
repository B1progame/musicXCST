package de.coulees.B1progame.musicxcst.core;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;

/**
 * Starts an OGG Vorbis stream near a moment without decoding what comes before: the header pages, then the pages
 * from just before that moment, numbered as if nothing had been left out.
 */
public final class OggSeek {
    private static final int[] CRC = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int r = i << 24;
            for (int bit = 0; bit < 8; bit++) {
                r = r < 0 ? r << 1 ^ 0x04c11db7 : r << 1;
            }
            CRC[i] = r;
        }
    }

    /** {@code sample} is the moment the returned stream starts at, per channel. */
    public record Cut(InputStream stream, long sample) {
    }

    private OggSeek() {
    }

    private static byte[] page(InputStream in) throws IOException {
        byte[] head = in.readNBytes(27);
        if (head.length < 27 || head[0] != 'O' || head[1] != 'g' || head[2] != 'g' || head[3] != 'S') {
            return null;
        }
        byte[] table = in.readNBytes(head[26] & 255);
        int body = 0;
        for (byte b : table) {
            body += b & 255;
        }
        byte[] rest = in.readNBytes(body);
        if (table.length < (head[26] & 255) || rest.length < body) {
            return null;
        }
        byte[] page = new byte[27 + table.length + body];
        System.arraycopy(head, 0, page, 0, 27);
        System.arraycopy(table, 0, page, 27, table.length);
        System.arraycopy(rest, 0, page, 27 + table.length, body);
        return page;
    }

    private static long read(byte[] page, int at, int bytes) {
        long value = 0;
        for (int i = bytes - 1; i >= 0; i--) {
            value = value << 8 | page[at + i] & 255;
        }
        return value;
    }

    private static void number(byte[] page, int number) {
        for (int i = 0; i < 4; i++) {
            page[18 + i] = (byte) (number >>> 8 * i);
            page[22 + i] = 0;
        }
        int crc = 0;
        for (byte b : page) {
            crc = crc << 8 ^ CRC[(crc >>> 24 ^ b) & 255];
        }
        for (int i = 0; i < 4; i++) {
            page[22 + i] = (byte) (crc >>> 8 * i);
        }
    }

    /**
     * Cuts off what lies before {@code wanted} samples. Null if there is nothing to gain or the file is not as
     * expected; the stream is used up then.
     */
    public static Cut near(Opener source, long wanted) throws IOException {
        InputStream in = new BufferedInputStream(source.open(), 64 * 1024);
        ByteArrayOutputStream headers = new ByteArrayOutputStream();
        int pages = 0;
        byte[] page = page(in);
        // the header pages are those before the first sample
        while (page != null && read(page, 6, 8) == 0) {
            headers.writeBytes(page);
            pages++;
            page = page(in);
        }
        long before = 0;
        long start = 0;
        int first = -1;
        for (int index = 0; page != null; index++) {
            long end = read(page, 6, 8);
            // a page that does not continue a packet from the one before is a clean place to start
            boolean clean = (page[5] & 1) == 0;
            if (clean && before <= wanted) {
                start = before;
                first = index;
            }
            if (end >= 0) {
                before = end;
            }
            if (before > wanted) {
                break;
            }
            page = page(in);
        }
        in.close();
        if (first <= 0 || start == 0) {
            return null;
        }
        InputStream again = new BufferedInputStream(source.open(), 64 * 1024);
        for (int i = 0; i < pages + first; i++) {
            page(again);
        }
        return new Cut(new SequenceInputStream(new ByteArrayInputStream(headers.toByteArray()), renumbered(again, pages)), start);
    }

    private static InputStream renumbered(InputStream in, int from) {
        return new InputStream() {
            private byte[] page = new byte[0];
            private int at;
            private int number = from;

            private boolean fill() throws IOException {
                if (at < page.length) {
                    return true;
                }
                byte[] next = page(in);
                if (next == null) {
                    return false;
                }
                number(next, number++);
                page = next;
                at = 0;
                return true;
            }

            @Override
            public int read() throws IOException {
                return fill() ? page[at++] & 255 : -1;
            }

            @Override
            public int read(byte[] into, int offset, int length) throws IOException {
                if (length == 0) {
                    return 0;
                }
                if (!fill()) {
                    return -1;
                }
                int n = Math.min(length, page.length - at);
                System.arraycopy(page, at, into, offset, n);
                at += n;
                return n;
            }

            @Override
            public void close() throws IOException {
                in.close();
            }
        };
    }

    public interface Opener {
        InputStream open() throws IOException;
    }
}
