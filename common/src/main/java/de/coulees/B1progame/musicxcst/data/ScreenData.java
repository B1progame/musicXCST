package de.coulees.B1progame.musicxcst.data;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** How a screen shows its picture: shape, brightness, and for a projector its size, distance, height and mirror. */
public final class ScreenData {
    public static final int FIT = 0;
    public static final int FILL = 1;
    public static final int STRETCH = 2;
    public static final int BRIGHTER = 1;
    public static final int DARKER = 2;
    public static final int BIGGER = 3;
    public static final int SMALLER = 4;
    public static final int FARTHER = 5;
    public static final int CLOSER = 6;
    public static final int HIGHER = 7;
    public static final int LOWER = 8;
    public static final int MIRROR = 9;
    public static final int LEFT = 10;
    public static final int RIGHT = 11;
    public static final int LEAN_BACK = 12;
    public static final int LEAN = 13;
    public static final int SHAPE = 0;

    private ScreenData() {
    }

    private static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    /** A soundbar mounted in the middle of a big TV: 0 none, 1 light, 2 black. */
    public static int bar(ItemStack stack) {
        return Math.max(0, Math.min(2, tag(stack).getIntOr("bar", 0)));
    }

    public static void setBar(ItemStack stack, int kind) {
        CompoundTag tag = tag(stack);
        if (kind == 0) {
            tag.remove("bar");
        } else {
            tag.putInt("bar", kind);
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static int fit(ItemStack stack) {
        return Math.max(0, Math.min(2, tag(stack).getIntOr("fit", FIT)));
    }

    /** 20 to 100 percent. */
    public static int bright(ItemStack stack) {
        return Math.max(20, Math.min(100, tag(stack).getIntOr("bright", 100)));
    }

    /** The big cinema projector reaches much farther and throws a much larger picture. */
    public static boolean cinema(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("cinema_projector");
    }

    private static int read(ItemStack stack, String key, int low, int high, int start) {
        return Math.max(low, Math.min(high, tag(stack).getIntOr(key, start)));
    }

    /** The width of a projector's picture, in blocks. */
    public static int size(ItemStack stack) {
        return cinema(stack) ? read(stack, "psize", 8, 64, 16) : read(stack, "psize", 2, 12, 4);
    }

    /** How many blocks in front of a projector the picture hangs. */
    public static int distance(ItemStack stack) {
        return cinema(stack) ? read(stack, "pthrow", 4, 96, 16) : read(stack, "pthrow", 1, 24, 4);
    }

    /** Half blocks up. */
    public static int lift(ItemStack stack) {
        return read(stack, "plift", 0, cinema(stack) ? 80 : 16, 0);
    }

    /** Half blocks to the viewer's right; negative is left. */
    public static int shift(ItemStack stack) {
        int most = cinema(stack) ? 48 : 12;
        return read(stack, "pshift", -most, most, 0);
    }

    /** Degrees the picture leans towards the viewer. */
    public static int tilt(ItemStack stack) {
        return read(stack, "ptilt", -45, 45, 0);
    }

    public static boolean mirror(ItemStack stack) {
        return tag(stack).getBooleanOr("pmirror", false);
    }

    private static int step(ItemStack stack) {
        return cinema(stack) ? 4 : 1;
    }

    /** Applies one of the button numbers above. */
    public static void apply(ItemStack stack, int code) {
        CompoundTag tag = tag(stack);
        switch (code) {
            case SHAPE -> tag.putInt("fit", (fit(stack) + 1) % 3);
            case BRIGHTER -> tag.putInt("bright", Math.min(100, bright(stack) + 10));
            case DARKER -> tag.putInt("bright", Math.max(20, bright(stack) - 10));
            case BIGGER -> tag.putInt("psize", size(stack) + step(stack));
            case SMALLER -> tag.putInt("psize", size(stack) - step(stack));
            case FARTHER -> tag.putInt("pthrow", distance(stack) + step(stack));
            case CLOSER -> tag.putInt("pthrow", distance(stack) - step(stack));
            case HIGHER -> tag.putInt("plift", lift(stack) + step(stack));
            case LOWER -> tag.putInt("plift", lift(stack) - step(stack));
            case LEFT -> tag.putInt("pshift", shift(stack) - step(stack));
            case RIGHT -> tag.putInt("pshift", shift(stack) + step(stack));
            case LEAN_BACK -> tag.putInt("ptilt", tilt(stack) - 5);
            case LEAN -> tag.putInt("ptilt", tilt(stack) + 5);
            case MIRROR -> tag.putBoolean("pmirror", !mirror(stack));
            default -> {
                return;
            }
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
