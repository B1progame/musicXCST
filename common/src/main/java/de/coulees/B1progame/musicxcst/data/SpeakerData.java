package de.coulees.B1progame.musicxcst.data;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;
import java.util.UUID;

/**
 * What a speaker carries with it, wherever it is: its discs, whether it is switched on, and an id so that the
 * song keeps running when it moves from the inventory to the floor or a table.
 */
public final class SpeakerData {
    private static final String ID = "musicxcst_speaker";
    private static final String OFF = "musicxcst_speaker_off";
    private static final String TRACK = "musicxcst_speaker_track";
    private static final String VOLUME = "musicxcst_speaker_volume";
    private static final String RANGE = "musicxcst_speaker_range";

    private SpeakerData() {
    }

    public static final int MAX_DISCS = 9;

    /** The nine disc slots, empty ones included. */
    public static NonNullList<ItemStack> slots(ItemStack speaker) {
        NonNullList<ItemStack> slots = NonNullList.withSize(MAX_DISCS, ItemStack.EMPTY);
        ItemContainerContents contents = speaker.get(DataComponents.CONTAINER);
        if (contents != null) {
            contents.copyInto(slots);
        }
        return slots;
    }

    public static int count(ItemStack speaker) {
        return (int) slots(speaker).stream().filter(stack -> !stack.isEmpty()).count();
    }

    /** The slot that is on: the chosen one, or the next filled one after it. */
    public static int track(ItemStack speaker) {
        List<ItemStack> slots = slots(speaker);
        int chosen = Math.max(0, Math.min(MAX_DISCS - 1, tag(speaker).getIntOr(TRACK, 0)));
        for (int i = 0; i < MAX_DISCS; i++) {
            if (!slots.get((chosen + i) % MAX_DISCS).isEmpty()) {
                return (chosen + i) % MAX_DISCS;
            }
        }
        return 0;
    }

    public static void setTrack(ItemStack speaker, int track) {
        change(speaker, tag -> tag.putInt(TRACK, track));
    }

    public static ItemStack disc(ItemStack speaker) {
        return slots(speaker).get(track(speaker));
    }

    /** Only written discs that still have their song go in. */
    public static boolean fits(ItemStack stack) {
        DiscData disc = DiscData.fromStack(stack);
        return disc != null && !disc.invalid();
    }

    /** Puts a disc in the first free slot; false if all nine are full. */
    public static boolean add(ItemStack speaker, ItemStack disc) {
        NonNullList<ItemStack> slots = slots(speaker);
        for (int i = 0; i < MAX_DISCS; i++) {
            if (slots.get(i).isEmpty()) {
                slots.set(i, disc.copyWithCount(1));
                store(speaker, slots);
                return true;
            }
        }
        return false;
    }

    /** Puts a changed stack back into its slot. */
    public static void replace(ItemStack speaker, int slot, ItemStack stack) {
        NonNullList<ItemStack> slots = slots(speaker);
        slots.set(slot, stack);
        store(speaker, slots);
    }

    /** Takes the disc out of one slot. */
    public static ItemStack remove(ItemStack speaker, int slot) {
        NonNullList<ItemStack> slots = slots(speaker);
        if (slot < 0 || slot >= MAX_DISCS) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = slots.set(slot, ItemStack.EMPTY);
        store(speaker, slots);
        return removed;
    }

    /** Saves the slots; the first disc put into an empty speaker starts playing. */
    public static void store(ItemStack speaker, List<ItemStack> slots) {
        boolean wasEmpty = count(speaker) == 0;
        if (slots.stream().allMatch(ItemStack::isEmpty)) {
            speaker.remove(DataComponents.CONTAINER);
            return;
        }
        speaker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(slots));
        ensureId(speaker);
        if (wasEmpty) {
            for (int i = 0; i < slots.size(); i++) {
                if (!slots.get(i).isEmpty()) {
                    setTrack(speaker, i);
                    break;
                }
            }
            setOn(speaker, true);
        }
    }

    public static void ensureId(ItemStack speaker) {
        if (id(speaker).isEmpty()) {
            change(speaker, tag -> tag.putString(ID, UUID.randomUUID().toString()));
        }
    }

    public static int volume(ItemStack speaker) {
        return Math.max(0, Math.min(100, tag(speaker).getIntOr(VOLUME, 100)));
    }

    public static void setVolume(ItemStack speaker, int volume) {
        change(speaker, tag -> tag.putInt(VOLUME, Math.max(0, Math.min(100, volume))));
    }

    /** How many blocks far it is heard; 0 means as far as the server allows. */
    public static int range(ItemStack speaker) {
        return Math.max(0, tag(speaker).getIntOr(RANGE, 0));
    }

    public static void setRange(ItemStack speaker, int range) {
        change(speaker, tag -> tag.putInt(RANGE, Math.max(0, range)));
    }

    public static String id(ItemStack speaker) {
        return tag(speaker).getStringOr(ID, "");
    }

    public static boolean on(ItemStack speaker) {
        return !tag(speaker).getBooleanOr(OFF, false);
    }

    public static void setOn(ItemStack speaker, boolean on) {
        change(speaker, tag -> {
            if (on) {
                tag.remove(OFF);
            } else {
                tag.putBoolean(OFF, true);
            }
        });
    }

    private static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void change(ItemStack stack, java.util.function.Consumer<CompoundTag> change) {
        CompoundTag tag = tag(stack);
        change.accept(tag);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
