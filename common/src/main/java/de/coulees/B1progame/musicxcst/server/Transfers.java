package de.coulees.B1progame.musicxcst.server;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.core.Hashes;
import de.coulees.B1progame.musicxcst.core.Receiver;
import de.coulees.B1progame.musicxcst.core.Sender;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** Downloads to players and uploads from them. File reads happen off the server thread. */
final class Transfers {
    private static final int WINDOW = 1024 * 1024;
    private static final int MAX_PER_PLAYER = 4;

    private final Map<UUID, Map<String, Sender>> downloads = new HashMap<>();
    private final Map<UUID, Upload> uploads = new HashMap<>();
    /** Finished uploads by hash, waiting for a disc to be written from them. */
    private final Map<String, Path> uploaded = new HashMap<>();

    private record Upload(int kind, String hash, Receiver receiver) {
    }

    void download(MinecraftServer server, ServerPlayer player, Packets.FileRequest request, Path file) {
        UUID id = player.getUUID();
        Musicxcst.io().execute(() -> {
            byte[] data;
            try {
                data = file == null ? null : Files.readAllBytes(file);
            } catch (IOException exception) {
                data = null;
            }
            byte[] bytes = data;
            server.execute(() -> {
                if (bytes == null) {
                    Musicxcst.platform().send(player, new Packets.FileAck(request.hash(), -1));
                    return;
                }
                Map<String, Sender> mine = downloads.computeIfAbsent(id, key -> new LinkedHashMap<>());
                if (mine.size() < MAX_PER_PLAYER || mine.containsKey(request.hash())) {
                    mine.put(request.hash(), new Sender(bytes, request.offset(), WINDOW));
                }
            });
        });
    }

    void ack(ServerPlayer player, Packets.FileAck ack) {
        Map<String, Sender> mine = downloads.get(player.getUUID());
        if (mine == null) {
            return;
        }
        Sender sender = mine.get(ack.hash());
        if (sender != null) {
            sender.ack(ack.received());
            if (ack.received() < 0 || sender.finished()) {
                mine.remove(ack.hash());
            }
        }
    }

    /** Called every tick: each player gets at most one tick's share, spread over their downloads. */
    void tick(Function<UUID, ServerPlayer> players, int bytesPerSecond) {
        downloads.forEach((id, mine) -> {
            ServerPlayer player = players.apply(id);
            if (player == null) {
                return;
            }
            int budget = Math.max(Sender.CHUNK_BYTES, bytesPerSecond / 20);
            for (Map.Entry<String, Sender> entry : mine.entrySet()) {
                if (budget <= 0) {
                    break;
                }
                budget -= entry.getValue().pump(budget, (offset, data) ->
                        Musicxcst.platform().send(player, new Packets.FileChunk(entry.getKey(), offset, data, entry.getValue().size())));
            }
        });
    }

    void startUpload(ServerPlayer player, Packets.UploadStart start, Path tempFolder, long maxSize) {
        cancel(player.getUUID());
        boolean allowed = Hashes.isValid(start.hash()) && start.size() > 0 && start.size() <= maxSize
                && (start.kind() == Packets.AUDIO || start.kind() == Packets.ART || start.kind() == Packets.VIDEO);
        if (!allowed) {
            Musicxcst.platform().send(player, new Packets.FileAck(start.hash(), -1));
            return;
        }
        try {
            Path target = tempFolder.resolve(player.getUUID() + "-" + start.hash());
            if (Files.isRegularFile(target) && Files.size(target) == start.size()) {
                uploaded.put(start.hash(), target);
                Musicxcst.platform().send(player, new Packets.FileAck(start.hash(), start.size()));
                return;
            }
            Receiver receiver = new Receiver(target, start.size(), start.hash());
            uploads.put(player.getUUID(), new Upload(start.kind(), start.hash(), receiver));
            Musicxcst.platform().send(player, new Packets.FileAck(start.hash(), receiver.received()));
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Could not prepare an upload: {}", exception.getMessage());
            Musicxcst.platform().send(player, new Packets.FileAck(start.hash(), -1));
        }
    }

    void uploadChunk(ServerPlayer player, Packets.FileChunk chunk, Path tempFolder) {
        Upload upload = uploads.get(player.getUUID());
        if (upload == null || !upload.hash.equals(chunk.hash())) {
            return;
        }
        try {
            Receiver.Result result = upload.receiver.accept(chunk.offset(), chunk.data());
            if (result == Receiver.Result.IGNORED) {
                return;
            }
            if (result == Receiver.Result.DONE) {
                uploads.remove(player.getUUID());
                uploaded.put(upload.hash, tempFolder.resolve(player.getUUID() + "-" + upload.hash));
            }
            Musicxcst.platform().send(player, new Packets.FileAck(upload.hash, upload.receiver.received()));
        } catch (IOException exception) {
            uploads.remove(player.getUUID());
            upload.receiver.discard();
            Musicxcst.LOGGER.warn("Upload from {} rejected: {}", player.getName().getString(), exception.getMessage());
            Musicxcst.platform().send(player, new Packets.FileAck(upload.hash, -1));
        }
    }

    /** The finished upload of this player with this hash, or null. */
    Path uploaded(ServerPlayer player, String hash) {
        Path file = uploaded.get(hash);
        return file != null && file.getFileName().toString().startsWith(player.getUUID().toString())
                && Files.isRegularFile(file) ? file : null;
    }

    void cancel(UUID player) {
        Upload upload = uploads.remove(player);
        if (upload != null) {
            try {
                upload.receiver.close();
            } catch (IOException ignored) {
                // the partial file is replaced on the next attempt
            }
        }
    }

    void clear() {
        new java.util.ArrayList<>(uploads.keySet()).forEach(this::cancel);
        downloads.clear();
        uploaded.clear();
    }

    void forget(UUID player) {
        cancel(player);
        downloads.remove(player);
    }
}
