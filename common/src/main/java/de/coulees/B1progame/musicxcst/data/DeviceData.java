package de.coulees.B1progame.musicxcst.data;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Mixer settings of a device, kept on its item: eight knobs from 0 to 100 whose meaning belongs to the device,
 * and a second deck. Knobs {@link #BASS}, {@link #TREBLE} and {@link #FILTER} shape the sound for everyone who hears it.
 */
public final class DeviceData {
    public static final int KNOBS = 12;
    /** 50 is neutral. */
    public static final int BASS = 3;
    /** 50 is neutral. */
    public static final int TREBLE = 4;
    /** A low pass sweep: 0 is off, 100 leaves only the deepest sounds. */
    public static final int FILTER = 5;
    /** Echo amount from 0 (off) to 100. */
    public static final int ECHO = 6;

    private DeviceData() {
    }

    private static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static int knob(ItemStack stack, int knob, int fallback) {
        return Math.max(0, Math.min(100, tag(stack).getIntOr("k" + knob, fallback)));
    }

    public static void setKnob(ItemStack stack, int knob, int value) {
        if (knob < 0 || knob >= KNOBS) {
            return;
        }
        CompoundTag tag = tag(stack);
        tag.putInt("k" + knob, Math.max(0, Math.min(100, value)));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** The slot that plays on the second deck at the same time, or -1. */
    public static int deckB(ItemStack stack) {
        return tag(stack).getIntOr("deckb", -1);
    }

    public static void setDeckB(ItemStack stack, int slot) {
        CompoundTag tag = tag(stack);
        if (slot < 0) {
            tag.remove("deckb");
        } else {
            tag.putInt("deckb", slot);
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** A beat repeat: 0 off, 1 to 3 repeat the last quarter, half or whole second while the song runs on underneath. */
    public static final int LOOP = 7;

    /** Whether the song that plays goes round again instead of moving on, for every kind of device. */
    public static boolean loopSong(ItemStack stack) {
        return tag(stack).getBooleanOr("loopsong", false);
    }

    public static void setLoopSong(ItemStack stack, boolean loop) {
        CompoundTag tag = tag(stack);
        if (loop) {
            tag.putBoolean("loopsong", true);
        } else {
            tag.remove("loopsong");
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Sweeping jet sound, 0 to 100. */
    public static final int FLANGER = 8;
    /** Old game console grit, 0 to 100. */
    public static final int CRUSH = 9;
    /** Chops the sound in a rhythm, 0 to 100. */
    public static final int GATE = 10;
    /** A filter that opens and closes by itself, 0 to 100. */
    public static final int WOBBLE = 11;

    /** Bass, treble, filter, echo, beat repeat and effects in one number for the sound engine; 0 when all are neutral. */
    public static long tone(ItemStack stack) {
        return tone(stack, knob(stack, BASS, 50));
    }

    /** A subwoofer plays with its leader's settings, but how strong it is is its own. */
    public static long tone(ItemStack leader, ItemStack subwoofer) {
        return tone(leader, knob(subwoofer, BASS, 50));
    }

    private static long tone(ItemStack stack, int bass) {
        int treble = knob(stack, TREBLE, 50);
        int filter = knob(stack, FILTER, 0);
        int echo = knob(stack, ECHO, 0);
        int loop = Math.min(3, knob(stack, LOOP, 0));
        long effects = 0;
        for (int i = 0; i < 4; i++) {
            effects |= (long) knob(stack, FLANGER + i, 0) << 32 + 7 * i;
        }
        if (bass == 50 && treble == 50 && filter == 0 && echo == 0 && loop == 0 && effects == 0) {
            return 0;
        }
        return effects | (loop << 29 | 1 << 28 | echo << 21 | filter << 14 | treble << 7 | bass) & 0xFFFFFFFFL;
    }
}
