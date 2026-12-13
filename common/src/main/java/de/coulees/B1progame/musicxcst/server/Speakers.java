package de.coulees.B1progame.musicxcst.server;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.block.SpeakerBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.core.Listeners;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.MusicEntry;
import de.coulees.B1progame.musicxcst.data.MusicStatus;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Where every switched on speaker is (placed, carried or lying on the floor) and who hears it. The song
 * belongs to the speaker's id, so moving a speaker moves the sound and the song goes on.
 */
public final class Speakers {
    /** Where a speaker is now. {@code entity} is -1 for a placed one. */
    private record Spot(ServerLevel level, BlockPos pos, int entity, Vec3 center, ItemStack item) {
        boolean samePlace(Spot other) {
            return level == other.level && entity == other.entity && (entity >= 0 || pos.equals(other.pos));
        }
    }

    private static final class Session {
        private final String musicId;
        private final long startedAt = System.currentTimeMillis();
        private final Listeners listeners = new Listeners();
        private Spot spot;

        private Session(String musicId) {
            this.musicId = musicId;
        }
    }

    private final MusicServer music;
    private final Set<SpeakerBlockEntity> placed = new HashSet<>();
    private final Map<String, Session> sessions = new HashMap<>();

    Speakers(MusicServer music) {
        this.music = music;
    }

    /** A placed speaker says that it is here; cheap enough for every tick. */
    public void placed(SpeakerBlockEntity speaker) {
        placed.add(speaker);
    }

    /** Twice a second. */
    void tick(MinecraftServer server) {
        Map<String, Spot> found = find(server);
        Map<String, Spot> playing = new LinkedHashMap<>();
        Set<Integer> carriers = new HashSet<>();
        found.forEach((id, spot) -> {
            MusicEntry entry = entry(spot.item);
            // one carried speaker at a time per player: two songs from the same spot are only noise
            if (entry == null || spot.entity >= 0 && !carriers.add(spot.entity)) {
                return;
            }
            Session session = sessions.get(id);
            if (session == null || !session.musicId.equals(entry.musicId)) {
                stop(server, session);
                session = new Session(entry.musicId);
                sessions.put(id, session);
            }
            if (entry.durationMillis > 0 && System.currentTimeMillis() - session.startedAt >= entry.durationMillis) {
                // played to the end: switch off, so that a right click starts it again
                SpeakerData.setOn(spot.item, false);
                if (spot.entity < 0 && spot.level.getBlockEntity(spot.pos) instanceof SpeakerBlockEntity block) {
                    block.setChanged();
                }
                return;
            }
            playing.put(id, spot);
        });
        // Order matters to the clients: first the silent ones go, then the moved ones move, then the new ones start.
        sessions.entrySet().removeIf(entry -> {
            if (playing.containsKey(entry.getKey())) {
                return false;
            }
            stop(server, entry.getValue());
            return true;
        });
        playing.forEach((id, spot) -> move(server, sessions.get(id), spot));
        playing.forEach((id, spot) -> update(server, sessions.get(id), entry(spot.item), spot));
        for (SpeakerBlockEntity speaker : placed) {
            BlockState state = speaker.getBlockState();
            boolean on = playing.containsKey(SpeakerData.id(speaker.item()));
            if (state.getValue(SpeakerBlock.PLAYING) != on) {
                speaker.getLevel().setBlock(speaker.getBlockPos(), state.setValue(SpeakerBlock.PLAYING, on), Block.UPDATE_CLIENTS);
            }
        }
    }

    private Map<String, Spot> find(MinecraftServer server) {
        Map<String, Spot> found = new LinkedHashMap<>();
        placed.removeIf(speaker -> speaker.isRemoved() || speaker.getLevel() == null);
        for (SpeakerBlockEntity speaker : placed) {
            BlockPos pos = speaker.getBlockPos();
            add(found, new Spot((ServerLevel) speaker.getLevel(), pos, -1, Vec3.atCenterOf(pos), speaker.item()));
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                add(found, player, player.getInventory().getItem(slot));
            }
            add(found, player, player.containerMenu.getCarried());
        }
        for (ServerLevel level : server.getAllLevels()) {
            for (ItemEntity entity : level.getEntities(EntityTypeTest.forClass(ItemEntity.class),
                    item -> item.getItem().is(Content.SPEAKER_ITEM))) {
                add(found, spot(entity, entity, entity.getItem(), level));
            }
        }
        return found;
    }

    private void add(Map<String, Spot> found, ServerPlayer player, ItemStack item) {
        if (item.is(Content.SPEAKER_ITEM)) {
            add(found, spot(player, player, item, (ServerLevel) player.level()));
        }
    }

    private static Spot spot(Entity entity, Entity at, ItemStack item, ServerLevel level) {
        return new Spot(level, at.blockPosition(), entity.getId(), at.position(), item);
    }

    private static void add(Map<String, Spot> found, Spot spot) {
        String id = SpeakerData.id(spot.item);
        if (!id.isEmpty() && SpeakerData.on(spot.item)) {
            found.putIfAbsent(id, spot);
        }
    }

    private MusicEntry entry(ItemStack speaker) {
        DiscData disc = DiscData.fromStack(SpeakerData.disc(speaker));
        MusicEntry entry = disc == null ? null : music.index().get(disc.musicId());
        return entry != null && MusicStatus.ACTIVE.equals(entry.status) ? entry : null;
    }

    /** Picked up, dropped or placed: those who already hear it keep hearing it, from the new spot. */
    private void move(MinecraftServer server, Session session, Spot spot) {
        if (session.spot == null || session.spot.samePlace(spot)) {
            return;
        }
        if (session.spot.level != spot.level) {
            stop(server, session);
            return;
        }
        Packets.Move move = new Packets.Move(session.spot.pos, session.spot.entity, spot.pos, spot.entity);
        session.listeners.all().forEach(id -> send(server, id, move));
        session.spot = spot;
    }

    private void update(MinecraftServer server, Session session, MusicEntry entry, Spot spot) {
        session.spot = spot;
        int radius = music.config().playbackRadiusBlocks;
        Set<UUID> inRange = new HashSet<>();
        for (ServerPlayer player : spot.level.players()) {
            if (player.position().distanceToSqr(spot.center) <= (double) radius * radius) {
                inRange.add(player.getUUID());
            }
        }
        session.listeners.update(inRange, id -> {
            Packets.Play play = music.playPacket(entry, spot.pos, System.currentTimeMillis() - session.startedAt,
                    radius, false, 100);
            if (play != null) {
                send(server, id, play.from(spot.entity));
            }
        }, id -> send(server, id, new Packets.Stop(spot.pos, spot.entity)));
    }

    /** Tells everyone who hears this session to stop, and forgets them. */
    private void stop(MinecraftServer server, Session session) {
        if (session == null || session.spot == null) {
            return;
        }
        Packets.Stop stop = new Packets.Stop(session.spot.pos, session.spot.entity);
        for (UUID id : session.listeners.all()) {
            send(server, id, stop);
            session.listeners.forget(id);
        }
    }

    void forget(UUID player) {
        sessions.values().forEach(session -> session.listeners.forget(player));
    }

    void clear() {
        placed.clear();
        sessions.clear();
    }

    private static void send(MinecraftServer server, UUID id, CustomPacketPayload payload) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) {
            Musicxcst.platform().send(player, payload);
        }
    }
}
