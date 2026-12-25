package de.coulees.B1progame.musicxcst.menu;

import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/** A speaker's window: nine disc slots over the player's inventory. The discs live in the speaker item. */
public final class SpeakerMenu extends AbstractContainerMenu {
    /** The speaker being edited, placed or in a hand. Only the server has one. */
    public interface Source {
        ItemStack get();

        void set(ItemStack stack);

        boolean valid(Player player);

        /** The inventory slot the speaker sits in, which must not move while the window is open; -1 if none. */
        int lockedSlot();
    }

    public interface Controls {
        int maxRange();

        /** How many other devices play along with this one. */
        default int followers() {
            return 0;
        }

        /** True if this one plays along with another device. */
        default boolean follows() {
            return false;
        }

        /** Jumps in the song of the second deck. */
        default void seekDeckB(ItemStack speaker, long millis) {
        }

        /** The song that is on starts again from its beginning. */
        void restart(ItemStack speaker);

        /** Watch party: starts the device for everybody near it after this many seconds. */
        default void party(ItemStack speaker, int seconds) {
        }

        /** Jumps to this point of the song that is on. */
        void seek(ItemStack speaker, long millis);
    }

    public static final int OFFHAND = 40;
    public static final int POWER = 0;
    public static final int PREVIOUS = 1;
    public static final int NEXT = 2;
    public static final int RANGE = 3;
    /** The DJ table's sound pads: PAD to PAD + 7. */
    public static final int PAD = 500;
    /** Plays the song round and round. */
    public static final int LOOP = 420;
    /** 400 plus one of the picture settings in ScreenData. */
    public static final int SCREEN = 400;
    /** 99000 plus a slot puts that disc on the second deck; 99009 empties the second deck. */
    public static final int DECK = 99000;
    /** 100000 plus 101 times a knob plus its value (0 to 100) sets a mixer knob. */
    public static final int KNOB = 100000;
    public static final int PARTY = 200000;
    public static final int SEEK = 1000;
    /** As SEEK, for the second deck. */
    public static final int SEEK_B = 300000;
    public static final int SELECT = 100;
    public static final int VOLUME = 200;
    private static final int DISCS = SpeakerData.MAX_DISCS;
    private static final int DATA_TRACK = 0;
    private static final int DATA_ON = 1;
    private static final int DATA_VOLUME = 2;
    private static final int DATA_RANGE = 3;
    private static final int DATA_MAX_RANGE = 4;
    private static final int DATA_ENTITY = 5;
    private static final int DATA_FOLLOWERS = 6;
    private static final int DATA_FOLLOWS = 7;
    private static final int DATA_SIZE = 8;
    /** No block can be this low, so such a position means: the speaker in a hand. */
    private static final int HELD_Y = -2048;

    private final SimpleContainer discs = new SimpleContainer(DISCS);
    private final ContainerData data;
    private final Source source;
    private final Controls controls;
    private final BlockPos pos;
    private final int entity;
    /** What the speaker held when the slots were last filled from it or written to it. */
    private Object seen;
    private Player owner;

    /** The client's side: the server fills it. */
    public SpeakerMenu(int containerId, Inventory inventory, BlockPos pos) {
        this(containerId, inventory, null, null, -1, pos);
    }

    public SpeakerMenu(int containerId, Inventory inventory, Source source, Controls controls, int entity, BlockPos pos) {
        super(Content.SPEAKER_MENU, containerId);
        this.source = source;
        this.controls = controls;
        this.entity = entity;
        this.pos = pos.immutable();
        for (int i = 0; i < DISCS; i++) {
            addSlot(new Slot(discs, i, 20 + i * 18, 104) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return SpeakerData.fits(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public void setChanged() {
                    super.setChanged();
                    store();
                }
            });
        }
        int locked = source == null ? -1 : source.lockedSlot();
        for (int i = 0; i < 36; i++) {
            int index = i < 27 ? i + 9 : i - 27;
            int y = i < 27 ? 166 + i / 9 * 18 : 224;
            addSlot(new Slot(inventory, index, 20 + i % 9 * 18, y) {
                @Override
                public boolean mayPickup(Player player) {
                    return index != locked && !isSpeakerInUse(player, getItem());
                }
            });
        }
        if (source == null) {
            data = new SimpleContainerData(DATA_SIZE);
        } else {
            load();
            data = new ContainerData() {
                @Override
                public int get(int index) {
                    ItemStack speaker = source.get();
                    return switch (index) {
                        case DATA_TRACK -> SpeakerData.track(speaker);
                        case DATA_ON -> SpeakerData.on(speaker) ? 1 : 0;
                        case DATA_VOLUME -> SpeakerData.volume(speaker);
                        case DATA_RANGE -> SpeakerData.range(speaker);
                        case DATA_MAX_RANGE -> controls.maxRange();
                        case DATA_ENTITY -> entity;
                        case DATA_FOLLOWERS -> controls.followers();
                        case DATA_FOLLOWS -> controls.follows() ? 1 : 0;
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {
                }

                @Override
                public int getCount() {
                    return DATA_SIZE;
                }
            };
        }
        addDataSlots(data);
    }

    public static BlockPos held(InteractionHand hand) {
        return new BlockPos(hand.ordinal(), HELD_Y, 0);
    }

    /** The client cannot see which slot is locked, only that it holds the speaker in the hand. */
    private boolean isSpeakerInUse(Player player, ItemStack stack) {
        return source == null && pos.getY() == HELD_Y
                && stack == player.getItemInHand(InteractionHand.values()[pos.getX()]);
    }

    public boolean held() {
        return pos.getY() == HELD_Y;
    }

    public BlockPos pos() {
        return pos;
    }

    public int track() {
        return data.get(DATA_TRACK);
    }

    public boolean on() {
        return data.get(DATA_ON) != 0;
    }

    public int volume() {
        return data.get(DATA_VOLUME);
    }

    public int range() {
        int maximum = data.get(DATA_MAX_RANGE);
        int range = data.get(DATA_RANGE);
        return range == 0 ? maximum : Math.min(range, maximum);
    }

    /** The player carrying this speaker, as an entity number, or -1 for a placed one. */
    public int entity() {
        return data.get(DATA_ENTITY);
    }

    public int followers() {
        return data.get(DATA_FOLLOWERS);
    }

    public boolean follows() {
        return data.get(DATA_FOLLOWS) != 0;
    }

    public ItemStack disc(int slot) {
        return discs.getItem(slot);
    }

    private void load() {
        ItemStack speaker = source.get();
        var slots = SpeakerData.slots(speaker);
        for (int i = 0; i < DISCS; i++) {
            discs.setItem(i, slots.get(i));
        }
        seen = speaker.get(DataComponents.CONTAINER);
    }

    /** Someone else may have put a disc in meanwhile: take that over before anything is written back. */
    private void sync() {
        if (source != null && !Objects.equals(seen, source.get().get(DataComponents.CONTAINER))) {
            load();
        }
    }

    private void store() {
        if (source == null || owner == null || !source.valid(owner)) {
            return;
        }
        ItemStack speaker = source.get().copy();
        SpeakerData.store(speaker, discs.getItems());
        source.set(speaker);
        seen = speaker.get(DataComponents.CONTAINER);
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        owner = player;
        sync();
        // the number keys and F would swap the speaker itself away
        if (source != null && input == ContainerInput.SWAP && button == source.lockedSlot()) {
            return;
        }
        super.clicked(slot, button, input, player);
    }

    @Override
    public void broadcastChanges() {
        sync();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (source == null || !source.valid(player)) {
            return false;
        }
        if (button >= PAD && button < PAD + 8) {
            de.coulees.B1progame.musicxcst.server.SoundPads.play(player, button - PAD);
            return true;
        }
        owner = player;
        sync();
        de.coulees.B1progame.musicxcst.server.Speakers.soon();
        ItemStack speaker = source.get().copy();
        int track = SpeakerData.track(speaker);
        if (button == POWER) {
            SpeakerData.setOn(speaker, !SpeakerData.on(speaker));
        } else if ((button == PREVIOUS || button == NEXT) && de.coulees.B1progame.musicxcst.item.Albums.is(SpeakerData.disc(speaker))
                && SpeakerData.count(speaker) == 1) {
            ItemStack album = SpeakerData.disc(speaker).copy();
            de.coulees.B1progame.musicxcst.item.Albums.shuffle(album);
            SpeakerData.replace(speaker, track, album);
            SpeakerData.setOn(speaker, true);
            controls.restart(speaker);
        } else if (button == PREVIOUS || button == NEXT) {
            var slots = SpeakerData.slots(speaker);
            int step = button == NEXT ? 1 : DISCS - 1;
            for (int i = 1; i <= DISCS; i++) {
                int slot = (track + i * step) % DISCS;
                if (!slots.get(slot).isEmpty()) {
                    SpeakerData.setTrack(speaker, slot);
                    SpeakerData.setOn(speaker, true);
                    controls.restart(speaker);
                    break;
                }
            }
        } else if (button == PARTY) {
            SpeakerData.setOn(speaker, false);
            controls.party(speaker, 10);
        } else if (button == RANGE) {
            SpeakerData.setRange(speaker, nextRange(range(), controls.maxRange()));
        } else if (button >= SELECT && button < SELECT + DISCS && !SpeakerData.slots(speaker).get(button - SELECT).isEmpty()) {
            SpeakerData.setTrack(speaker, button - SELECT);
            SpeakerData.setOn(speaker, true);
            controls.restart(speaker);
        } else if (button >= SEEK_B && button < SEEK_B + 90000) {
            controls.seekDeckB(speaker, (button - SEEK_B) * 1000L);
            return true;
        } else if (button == LOOP) {
            de.coulees.B1progame.musicxcst.data.DeviceData.setLoopSong(speaker, !de.coulees.B1progame.musicxcst.data.DeviceData.loopSong(speaker));
        } else if (button >= SCREEN && button <= SCREEN + 15) {
            de.coulees.B1progame.musicxcst.data.ScreenData.apply(speaker, button - SCREEN);
        } else if (button >= DECK && button <= DECK + DISCS) {
            int slot = button - DECK;
            boolean empty = slot == DISCS || SpeakerData.slots(speaker).get(slot).isEmpty();
            de.coulees.B1progame.musicxcst.data.DeviceData.setDeckB(speaker, empty ? -1 : slot);
        } else if (button >= KNOB && button < KNOB + de.coulees.B1progame.musicxcst.data.DeviceData.KNOBS * 101) {
            de.coulees.B1progame.musicxcst.data.DeviceData.setKnob(speaker, (button - KNOB) / 101, (button - KNOB) % 101);
        } else if (button >= SEEK && button < DECK) {
            controls.seek(speaker, (button - SEEK) * 1000L);
            return true;
        } else if (button >= VOLUME && button <= VOLUME + 100) {
            SpeakerData.setVolume(speaker, button - VOLUME);
        } else {
            return false;
        }
        source.set(speaker);
        return true;
    }

    /** 16, 32, 64, as far as the server allows, and round again. */
    private static int nextRange(int now, int maximum) {
        for (int step : new int[] {16, 32, 64}) {
            if (step > now && step < maximum) {
                return step;
            }
        }
        return now < maximum ? maximum : Math.min(16, maximum);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        owner = player;
        sync();
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack result = stack.copy();
        if (index < DISCS) {
            if (!moveItemStackTo(stack, DISCS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!SpeakerData.fits(stack) || !moveItemStackTo(stack, 0, DISCS, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return source == null || source.valid(player);
    }
}
