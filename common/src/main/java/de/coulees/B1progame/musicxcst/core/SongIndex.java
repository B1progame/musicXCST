package de.coulees.B1progame.musicxcst.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.coulees.B1progame.musicxcst.data.MusicEntry;
import de.coulees.B1progame.musicxcst.data.MusicIndexFile;
import de.coulees.B1progame.musicxcst.data.MusicStatus;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/** The song list, held in memory. Saving happens on the given executor, never on the caller's thread. */
public final class SongIndex {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Map<String, MusicEntry> entries = new LinkedHashMap<>();
    private final Path file;
    private final Executor io;

    public SongIndex(Path file, Executor io) {
        this.file = file;
        this.io = io;
    }

    public void load() throws IOException {
        entries.clear();
        if (Files.notExists(file)) {
            return;
        }
        // A copy of the index as the previous version left it.
        Path backup = file.resolveSibling(file.getFileName() + ".before-1.0");
        if (Files.notExists(backup)) {
            Files.copy(file, backup);
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            MusicIndexFile index = GSON.fromJson(reader, MusicIndexFile.class);
            if (index == null || index.entries == null) {
                return;
            }
            for (MusicEntry entry : index.entries) {
                if (entry != null && entry.musicId != null && !entry.musicId.isBlank()) {
                    entries.put(entry.musicId, entry);
                }
            }
        }
    }

    public MusicEntry get(String id) {
        return id == null ? null : entries.get(id);
    }

    public void put(MusicEntry entry) {
        entries.put(entry.musicId, entry);
        save();
    }

    public List<MusicEntry> all() {
        List<MusicEntry> list = new ArrayList<>(entries.values());
        list.sort(Comparator.comparingLong((MusicEntry entry) -> entry.createdAtEpochMillis).reversed());
        return list;
    }

    /** Active songs of one player, newest first. */
    public List<MusicEntry> byOwner(String ownerUuid) {
        return all().stream()
                .filter(entry -> MusicStatus.ACTIVE.equals(entry.status) && ownerUuid.equals(entry.ownerUuid))
                .toList();
    }

    public long activeBytes(String ownerUuid) {
        long total = 0L;
        for (MusicEntry entry : entries.values()) {
            if (MusicStatus.ACTIVE.equals(entry.status) && (ownerUuid == null || ownerUuid.equals(entry.ownerUuid))) {
                total += entry.normalizedSizeBytes > 0L ? entry.normalizedSizeBytes : entry.fileSizeBytes;
            }
        }
        return total;
    }

    public void save() {
        MusicIndexFile index = new MusicIndexFile();
        index.entries = new ArrayList<>(entries.values());
        io.execute(() -> {
            String json = GSON.toJson(index);
            try {
                Files.createDirectories(file.getParent());
                Path temp = file.resolveSibling(file.getFileName() + ".tmp");
                Files.writeString(temp, json, StandardCharsets.UTF_8);
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException exception) {
                throw new java.io.UncheckedIOException(exception);
            }
        });
    }
}
