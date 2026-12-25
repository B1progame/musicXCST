package de.coulees.B1progame.musicxcst.client;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.core.Hashes;
import de.coulees.B1progame.musicxcst.core.Receiver;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Songs and disc art cached on this computer, named by hash. Each file is fetched at most once at a time. */
public final class Downloads {
    private static final long CACHE_LIMIT = 1024L * 1024L * 1024L;

    private static final Map<String, Receiver> ACTIVE = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();

    private Downloads() {
    }

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(Musicxcst.MOD_ID).resolve("cache");
    }

    public static Path path(int kind, String hash) {
        return folder().resolve(hash + (kind == Packets.ART ? ".png" : kind == Packets.VIDEO ? ".mp4" : ".ogg"));
    }

    public static boolean has(int kind, String hash) {
        return Files.isRegularFile(path(kind, hash));
    }

    /** Starts a download unless the file is here or already on its way. {@code size} may be -1 if unknown. */
    public static void request(int kind, String hash, long size) {
        if (!Hashes.isValid(hash) || has(kind, hash) || ACTIVE.containsKey(hash) || FAILED.contains(hash)) {
            return;
        }
        Path target = path(kind, hash);
        try {
            Files.createDirectories(target.getParent());
            Path part = target.resolveSibling(target.getFileName() + ".part");
            long offset = 0;
            if (size > 0) {
                Receiver receiver = new Receiver(target, size, hash);
                ACTIVE.put(hash, receiver);
                offset = receiver.received();
            } else {
                Files.deleteIfExists(part);
                ACTIVE.put(hash, null);
            }
            SIZES.put(hash, new Pending(kind, size));
            ClientMusic.send(new Packets.FileRequest(kind, hash, offset));
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Cannot cache {}: {}", hash, exception.getMessage());
        }
    }

    private record Pending(int kind, long size) {
    }

    private static final Map<String, Pending> SIZES = new java.util.concurrent.ConcurrentHashMap<>();

    static void chunk(Packets.FileChunk chunk) {
        Pending pending = SIZES.get(chunk.hash());
        if (pending == null) {
            return;
        }
        try {
            Receiver receiver = ACTIVE.get(chunk.hash());
            if (receiver == null) {
                // Art and warm-ups do not announce a size: the end is found by the hash.
                unsized(chunk, pending);
                return;
            }
            Receiver.Result result = receiver.accept(chunk.offset(), chunk.data());
            if (result == Receiver.Result.IGNORED) {
                return;
            }
            ClientMusic.send(new Packets.FileAck(chunk.hash(), receiver.received()));
            if (result == Receiver.Result.DONE) {
                finished(chunk.hash());
            }
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Download of {} failed: {}", chunk.hash(), exception.getMessage());
            fail(chunk.hash());
        }
    }

    private static void unsized(Packets.FileChunk chunk, Pending pending) throws IOException {
        Path target = path(pending.kind, chunk.hash());
        Path part = target.resolveSibling(target.getFileName() + ".part");
        long have = Files.exists(part) ? Files.size(part) : 0;
        if (chunk.offset() != have) {
            return;
        }
        Files.write(part, chunk.data(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        have += chunk.data().length;
        ClientMusic.send(new Packets.FileAck(chunk.hash(), have));
        if (have >= chunk.size()) {
            if (!chunk.hash().equals(Hashes.of(part))) {
                Files.delete(part);
                throw new IOException("Checksum does not match.");
            }
            Files.move(part, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            finished(chunk.hash());
        }
    }

    private static void finished(String hash) {
        ACTIVE.remove(hash);
        SIZES.remove(hash);
        net.minecraft.util.Util.nonCriticalIoPool().execute(Downloads::prune);
    }

    static void refused(Packets.FileAck ack) {
        if (ack.received() < 0 && SIZES.containsKey(ack.hash())) {
            fail(ack.hash());
        }
    }

    private static void fail(String hash) {
        Receiver receiver = ACTIVE.remove(hash);
        if (receiver != null) {
            receiver.discard();
        }
        SIZES.remove(hash);
        FAILED.add(hash);
        ClientMusic.send(new Packets.FileAck(hash, -1));
    }

    /** The partly downloaded file and the bytes so far, or null if nothing is on the way. */
    static Path part(String hash) {
        Pending pending = SIZES.get(hash);
        if (pending == null) {
            return null;
        }
        Path target = path(pending.kind, hash);
        return target.resolveSibling(target.getFileName() + ".part");
    }

    static boolean active(String hash) {
        return SIZES.containsKey(hash);
    }

    static long received(String hash) {
        Receiver receiver = ACTIVE.get(hash);
        return receiver == null ? 0 : receiver.received();
    }

    static void clear() {
        for (Receiver receiver : ACTIVE.values()) {
            if (receiver != null) {
                try {
                    receiver.close();
                } catch (IOException ignored) {
                    // kept as a partial file and resumed later
                }
            }
        }
        ACTIVE.clear();
        SIZES.clear();
        FAILED.clear();
    }

    /** Removes the least recently used files once the cache is over its limit. */
    private static void prune() {
        try (var paths = Files.list(folder())) {
            var files = new java.util.ArrayList<>(paths.filter(Files::isRegularFile).toList());
            long total = 0;
            for (Path file : files) {
                total += Files.size(file);
            }
            if (total <= CACHE_LIMIT) {
                return;
            }
            files.sort(Comparator.comparing(Downloads::modified));
            for (Path file : files) {
                if (total <= CACHE_LIMIT) {
                    return;
                }
                long size = Files.size(file);
                Files.delete(file);
                total -= size;
            }
        } catch (IOException exception) {
            Musicxcst.LOGGER.debug("Could not trim the music cache: {}", exception.getMessage());
        }
    }

    private static FileTime modified(Path file) {
        try {
            return Files.getLastModifiedTime(file);
        } catch (IOException exception) {
            return FileTime.fromMillis(0);
        }
    }
}
