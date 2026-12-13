package de.coulees.B1progame.musicxcst.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.block.entity.CdWriterBlockEntity;
import de.coulees.B1progame.musicxcst.config.CstMusicConfig;
import de.coulees.B1progame.musicxcst.core.ArtStore;
import de.coulees.B1progame.musicxcst.core.Hashes;
import de.coulees.B1progame.musicxcst.core.Ogg;
import de.coulees.B1progame.musicxcst.core.SongIndex;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.MusicEntry;
import de.coulees.B1progame.musicxcst.data.MusicStatus;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.menu.CdWriterMenu;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Everything the server side of the mod does. All methods run on the server thread. */
public final class MusicServer {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Jukeboxes jukeboxes = new Jukeboxes(this);
    private final Speakers speakers = new Speakers(this);
    private final Transfers transfers = new Transfers();
    private MinecraftServer server;
    private CstMusicConfig config = new CstMusicConfig();
    private SongIndex index;
    private ArtStore art;
    private Path data;
    private Path imports;
    private Path songs;

    public Speakers speakers() {
        return speakers;
    }

    public Jukeboxes jukeboxes() {
        return jukeboxes;
    }

    SongIndex index() {
        return index;
    }

    CstMusicConfig config() {
        return config;
    }

    public void started(MinecraftServer server) {
        this.server = server;
        load();
    }

    public void load() {
        Path world = server.getWorldPath(LevelResource.ROOT);
        data = world.resolve("data").resolve(Musicxcst.MOD_ID);
        config = loadConfig(server.getServerDirectory().resolve("config").resolve("musicxcst.json"));
        imports = world.resolve(config.serverImportFolder).normalize();
        songs = world.resolve(config.serverNormalizedAudioFolder).normalize();
        art = new ArtStore(data.resolve("art"));
        index = new SongIndex(data.resolve("music-index.json"), Musicxcst.io());
        try {
            index.load();
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("MusicXCST could not read the song index in " + data, exception);
        }
        jukeboxes.loadSettings(data.resolve("jukebox-settings.json"));
    }

    public void stopping() {
        speakers.clear();
        server = null;
        transfers.clear();
    }

    public void tick() {
        if (server == null) {
            return;
        }
        transfers.tick(server.getPlayerList()::getPlayer, config.transferBytesPerSecond);
        if (server.getTickCount() % 10 == 0) {
            jukeboxes.tick(server);
            speakers.tick(server);
        }
    }

    public void disconnected(ServerPlayer player) {
        transfers.forget(player.getUUID());
        jukeboxes.forget(player.getUUID());
        speakers.forget(player.getUUID());
    }

    /** Every message from a client arrives here. */
    public void receive(ServerPlayer player, CustomPacketPayload payload) {
        if (server == null) {
            return;
        }
        switch (payload) {
            case Packets.FileRequest request -> transfers.download(server, player, request, file(request.kind(), request.hash()));
            case Packets.FileAck ack -> transfers.ack(player, ack);
            case Packets.UploadStart start -> transfers.startUpload(player, start, temp(),
                    start.kind() == Packets.ART ? ArtStore.MAX_BYTES : config.maxFileSizeBytes);
            case Packets.FileChunk chunk -> transfers.uploadChunk(player, chunk, temp());
            case Packets.JukeboxSettings settings -> jukeboxes.changeSettings(player, settings);
            case Packets.WriteDisc write -> writeDisc(player, write);
            default -> {
            }
        }
    }

    private Path temp() {
        return data.resolve("uploads");
    }

    /** The file behind a hash, or null. Only files the index knows are ever served. */
    private Path file(int kind, String hash) {
        if (!Hashes.isValid(hash)) {
            return null;
        }
        if (kind == Packets.ART) {
            return art.file(hash);
        }
        for (MusicEntry entry : index.all()) {
            if (MusicStatus.ACTIVE.equals(entry.status) && hash.equals(entry.normalizedSha256)) {
                return audioFile(entry);
            }
        }
        return null;
    }

    private Path audioFile(MusicEntry entry) {
        boolean normalized = entry.normalizedRelativePath != null && !entry.normalizedRelativePath.isBlank();
        Path root = normalized ? songs : imports;
        String relative = normalized ? entry.normalizedRelativePath : entry.safeRelativePath;
        if (relative == null || relative.isBlank()) {
            return null;
        }
        Path file = root.resolve(relative).normalize();
        return file.startsWith(root) && Files.isRegularFile(file) ? file : null;
    }

    Packets.Play playPacket(MusicEntry entry, BlockPos pos, long elapsed, int radius, boolean looping, int volume) {
        Path file = audioFile(entry);
        if (file == null || entry.normalizedSha256 == null) {
            entry.status = MusicStatus.MISSING;
            index.save();
            return null;
        }
        return new Packets.Play(pos, clip(entry.displayName), entry.normalizedSha256, file.toFile().length(), elapsed,
                radius, looping, volume, entry.artHash == null ? "" : entry.artHash, entry.durationMillis);
    }

    void saveJukeboxSettings(String json) {
        Path file = data.resolve("jukebox-settings.json");
        Musicxcst.io().execute(() -> {
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, json, StandardCharsets.UTF_8);
            } catch (IOException exception) {
                Musicxcst.LOGGER.warn("Could not save jukebox settings: {}", exception.getMessage());
            }
        });
    }

    public void openJukeboxSettings(ServerPlayer player, BlockPos pos) {
        jukeboxes.openSettings(player, pos);
    }

    public void openCdWriter(ServerPlayer player, BlockPos pos) {
        if (player.level().getBlockEntity(pos) instanceof CdWriterBlockEntity writer && player.blockPosition().distSqr(pos) <= 64.0) {
            Musicxcst.platform().openCdWriter(player, writer, pos.immutable());
            sendSongs(player);
        }
    }

    private void sendSongs(ServerPlayer player) {
        List<Packets.Song> mine = index.byOwner(player.getUUID().toString()).stream()
                .filter(entry -> entry.normalizedSha256 != null)
                .limit(200)
                .map(entry -> new Packets.Song(clip(entry.displayName), entry.normalizedSha256))
                .toList();
        Musicxcst.platform().send(player, new Packets.Songs(mine));
    }

    private void writeDisc(ServerPlayer player, Packets.WriteDisc write) {
        try {
            if (!(player.containerMenu instanceof CdWriterMenu menu) || !menu.pos().equals(write.pos())) {
                throw new IllegalArgumentException("message.musicxcst.writer_closed");
            }
            if (menu.hasOutput()) {
                throw new IllegalArgumentException("message.musicxcst.take_output");
            }
            ItemStack input = menu.inputStack();
            if (!input.is(Content.BLUEPRINT_CD)) {
                throw new IllegalArgumentException("message.musicxcst.no_disc");
            }
            int color = DiscData.rgb(write.hexColor(), -1);
            if (color < 0) {
                throw new IllegalArgumentException("message.musicxcst.bad_color");
            }
            MusicEntry own = ownSong(player, write.songHash());
            if (own == null && limitReached(player)) {
                if ("auto_delete_oldest".equals(config.playerLimitMode) || write.replaceOldest()
                        && !"block_new_upload".equals(config.playerLimitMode)) {
                    deleteOldest(player);
                } else {
                    Musicxcst.platform().send(player, new Packets.WriteResult(false,
                            !"block_new_upload".equals(config.playerLimitMode), "message.musicxcst.limit"));
                    return;
                }
            }
            MusicEntry entry = newEntry(player, write, own);
            entry.hexColor = String.format("#%06X", color);
            entry.artHash = storeArt(player, write.artHash());
            index.put(entry);
            int style = Math.max(DiscData.RETRO, Math.min(DiscData.PICTURE, write.style()));
            if (style == DiscData.PICTURE && entry.artHash.isEmpty()) {
                style = DiscData.VINYL;
            }
            DiscData.of(entry).withStyle(style).writeTo(input);
            menu.moveInputToOutput();
            menu.broadcastChanges();
            sendSongs(player);
            Musicxcst.platform().send(player, new Packets.WriteResult(true, false, "message.musicxcst.written"));
        } catch (IllegalArgumentException exception) {
            Musicxcst.platform().send(player, new Packets.WriteResult(false, false, exception.getMessage()));
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Could not write a disc for {}: {}", player.getName().getString(), exception.getMessage());
            Musicxcst.platform().send(player, new Packets.WriteResult(false, false, "message.musicxcst.failed"));
        }
    }

    private MusicEntry ownSong(ServerPlayer player, String hash) {
        return index.byOwner(player.getUUID().toString()).stream()
                .filter(entry -> hash.equals(entry.normalizedSha256))
                .findFirst().orElse(null);
    }

    /** A new index entry for the disc. A song the player already has is not stored twice. */
    private MusicEntry newEntry(ServerPlayer player, Packets.WriteDisc write, MusicEntry own) throws IOException {
        MusicEntry entry = new MusicEntry();
        entry.musicId = UUID.randomUUID().toString().replace("-", "");
        entry.displayName = clip(write.name().replaceAll("\\p{Cntrl}+", " ").strip());
        if (entry.displayName.isEmpty()) {
            throw new IllegalArgumentException("message.musicxcst.no_name");
        }
        entry.ownerUuid = player.getUUID().toString();
        entry.ownerName = player.getName().getString();
        entry.createdAtEpochMillis = System.currentTimeMillis();
        entry.status = MusicStatus.ACTIVE;
        entry.schemaVersion = Musicxcst.DISC_SCHEMA_VERSION;
        if (own != null && audioFile(own) != null) {
            entry.originalFileName = own.originalFileName;
            entry.safeRelativePath = own.safeRelativePath;
            entry.normalizedRelativePath = own.normalizedRelativePath;
            entry.normalizedSha256 = own.normalizedSha256;
            entry.normalizedSizeBytes = own.normalizedSizeBytes;
            entry.fileSizeBytes = own.fileSizeBytes;
            entry.durationMillis = own.durationMillis;
            return entry;
        }
        Path upload = transfers.uploaded(player, write.songHash());
        if (upload == null) {
            throw new IllegalArgumentException("message.musicxcst.no_upload");
        }
        long size = Files.size(upload);
        String owner = player.getUUID().toString();
        if (index.activeBytes(owner) + size > config.maxStoragePerPlayerBytes
                || index.activeBytes(null) + size > config.maxTotalServerStorageBytes) {
            throw new IllegalArgumentException("message.musicxcst.quota");
        }
        try {
            // Bounded by maxFileSizeBytes, so reading it here stays a matter of milliseconds.
            entry.durationMillis = Ogg.durationMillis(Files.readAllBytes(upload));
        } catch (IOException exception) {
            throw new IllegalArgumentException("message.musicxcst.not_ogg");
        }
        if (config.maxMusicDurationEnabled && entry.durationMillis > config.maxMusicDurationSeconds * 1000L) {
            throw new IllegalArgumentException("message.musicxcst.too_long");
        }
        entry.normalizedSha256 = write.songHash();
        entry.normalizedRelativePath = "songs/" + write.songHash() + ".ogg";
        entry.normalizedSizeBytes = size;
        entry.fileSizeBytes = size;
        entry.originalFileName = entry.displayName + ".ogg";
        Path target = songs.resolve(entry.normalizedRelativePath);
        Files.createDirectories(target.getParent());
        Files.move(upload, target, StandardCopyOption.REPLACE_EXISTING);
        return entry;
    }

    private String storeArt(ServerPlayer player, String hash) throws IOException {
        if (hash.isEmpty()) {
            return "";
        }
        if (Hashes.isValid(hash) && Files.isRegularFile(art.file(hash))) {
            return hash;
        }
        Path upload = transfers.uploaded(player, hash);
        if (upload == null) {
            throw new IllegalArgumentException("message.musicxcst.no_upload");
        }
        String stored = art.put(Files.readAllBytes(upload));
        Files.delete(upload);
        return stored;
    }

    private boolean limitReached(ServerPlayer player) {
        return config.maxMusicFilesPerPlayerEnabled
                && index.byOwner(player.getUUID().toString()).size() >= Math.max(1, config.maxMusicFilesPerPlayer);
    }

    private void deleteOldest(ServerPlayer player) {
        List<MusicEntry> mine = new ArrayList<>(index.byOwner(player.getUUID().toString()));
        if (!mine.isEmpty()) {
            delete(mine.getLast());
        }
    }

    public void delete(MusicEntry entry) {
        jukeboxes.stopSong(server, entry.musicId);
        entry.status = MusicStatus.DELETED;
        index.save();
        // Songs can be shared by several discs; the file goes with the last one.
        boolean shared = index.all().stream().anyMatch(other -> MusicStatus.ACTIVE.equals(other.status)
                && entry.normalizedSha256 != null && entry.normalizedSha256.equals(other.normalizedSha256));
        Path file = audioFile(entry);
        if (!shared && file != null) {
            try {
                Files.delete(file);
            } catch (IOException exception) {
                Musicxcst.LOGGER.warn("Could not delete {}: {}", file, exception.getMessage());
            }
        }
    }

    /** /cstmusic create: writes the held blank disc from an OGG file in the world's import folder. */
    public void createFromImport(ServerPlayer player, String name, String hexColor, String location) throws IOException {
        ItemStack held = player.getInventory().getSelectedItem();
        int color = DiscData.rgb(hexColor, -1);
        Path source = imports.resolve(location).normalize();
        if (!held.is(Content.BLUEPRINT_CD)) {
            throw new IllegalArgumentException("message.musicxcst.no_disc");
        }
        if (color < 0) {
            throw new IllegalArgumentException("message.musicxcst.bad_color");
        }
        if (!source.startsWith(imports) || !Files.isRegularFile(source)) {
            throw new IllegalArgumentException("message.musicxcst.no_upload");
        }
        if (Files.size(source) > config.maxFileSizeBytes) {
            throw new IllegalArgumentException("message.musicxcst.quota");
        }
        byte[] bytes = Files.readAllBytes(source);
        MusicEntry entry = new MusicEntry();
        entry.musicId = UUID.randomUUID().toString().replace("-", "");
        entry.displayName = clip(name);
        entry.ownerUuid = player.getUUID().toString();
        entry.ownerName = player.getName().getString();
        entry.createdAtEpochMillis = System.currentTimeMillis();
        entry.status = MusicStatus.ACTIVE;
        entry.schemaVersion = Musicxcst.DISC_SCHEMA_VERSION;
        entry.hexColor = String.format("#%06X", color);
        try {
            entry.durationMillis = Ogg.durationMillis(bytes);
        } catch (IOException exception) {
            throw new IllegalArgumentException("message.musicxcst.not_ogg");
        }
        entry.normalizedSha256 = Hashes.of(bytes);
        entry.normalizedRelativePath = "songs/" + entry.normalizedSha256 + ".ogg";
        entry.normalizedSizeBytes = bytes.length;
        entry.fileSizeBytes = bytes.length;
        entry.originalFileName = source.getFileName().toString();
        Path target = songs.resolve(entry.normalizedRelativePath);
        Files.createDirectories(target.getParent());
        Files.write(target, bytes);
        index.put(entry);
        DiscData.of(entry).writeTo(held);
    }

    /** /cstmusic download all: the client fetches what it does not have yet. */
    public int warm(ServerPlayer player) {
        List<String> hashes = index.all().stream()
                .filter(entry -> MusicStatus.ACTIVE.equals(entry.status) && entry.normalizedSha256 != null)
                .map(entry -> entry.normalizedSha256)
                .distinct().limit(400).toList();
        Musicxcst.platform().send(player, new Packets.Warm(hashes));
        return hashes.size();
    }

    /** /cstmusic admin play: hear a song where you stand. */
    public boolean playHere(ServerPlayer player, MusicEntry entry) {
        Packets.Play play = playPacket(entry, player.blockPosition(), 0, config.playbackRadiusBlocks, false, 100);
        if (play != null) {
            Musicxcst.platform().send(player, play);
        }
        return play != null;
    }

    /** Called when a disc is put into a jukebox by hand. True means: refuse it. */
    public boolean rejectDisc(Player player, ItemStack stack) {
        if (!stack.is(Content.BLUEPRINT_CD)) {
            return false;
        }
        DiscData disc = DiscData.fromStack(stack);
        if (disc == null) {
            player.sendOverlayMessage(Component.translatable("message.musicxcst.blank_disc"));
            return true;
        }
        MusicEntry entry = index.get(disc.musicId());
        String status = entry == null ? MusicStatus.INVALID : entry.status;
        DiscData current = entry == null ? disc.withStatus(status) : DiscData.of(entry).withStyle(disc.style());
        if (!current.matches(stack)) {
            current.writeTo(stack);
        }
        if (MusicStatus.ACTIVE.equals(status)) {
            return false;
        }
        player.sendOverlayMessage(Component.translatable("message.musicxcst.invalid_disc"));
        return true;
    }

    private static String clip(String text) {
        String value = text == null ? "" : text;
        return value.length() <= 64 ? value : value.substring(0, 64);
    }

    private CstMusicConfig loadConfig(Path file) {
        try {
            if (Files.isRegularFile(file)) {
                CstMusicConfig loaded = GSON.fromJson(Files.readString(file), CstMusicConfig.class);
                if (loaded != null) {
                    return loaded;
                }
            } else {
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(new CstMusicConfig()));
            }
        } catch (IOException | RuntimeException exception) {
            Musicxcst.LOGGER.warn("Using default settings, could not read {}: {}", file, exception.getMessage());
        }
        return new CstMusicConfig();
    }

    public SongIndex library() {
        return index;
    }

    public CstMusicConfig settings() {
        return config;
    }
}
