package de.coulees.B1progame.musicxcst.net;

import de.coulees.B1progame.musicxcst.Musicxcst;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Every message the mod sends. All stay under the vanilla size limits in both directions. */
public final class Packets {
    public static final int AUDIO = 0;
    public static final int ART = 1;
    public static final int VIDEO = 2;

    private Packets() {
    }

    /** Client to server: send me this file from this offset. */
    public record FileRequest(int kind, String hash, long offset) implements CustomPacketPayload {
        public static final Type<FileRequest> TYPE = id("file_request");
        public static final StreamCodec<RegistryFriendlyByteBuf, FileRequest> CODEC = codec((p, b) -> {
            b.writeVarInt(p.kind);
            b.writeUtf(p.hash, 64);
            b.writeVarLong(p.offset);
        }, b -> new FileRequest(b.readVarInt(), b.readUtf(64), b.readVarLong()));

        @Override
        public Type<FileRequest> type() {
            return TYPE;
        }
    }

    /** Client to server: announces an upload. The server answers with the offset to start from. */
    public record UploadStart(int kind, String hash, long size) implements CustomPacketPayload {
        public static final Type<UploadStart> TYPE = id("upload_start");
        public static final StreamCodec<RegistryFriendlyByteBuf, UploadStart> CODEC = codec((p, b) -> {
            b.writeVarInt(p.kind);
            b.writeUtf(p.hash, 64);
            b.writeVarLong(p.size);
        }, b -> new UploadStart(b.readVarInt(), b.readUtf(64), b.readVarLong()));

        @Override
        public Type<UploadStart> type() {
            return TYPE;
        }
    }

    /** Both directions. */
    public record FileChunk(String hash, long offset, byte[] data, long size) implements CustomPacketPayload {
        public static final Type<FileChunk> TYPE = id("file_chunk");
        public static final StreamCodec<RegistryFriendlyByteBuf, FileChunk> CODEC = codec((p, b) -> {
            b.writeUtf(p.hash, 64);
            b.writeVarLong(p.offset);
            b.writeByteArray(p.data);
            b.writeVarLong(p.size);
        }, b -> new FileChunk(b.readUtf(64), b.readVarLong(), b.readByteArray(32_000), b.readVarLong()));

        @Override
        public Type<FileChunk> type() {
            return TYPE;
        }
    }

    /** Both directions: how many bytes have arrived. A negative value means the transfer was refused. */
    public record FileAck(String hash, long received) implements CustomPacketPayload {
        public static final Type<FileAck> TYPE = id("file_ack");
        public static final StreamCodec<RegistryFriendlyByteBuf, FileAck> CODEC = codec((p, b) -> {
            b.writeUtf(p.hash, 64);
            b.writeLong(p.received);
        }, b -> new FileAck(b.readUtf(64), b.readLong()));

        @Override
        public Type<FileAck> type() {
            return TYPE;
        }
    }

    /** Server to client: a speaker was picked up, dropped or placed; its song goes on from the new spot. */
    public record Move(BlockPos from, int fromEntity, BlockPos pos, int entity) implements CustomPacketPayload {
        public static final Type<Move> TYPE = id("move");
        public static final StreamCodec<RegistryFriendlyByteBuf, Move> CODEC = codec((p, b) -> {
            b.writeBlockPos(p.from);
            b.writeInt(p.fromEntity);
            b.writeBlockPos(p.pos);
            b.writeInt(p.entity);
        }, b -> new Move(b.readBlockPos(), b.readInt(), b.readBlockPos(), b.readInt()));

        @Override
        public Type<Move> type() {
            return TYPE;
        }
    }

    /** Server to client: a jukebox near you plays this. */
    public record Play(BlockPos pos, String name, String hash, long size, long elapsedMillis,
                       int radius, boolean looping, int volume, String artHash, long durationMillis, int entity,
                       int mode, String videoHash, long tone) implements CustomPacketPayload {
        /** How the speaker shapes the sound: everything, with extra bass (soundbar), or without the lows (linked speaker). */
        public static final int FULL = 0;
        public static final int BASS = 1;
        public static final int LIGHT = 2;
        /** Only the deep sounds (subwoofer). */
        public static final int LOW = 3;

        /** A jukebox or a placed speaker: the sound stays at the block. */
        public Play(BlockPos pos, String name, String hash, long size, long elapsedMillis, int radius, boolean looping,
                    int volume, String artHash, long durationMillis) {
            this(pos, name, hash, size, elapsedMillis, radius, looping, volume, artHash, durationMillis, -1, FULL, "", 0);
        }

        /** The same, heard from an entity that carries the speaker; -1 for the block. */
        public Play from(int entityId) {
            return new Play(pos, name, hash, size, elapsedMillis, radius, looping, volume, artHash, durationMillis, entityId, mode, videoHash, tone);
        }

        public Play withMode(int newMode) {
            return new Play(pos, name, hash, size, elapsedMillis, radius, looping, volume, artHash, durationMillis, entity, newMode, videoHash, tone);
        }

        public Play withVideo(String video) {
            return new Play(pos, name, hash, size, elapsedMillis, radius, looping, volume, artHash, durationMillis, entity, mode, video == null ? "" : video, tone);
        }

        /** Bass, treble and filter as {@link de.coulees.B1progame.musicxcst.data.DeviceData#tone}. */
        public Play withTone(long newTone) {
            return new Play(pos, name, hash, size, elapsedMillis, radius, looping, volume, artHash, durationMillis, entity, mode, videoHash, newTone);
        }

        public static final Type<Play> TYPE = id("play");
        public static final StreamCodec<RegistryFriendlyByteBuf, Play> CODEC = codec((p, b) -> {
            b.writeBlockPos(p.pos);
            b.writeUtf(p.name, 64);
            b.writeUtf(p.hash, 64);
            b.writeVarLong(p.size);
            b.writeVarLong(p.elapsedMillis);
            b.writeVarInt(p.radius);
            b.writeBoolean(p.looping);
            b.writeVarInt(p.volume);
            b.writeUtf(p.artHash, 64);
            b.writeVarLong(p.durationMillis);
            b.writeInt(p.entity);
            b.writeByte(p.mode);
            b.writeUtf(p.videoHash, 64);
            b.writeLong(p.tone);
        }, b -> new Play(b.readBlockPos(), b.readUtf(64), b.readUtf(64), b.readVarLong(), b.readVarLong(),
                b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readUtf(64), b.readVarLong(), b.readInt(), b.readByte(), b.readUtf(64), b.readLong()));

        @Override
        public Type<Play> type() {
            return TYPE;
        }
    }

    public record Stop(BlockPos pos, int entity) implements CustomPacketPayload {
        public Stop(BlockPos pos) {
            this(pos, -1);
        }

        public static final Type<Stop> TYPE = id("stop");
        public static final StreamCodec<RegistryFriendlyByteBuf, Stop> CODEC = codec(
                (p, b) -> {
                    b.writeBlockPos(p.pos);
                    b.writeInt(p.entity);
                }, b -> new Stop(b.readBlockPos(), b.readInt()));

        @Override
        public Type<Stop> type() {
            return TYPE;
        }
    }

    /** Server to client: open the settings screen, or update a playing jukebox. */
    public record JukeboxState(BlockPos pos, boolean looping, int volume, boolean open) implements CustomPacketPayload {
        public static final Type<JukeboxState> TYPE = id("jukebox_state");
        public static final StreamCodec<RegistryFriendlyByteBuf, JukeboxState> CODEC = codec((p, b) -> {
            b.writeBlockPos(p.pos);
            b.writeBoolean(p.looping);
            b.writeVarInt(p.volume);
            b.writeBoolean(p.open);
        }, b -> new JukeboxState(b.readBlockPos(), b.readBoolean(), b.readVarInt(), b.readBoolean()));

        @Override
        public Type<JukeboxState> type() {
            return TYPE;
        }
    }

    public record JukeboxSettings(BlockPos pos, boolean looping, int volume) implements CustomPacketPayload {
        public static final Type<JukeboxSettings> TYPE = id("jukebox_settings");
        public static final StreamCodec<RegistryFriendlyByteBuf, JukeboxSettings> CODEC = codec((p, b) -> {
            b.writeBlockPos(p.pos);
            b.writeBoolean(p.looping);
            b.writeVarInt(p.volume);
        }, b -> new JukeboxSettings(b.readBlockPos(), b.readBoolean(), b.readVarInt()));

        @Override
        public Type<JukeboxSettings> type() {
            return TYPE;
        }
    }

    /** Client to server: jump to a second of the song a jukebox plays. */
    public record JukeboxSeek(BlockPos pos, int seconds) implements CustomPacketPayload {
        public static final Type<JukeboxSeek> TYPE = id("jukebox_seek");
        public static final StreamCodec<RegistryFriendlyByteBuf, JukeboxSeek> CODEC = codec((p, b) -> {
            b.writeBlockPos(p.pos);
            b.writeVarInt(p.seconds);
        }, b -> new JukeboxSeek(b.readBlockPos(), b.readVarInt()));

        @Override
        public Type<JukeboxSeek> type() {
            return TYPE;
        }
    }

    /** Client to server: write the disc in the open CD Writer. The files must be uploaded already. */
    public record WriteDisc(BlockPos pos, String name, String hexColor, String songHash, String artHash,
                            boolean replaceOldest, int style, String videoHash) implements CustomPacketPayload {
        public static final Type<WriteDisc> TYPE = id("write_disc");
        public static final StreamCodec<RegistryFriendlyByteBuf, WriteDisc> CODEC = codec((p, b) -> {
            b.writeBlockPos(p.pos);
            b.writeUtf(p.name, 64);
            b.writeUtf(p.hexColor, 7);
            b.writeUtf(p.songHash, 64);
            b.writeUtf(p.artHash, 64);
            b.writeBoolean(p.replaceOldest);
            b.writeVarInt(p.style);
            b.writeUtf(p.videoHash, 64);
        }, b -> new WriteDisc(b.readBlockPos(), b.readUtf(64), b.readUtf(7), b.readUtf(64), b.readUtf(64), b.readBoolean(), b.readVarInt(), b.readUtf(64)));

        @Override
        public Type<WriteDisc> type() {
            return TYPE;
        }
    }

    /** Server to client: the outcome of writing a disc. */
    public record WriteResult(boolean ok, boolean limitReached, String message) implements CustomPacketPayload {
        public static final Type<WriteResult> TYPE = id("write_result");
        public static final StreamCodec<RegistryFriendlyByteBuf, WriteResult> CODEC = codec((p, b) -> {
            b.writeBoolean(p.ok);
            b.writeBoolean(p.limitReached);
            b.writeUtf(p.message, 256);
        }, b -> new WriteResult(b.readBoolean(), b.readBoolean(), b.readUtf(256)));

        @Override
        public Type<WriteResult> type() {
            return TYPE;
        }
    }

    public record Song(String name, String hash) {
    }

    /** Server to client: your own songs, to pick from in the CD Writer. */
    public record Songs(List<Song> songs) implements CustomPacketPayload {
        public static final Type<Songs> TYPE = id("songs");
        public static final StreamCodec<RegistryFriendlyByteBuf, Songs> CODEC = codec((p, b) -> {
            b.writeVarInt(p.songs.size());
            for (Song song : p.songs) {
                b.writeUtf(song.name, 64);
                b.writeUtf(song.hash, 64);
            }
        }, b -> {
            int count = Math.min(200, b.readVarInt());
            List<Song> songs = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                songs.add(new Song(b.readUtf(64), b.readUtf(64)));
            }
            return new Songs(songs);
        });

        @Override
        public Type<Songs> type() {
            return TYPE;
        }
    }

    /** Server to client: download these now so they are ready later. */
    public record Warm(List<String> hashes) implements CustomPacketPayload {
        public static final Type<Warm> TYPE = id("warm");
        public static final StreamCodec<RegistryFriendlyByteBuf, Warm> CODEC = codec((p, b) -> {
            b.writeVarInt(p.hashes.size());
            p.hashes.forEach(hash -> b.writeUtf(hash, 70));
        }, b -> {
            int count = Math.min(400, b.readVarInt());
            List<String> hashes = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                hashes.add(b.readUtf(70));
            }
            return new Warm(hashes);
        });

        @Override
        public Type<Warm> type() {
            return TYPE;
        }
    }

    /** Server to client: a playing sound got louder or quieter. */
    public record SoundVolume(BlockPos pos, int entity, int volume, long tone) implements CustomPacketPayload {
        public static final Type<SoundVolume> TYPE = id("sound_volume");
        public static final StreamCodec<RegistryFriendlyByteBuf, SoundVolume> CODEC = codec((p, b) -> {
            b.writeBlockPos(p.pos);
            b.writeInt(p.entity);
            b.writeVarInt(p.volume);
            b.writeLong(p.tone);
        }, b -> new SoundVolume(b.readBlockPos(), b.readInt(), b.readVarInt(), b.readLong()));

        @Override
        public Type<SoundVolume> type() {
            return TYPE;
        }
    }

    /** Client to server: the bass of the song at this device just hit (drives redstone and beat lights). */
    public record Beat(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Beat> TYPE = id("beat");
        public static final StreamCodec<RegistryFriendlyByteBuf, Beat> CODEC = codec((p, b) -> b.writeBlockPos(p.pos),
                b -> new Beat(b.readBlockPos()));

        @Override
        public Type<Beat> type() {
            return TYPE;
        }
    }

    /** A click in the open album book. */
    public record AlbumAction(boolean offhand, int action, int index) implements CustomPacketPayload {
        public static final int SELECT = 0;
        public static final int TAKE = 1;
        public static final int PUT = 2;
        public static final Type<AlbumAction> TYPE = id("album_action");
        public static final StreamCodec<RegistryFriendlyByteBuf, AlbumAction> CODEC = codec((p, b) -> {
            b.writeBoolean(p.offhand);
            b.writeVarInt(p.action);
            b.writeVarInt(p.index);
        }, b -> new AlbumAction(b.readBoolean(), b.readVarInt(), b.readVarInt()));

        @Override
        public Type<AlbumAction> type() {
            return TYPE;
        }
    }

    /** What a player wrote into the album in their hand. */
    public record AlbumWrite(boolean offhand, String json) implements CustomPacketPayload {
        public static final Type<AlbumWrite> TYPE = id("album_write");
        public static final StreamCodec<RegistryFriendlyByteBuf, AlbumWrite> CODEC = codec((p, b) -> {
            b.writeBoolean(p.offhand);
            b.writeUtf(p.json, de.coulees.B1progame.musicxcst.data.AlbumBook.MAX_BYTES);
        }, b -> new AlbumWrite(b.readBoolean(), b.readUtf(de.coulees.B1progame.musicxcst.data.AlbumBook.MAX_BYTES)));

        @Override
        public Type<AlbumWrite> type() {
            return TYPE;
        }
    }

    public record Entry<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type,
                                                       StreamCodec<RegistryFriendlyByteBuf, T> codec) {
    }

    public static final List<Entry<?>> TO_SERVER = List.of(
            new Entry<>(FileRequest.TYPE, FileRequest.CODEC),
            new Entry<>(UploadStart.TYPE, UploadStart.CODEC),
            new Entry<>(FileChunk.TYPE, FileChunk.CODEC),
            new Entry<>(FileAck.TYPE, FileAck.CODEC),
            new Entry<>(JukeboxSettings.TYPE, JukeboxSettings.CODEC),
            new Entry<>(JukeboxSeek.TYPE, JukeboxSeek.CODEC),
            new Entry<>(WriteDisc.TYPE, WriteDisc.CODEC),
            new Entry<>(Beat.TYPE, Beat.CODEC),
            new Entry<>(AlbumAction.TYPE, AlbumAction.CODEC),
            new Entry<>(AlbumWrite.TYPE, AlbumWrite.CODEC));

    public static final List<Entry<?>> TO_CLIENT = List.of(
            new Entry<>(FileChunk.TYPE, FileChunk.CODEC),
            new Entry<>(FileAck.TYPE, FileAck.CODEC),
            new Entry<>(Play.TYPE, Play.CODEC),
            new Entry<>(Move.TYPE, Move.CODEC),
            new Entry<>(Stop.TYPE, Stop.CODEC),
            new Entry<>(JukeboxState.TYPE, JukeboxState.CODEC),
            new Entry<>(WriteResult.TYPE, WriteResult.CODEC),
            new Entry<>(Songs.TYPE, Songs.CODEC),
            new Entry<>(SoundVolume.TYPE, SoundVolume.CODEC),
            new Entry<>(Warm.TYPE, Warm.CODEC));

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Musicxcst.MOD_ID, path));
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(BiConsumer<T, RegistryFriendlyByteBuf> write,
                                                                    Function<RegistryFriendlyByteBuf, T> read) {
        return StreamCodec.of((buffer, value) -> write.accept(value, buffer), read::apply);
    }
}
