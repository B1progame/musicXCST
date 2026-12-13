package de.coulees.B1progame.musicxcst.data;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;
import java.util.UUID;

/**
 * What a speaker carries with it, wherever it is: its disc, whether it is switched on, and an id so that the
 * song keeps running when it moves from the inventory to the floor or a table.
 */
public final class SpeakerData {
    private static final String ID = "musicxcst_speaker";
    private static final String OFF = "musicxcst_speaker_off";

    private SpeakerData() {
    }

    public static ItemStack disc(ItemStack speaker) {
        ItemContainerContents contents = speaker.get(DataComponents.CONTAINER);
        return contents == null ? ItemStack.EMPTY : contents.nonEmptyItemCopyStream().findFirst().orElse(ItemStack.EMPTY);
    }

    /** Only written discs that still have their song go in. */
    public static boolean fits(ItemStack stack) {
        DiscData disc = DiscData.fromStack(stack);
        return disc != null && !disc.invalid();
    }

    /** Puts a disc in (or nothing), switches the speaker on and returns the disc that was inside. */
    public static ItemStack swap(ItemStack speaker, ItemStack disc) {
        ItemStack old = disc(speaker);
        if (disc.isEmpty()) {
            speaker.remove(DataComponents.CONTAINER);
        } else {
            speaker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(disc.copyWithCount(1))));
            if (id(speaker).isEmpty()) {
                change(speaker, tag -> tag.putString(ID, UUID.randomUUID().toString()));
            }
        }
        setOn(speaker, true);
        return old;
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
