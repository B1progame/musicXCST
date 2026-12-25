package de.coulees.B1progame.musicxcst.server;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.block.SpeakerBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.core.Listeners;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.MusicEntry;
import de.coulees.B1progame.musicxcst.data.MusicStatus;
import de.coulees.B1progame.musicxcst.data.DeviceData;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.menu.SpeakerMenu;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Where every switched on speaker is (placed, carried or lying on the floor) and who hears it. The song
 * belongs to the speaker's id, so moving a speaker moves the sound and the song goes on.
 */
public final class Speakers {
    /** How far from a soundbar an empty speaker still plays along, in blocks. */
    private static final int LINK_RANGE = 16;

    /** Where a speaker is now. {@code entity} is -1 for a placed one. */
    private record Spot(ServerLevel level, BlockPos pos, int entity, Vec3 center, ItemStack item, boolean deckB, BlockPos home) {
        Spot(ServerLevel level, BlockPos pos, int entity, Vec3 center, ItemStack item) {
            this(level, pos, entity, center, item, false, pos);
        }

        boolean samePlace(Spot other) {
            return level == other.level && entity == other.entity && (entity >= 0 || pos.equals(other.pos));
        }
    }

    private static final class Session {
        private final String musicId;
        private long startedAt = System.currentTimeMillis();
        private final Listeners listeners = new Listeners();
        private Spot spot;
        private int radius;
        private int volume;
        private long tone;
        /** A speaker that plays along with a soundbar. */
        private boolean follower;
        /** The device it follows is itself a screen: then its film is shared, otherwise only sound. */
        private boolean leaderScreen;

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

    /** Everybody who hears a song from a placed or carried device right now. */
    public Set<UUID> listeners() {
        Set<UUID> out = new HashSet<>();
        sessions.values().forEach(session -> out.addAll(session.listeners.all()));
        return out;
    }

    /** A client reports that the bass of the song at this device just hit. */
    public void beat(ServerPlayer player, BlockPos pos) {
        if (player.blockPosition().distSqr(pos) > 64 * 64 || !player.level().isLoaded(pos)) {
            return;
        }
        if (player.level().getBlockEntity(pos) instanceof SpeakerBlockEntity speaker) {
            speaker.beat(player.level().getGameTime());
        }
    }

    /** True while a placed device within this many blocks has the bass of its song hitting. */
    public boolean beating(net.minecraft.world.level.Level level, BlockPos near, int radius) {
        for (SpeakerBlockEntity speaker : placed) {
            if (speaker.getLevel() == level && !speaker.isRemoved() && speaker.getBlockPos().distSqr(near) <= (long) radius * radius && speaker.beating()) {
                return true;
            }
        }
        return false;
    }

    private static final class Party {
        private final net.minecraft.server.level.ServerLevel level;
        private final BlockPos pos;
        private final long endsAt;
        private int shown = -1;

        private Party(net.minecraft.server.level.ServerLevel level, BlockPos pos, long endsAt) {
            this.level = level;
            this.pos = pos;
            this.endsAt = endsAt;
        }
    }

    private final List<Party> parties = new ArrayList<>();

    /** Watch party: stops the device, gets the song and film to everybody near it, counts down, then starts it for all at once. */
    private void startParty(ServerPlayer player, int entity, BlockPos pos, ItemStack speaker, int seconds) {
        MusicEntry entry = entry(speaker);
        if (entity >= 0 || entry == null || !(player.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.musicxcst.party_placed"));
            return;
        }
        stop(level.getServer(), sessions.remove(SpeakerData.id(speaker)));
        Achievements.award(player, "movie_night");
        parties.removeIf(party -> party.level == level && party.pos.equals(pos));
        parties.add(new Party(level, pos, System.currentTimeMillis() + seconds * 1000L));
        List<String> hashes = new ArrayList<>();
        if (entry.normalizedSha256 != null) {
            hashes.add(entry.normalizedSha256);
        }
        if (entry.videoHash != null && !entry.videoHash.isEmpty()) {
            hashes.add("v:" + entry.videoHash);
        }
        for (ServerPlayer near : level.players()) {
            if (near.distanceToSqr(Vec3.atCenterOf(pos)) < 64 * 64 && !hashes.isEmpty()) {
                send(level.getServer(), near.getUUID(), new Packets.Warm(hashes));
            }
        }
    }

    void parties(MinecraftServer server) {
        long now = System.currentTimeMillis();
        for (java.util.Iterator<Party> each = parties.iterator(); each.hasNext(); ) {
            Party party = each.next();
            if (!(party.level.getBlockEntity(party.pos) instanceof SpeakerBlockEntity speaker) || speaker.isRemoved()) {
                each.remove();
                continue;
            }
            long left = party.endsAt - now;
            if (left <= 0) {
                ItemStack item = speaker.item().copy();
                SpeakerData.setOn(item, true);
                speaker.set(item);
                each.remove();
            }
            int seconds = left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
            if (seconds != party.shown) {
                party.shown = seconds;
                for (ServerPlayer near : party.level.players()) {
                    if (near.distanceToSqr(Vec3.atCenterOf(party.pos)) < 64 * 64) {
                        near.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(
                                seconds == 0 ? "message.musicxcst.party_go" : "message.musicxcst.party_countdown", seconds));
                    }
                }
            }
        }
    }

    /** How many devices play along with the one at this place. */
    public int followersOf(net.minecraft.world.level.Level level, BlockPos leader) {
        int count = 0;
        for (SpeakerBlockEntity speaker : placed) {
            if (speaker.getLevel() == level && leader.equals(speaker.leader()) && !speaker.isRemoved()) {
                count++;
            }
        }
        return count;
    }

    /** A placed speaker says that it is here; cheap enough for every tick. */
    public void placed(SpeakerBlockEntity speaker) {
        placed.add(speaker);
    }

    /** Twice a second. */
    /** Set when someone turns a knob or presses a button: the change then goes out in the same tick. */
    private static volatile boolean soon;

    public static void soon() {
        soon = true;
    }

    boolean due() {
        boolean due = soon;
        soon = false;
        return due;
    }

    void tick(MinecraftServer server) {
        Map<String, Spot> found = find(server);
        // a device with a disc on its second deck plays that one at the same time, one block higher so that the sounds stay apart
        for (Map.Entry<String, Spot> entry : new ArrayList<>(found.entrySet())) {
            Spot spot = entry.getValue();
            int slot = DeviceData.deckB(spot.item);
            if (spot.entity >= 0 || slot < 0 || slot >= SpeakerData.MAX_DISCS || SpeakerData.slots(spot.item).get(slot).isEmpty()) {
                continue;
            }
            ItemStack copy = spot.item.copy();
            SpeakerData.setTrack(copy, slot);
            found.put(entry.getKey() + "#B", new Spot(spot.level, spot.pos.above(), -1, spot.center, copy, true, spot.pos));
        }
        Map<String, Spot> playing = new LinkedHashMap<>();
        Set<Integer> carriers = new HashSet<>();
        found.forEach((id, spot) -> {
            MusicEntry entry = entry(spot.item);
            if (entry == null) {
                // a disc whose song is gone: carry on with the next one that still has it
                entry = skipTo(spot, SpeakerData.track(spot.item) + 1);
            }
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
            long startedAt = session.startedAt;
            // more than one song can have ended while nobody was near
            while (entry.durationMillis > 0 && System.currentTimeMillis() - startedAt >= entry.durationMillis) {
                startedAt += entry.durationMillis;
                stop(server, sessions.remove(id));
                if (DeviceData.loopSong(spot.item)) {
                    // looping: the same song goes round again
                    session = new Session(entry.musicId);
                    session.startedAt = startedAt;
                    sessions.put(id, session);
                    continue;
                }
                if (spot.deckB) {
                    // the second deck plays its disc once and then rests
                    if (spot.level.getBlockEntity(spot.home) instanceof SpeakerBlockEntity block) {
                        ItemStack real = block.item().copy();
                        DeviceData.setDeckB(real, -1);
                        block.set(real);
                    }
                    return;
                }
                entry = reshuffle(spot);
                if (entry == null) {
                    entry = skipTo(spot, SpeakerData.track(spot.item) + 1);
                }
                if (entry == null) {
                    // played to the end: switch off, so that a right click starts it from the first disc again
                    SpeakerData.setOn(spot.item, false);
                    SpeakerData.setTrack(spot.item, 0);
                    changed(spot);
                    return;
                }
                session = new Session(entry.musicId);
                // a song that has only just ended is followed from its beginning
                if (System.currentTimeMillis() - startedAt > 2000) {
                    session.startedAt = startedAt;
                } else {
                    startedAt = session.startedAt;
                }
                sessions.put(id, session);
            }
            playing.put(id, spot);
        });
        // Devices that play along in step: empty ones near a playing soundbar, and any empty one linked with the wrench.
        Set<BlockPos> linked = new HashSet<>();
        for (SpeakerBlockEntity speaker : placed) {
            BlockPos target = speaker.leader();
            if (target != null && speaker.getLevel() != null && speaker.getLevel().isLoaded(target)
                    && !(speaker.getLevel().getBlockEntity(target) instanceof SpeakerBlockEntity)) {
                speaker.setLeader(null);
            }
        }
        for (Map.Entry<String, Spot> master : new ArrayList<>(playing.entrySet())) {
            Spot bar = master.getValue();
            Session lead = sessions.get(master.getKey());
            if (lead == null || bar.entity >= 0 || !(bar.level.getBlockEntity(bar.home) instanceof SpeakerBlockEntity block)) {
                continue;
            }
            for (SpeakerBlockEntity speaker : placed) {
                BlockPos at = speaker.getBlockPos();
                if (at.equals(bar.home) || speaker.getLevel() != bar.level || SpeakerData.count(speaker.item()) > 0) {
                    continue;
                }
                boolean explicit = bar.home.equals(speaker.leader());
                boolean near = block.isSoundbar() && !speaker.isSoundbar() && speaker.leader() == null
                        && at.distSqr(bar.home) <= LINK_RANGE * LINK_RANGE;
                if (!explicit && !near) {
                    continue;
                }
                String key = master.getKey() + "@" + at.asLong();
                Session follower = sessions.get(key);
                if (follower == null || !follower.musicId.equals(lead.musicId) || follower.startedAt != lead.startedAt) {
                    stop(server, follower);
                    follower = new Session(lead.musicId);
                    follower.follower = true;
                    follower.leaderScreen = isScreen(bar.level.getBlockState(bar.home));
                    follower.startedAt = lead.startedAt;
                    sessions.put(key, follower);
                }
                playing.put(key, new Spot(bar.level, bar.deckB ? at.above() : at, -1, Vec3.atCenterOf(at), bar.item, bar.deckB, bar.home));
                linked.add(at);
            }
        }
        // Order matters to the clients: first the silent ones go, then the moved ones move, then the new ones start.
        sessions.entrySet().removeIf(entry -> {
            if (playing.containsKey(entry.getKey())) {
                return false;
            }
            Spot last = entry.getValue().spot;
            if (last != null && last.entity < 0 && !last.level.isLoaded(last.pos)) {
                // a placed speaker nobody is near: silent, but its song runs on
                entry.getValue().listeners.update(Set.of(), id -> { },
                        id -> send(server, id, new Packets.Stop(last.pos)));
                return false;
            }
            stop(server, entry.getValue());
            return true;
        });
        playing.forEach((id, spot) -> move(server, sessions.get(id), spot));
        playing.forEach((id, spot) -> update(server, sessions.get(id), entry(spot.item), spot));
        for (SpeakerBlockEntity speaker : placed) {
            BlockState state = speaker.getBlockState();
            boolean on = playing.containsKey(SpeakerData.id(speaker.item())) || linked.contains(speaker.getBlockPos());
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
                    item -> Content.isSpeakerItem(item.getItem()))) {
                add(found, spot(entity, entity, entity.getItem(), level));
            }
        }
        return found;
    }

    private void add(Map<String, Spot> found, ServerPlayer player, ItemStack item) {
        if (Content.isSpeakerItem(item)) {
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
        return song(SpeakerData.disc(speaker));
    }

    private MusicEntry song(ItemStack stack) {
        DiscData disc = DiscData.fromStack(stack);
        MusicEntry entry = disc == null ? null : music.index().get(disc.musicId());
        return entry != null && MusicStatus.ACTIVE.equals(entry.status) ? entry : null;
    }

    /** The next song of the playlist is fetched ahead, so that it follows without a wait. */
    private void warmNext(MinecraftServer server, UUID listener, ItemStack speaker) {
        List<ItemStack> slots = SpeakerData.slots(speaker);
        int next = SpeakerData.track(speaker) + 1;
        while (next < slots.size() && slots.get(next).isEmpty()) {
            next++;
        }
        MusicEntry entry = next < slots.size() ? song(slots.get(next)) : null;
        if (entry != null && entry.normalizedSha256 != null) {
            send(server, listener, new Packets.Warm(List.of(entry.normalizedSha256)));
        }
    }

    // ---------- the speaker's window ----------

    public void openPlaced(ServerPlayer player, BlockPos pos) {
        if (!MusicServer.free(player, pos)) {
            return;
        }
        if (player.level().getBlockEntity(pos) instanceof SpeakerBlockEntity block) {
            open(player, pos, new SpeakerMenu.Source() {
                @Override
                public ItemStack get() {
                    return block.item();
                }

                @Override
                public void set(ItemStack stack) {
                    block.set(stack);
                }

                @Override
                public boolean valid(Player viewer) {
                    return !block.isRemoved() && !block.item().isEmpty()
                            && viewer.position().distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0;
                }

                @Override
                public int lockedSlot() {
                    return -1;
                }
            }, -1);
        }
    }

    public void openHand(ServerPlayer player, InteractionHand hand) {
        ItemStack speaker = player.getItemInHand(hand);
        if (!Content.isSpeakerItem(speaker)) {
            return;
        }
        // the id is how the window knows that it is still the same speaker in that hand
        SpeakerData.ensureId(speaker);
        String id = SpeakerData.id(speaker);
        int locked = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : SpeakerMenu.OFFHAND;
        open(player, SpeakerMenu.held(hand), new SpeakerMenu.Source() {
            private ItemStack stack() {
                return player.getInventory().getItem(locked);
            }

            @Override
            public ItemStack get() {
                return stack();
            }

            @Override
            public void set(ItemStack stack) {
                player.getInventory().setItem(locked, stack);
            }

            @Override
            public boolean valid(Player viewer) {
                return Content.isSpeakerItem(stack()) && SpeakerData.id(stack()).equals(id);
            }

            @Override
            public int lockedSlot() {
                return locked;
            }
        }, player.getId());
    }

    private void open(ServerPlayer player, BlockPos pos, SpeakerMenu.Source source, int entity) {
        SpeakerMenu.Controls controls = new SpeakerMenu.Controls() {
            @Override
            public int maxRange() {
                return music.config().playbackRadiusBlocks;
            }

            @Override
            public int followers() {
                return entity < 0 ? followersOf(player.level(), pos) : 0;
            }

            @Override
            public boolean follows() {
                return entity < 0 && player.level().getBlockEntity(pos) instanceof SpeakerBlockEntity block && block.leader() != null;
            }

            @Override
            public void seek(ItemStack speaker, long millis) {
                Session session = sessions.get(SpeakerData.id(speaker));
                MusicEntry entry = entry(speaker);
                if (session != null && entry != null && entry.durationMillis > 0) {
                    session.startedAt = System.currentTimeMillis() - Math.max(0, Math.min(entry.durationMillis - 1500, millis));
                    // everybody who hears it gets the song again from there, on the next half second
                    stop(player.level().getServer(), session);
                }
            }

            @Override
            public void seekDeckB(ItemStack speaker, long millis) {
                Session session = sessions.get(SpeakerData.id(speaker) + "#B");
                int slot = DeviceData.deckB(speaker);
                MusicEntry entry = slot < 0 || slot >= SpeakerData.MAX_DISCS ? null : song(SpeakerData.slots(speaker).get(slot));
                if (session != null && entry != null && entry.durationMillis > 0) {
                    session.startedAt = System.currentTimeMillis() - Math.max(0, Math.min(entry.durationMillis - 1500, millis));
                    stop(player.level().getServer(), session);
                }
            }

            @Override
            public void party(ItemStack speaker, int seconds) {
                startParty(player, entity, pos, speaker, seconds);
            }

            @Override
            public void restart(ItemStack speaker) {
                stop(player.level().getServer(), sessions.remove(SpeakerData.id(speaker)));
            }
        };
        Component title = entity < 0 && player.level().getBlockEntity(pos) != null
                ? player.level().getBlockState(pos).getBlock().getName() : Component.translatable("item.musicxcst.speaker");
        Musicxcst.platform().openMenu(player, title, pos,
                (containerId, inventory) -> new SpeakerMenu(containerId, inventory, source, controls, entity, pos));
    }

    /**
     * The volume of one deck: the master volume, the channel fader of the deck and the crossfader, which is
     * only in play while both decks have a disc.
     */
    private static int mixed(Spot spot) {
        ItemStack item = spot.item;
        int master = SpeakerData.volume(item);
        double cross = DeviceData.knob(item, 0, 50) / 100.0;
        int deckSlot = DeviceData.deckB(item);
        boolean both = deckSlot >= 0 && deckSlot < SpeakerData.MAX_DISCS && !SpeakerData.slots(item).get(deckSlot).isEmpty();
        double gate = spot.deckB ? Math.min(1, 2 * cross) : both ? Math.min(1, 2 * (1 - cross)) : 1;
        double channel = DeviceData.knob(item, spot.deckB ? 2 : 1, 100) / 100.0;
        return (int) Math.round(master * gate * channel);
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

    /** The first slot from here on whose disc still has its song, made the current one; null if there is none. */
    /** An album in the slot that is on: its next song, picked at random. Null for a plain disc. */
    private MusicEntry reshuffle(Spot spot) {
        ItemStack on = SpeakerData.disc(spot.item).copy();
        if (!de.coulees.B1progame.musicxcst.item.Albums.is(on)) {
            return null;
        }
        de.coulees.B1progame.musicxcst.item.Albums.shuffle(on);
        SpeakerData.replace(spot.item, SpeakerData.track(spot.item), on);
        changed(spot);
        // beside other discs the album has its one turn, with another song the next time round
        return SpeakerData.count(spot.item) == 1 ? entry(spot.item) : null;
    }

    private MusicEntry skipTo(Spot spot, int from) {
        List<ItemStack> slots = SpeakerData.slots(spot.item);
        for (int i = from; i < slots.size(); i++) {
            MusicEntry entry = song(slots.get(i));
            if (entry != null) {
                SpeakerData.setTrack(spot.item, i);
                changed(spot);
                return entry;
            }
        }
        return null;
    }

    /** A placed speaker keeps its item in the block entity, which has to be told to save. */
    private static void changed(Spot spot) {
        if (spot.entity < 0 && spot.level.getBlockEntity(spot.pos) instanceof SpeakerBlockEntity block) {
            block.setChanged();
        }
    }

    private static boolean isScreen(BlockState state) {
        return Content.isProjector(state) || state.is(Content.VIDEO) || state.is(Content.BIGTV);
    }

    private static boolean screenBlock(Spot spot) {
        return spot.entity < 0 && isScreen(spot.level.getBlockState(BlockPos.containing(spot.center)));
    }

    private void update(MinecraftServer server, Session session, MusicEntry entry, Spot spot) {
        session.spot = spot;
        int maximum = music.config().playbackRadiusBlocks;
        int range = SpeakerData.range(spot.item);
        int carry = range == 0 ? maximum : Math.min(range, maximum);
        // whoever can see a cinema picture must be able to hear it: it carries as far as the picture needs
        if (de.coulees.B1progame.musicxcst.data.ScreenData.cinema(spot.item)) {
            carry = Math.max(carry, Math.min(256, de.coulees.B1progame.musicxcst.data.ScreenData.distance(spot.item)
                    + 2 * de.coulees.B1progame.musicxcst.data.ScreenData.size(spot.item) + 48));
        }
        int radius = carry;
        int volume = mixed(spot);
        long tone = spot.entity < 0 && spot.level.getBlockEntity(BlockPos.containing(spot.center)) instanceof SpeakerBlockEntity own && own.isSubwoofer()
                ? DeviceData.tone(spot.item, own.item()) : DeviceData.tone(spot.item);
        if (session.radius != 0 && session.radius != radius) {
            // how far it carries is part of the sound itself: start it again where it is
            stop(server, session);
        } else if (session.volume != volume || session.tone != tone) {
            Packets.SoundVolume louder = new Packets.SoundVolume(spot.pos, spot.entity, volume, tone);
            session.listeners.all().forEach(id -> send(server, id, louder));
        }
        session.radius = radius;
        session.volume = volume;
        session.tone = tone;
        double reach = radius + Listeners.AHEAD_BLOCKS;
        Set<UUID> inRange = new HashSet<>();
        for (ServerPlayer player : spot.level.players()) {
            if (player.position().distanceToSqr(spot.center) <= reach * reach) {
                inRange.add(player.getUUID());
            }
        }
        session.listeners.update(inRange, id -> {
            Packets.Play play = music.playPacket(entry, spot.pos, System.currentTimeMillis() - session.startedAt,
                    radius, false, volume);
            if (play != null) {
                int mode = spot.entity < 0 && spot.level.getBlockEntity(BlockPos.containing(spot.center)) instanceof SpeakerBlockEntity block && block.isSubwoofer()
                        ? Packets.Play.LOW
                        : spot.entity < 0 && spot.level.getBlockEntity(BlockPos.containing(spot.center)) instanceof SpeakerBlockEntity lead && lead.isSoundbar()
                        ? Packets.Play.BASS : session.follower ? Packets.Play.LIGHT : Packets.Play.FULL;
                Packets.Play shown = play.from(spot.entity).withMode(mode).withTone(tone);
                if (session.follower && !session.leaderScreen && screenBlock(spot)) {
                    // a screen next to a speaker shows only what is in the screen itself
                    shown = shown.withVideo("");
                }
                send(server, id, shown);
                warmNext(server, id, spot.item);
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
