package de.coulees.B1progame.musicxcst.data;

import de.coulees.B1progame.musicxcst.Musicxcst;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * What a written disc carries. Discs written before 1.0 kept their art as a pixel list in the item;
 * those tags are left in place and still drawn.
 */
public record DiscData(String musicId, String displayName, String ownerUuid, String ownerName, String hexColor,
                       String status, String artHash, int style) {
    /** The three looks of the disc item: a 16 px vinyl, a finer 32 px vinyl, or the art as the whole record. */
    public static final int RETRO = 0;
    public static final int VINYL = 1;
    public static final int PICTURE = 2;

    public static final int DEFAULT_COLOR = 0x2C6DCC;
    private static final int INVALID_COLOR = 0xC93A3A;

    public static DiscData of(MusicEntry entry) {
        return new DiscData(entry.musicId, entry.displayName, entry.ownerUuid, entry.ownerName,
                orEmpty(entry.hexColor), entry.status, orEmpty(entry.artHash),
                orEmpty(entry.artHash).isEmpty() ? VINYL : PICTURE);
    }

    /** The disc data of a stack, or null for a blank disc. */
    public static DiscData fromStack(ItemStack stack) {
        if (de.coulees.B1progame.musicxcst.item.Albums.is(stack)) {
            return de.coulees.B1progame.musicxcst.item.Albums.current(stack);
        }
        CompoundTag tag = tag(stack);
        if (tag == null || tag.getStringOr("musicId", "").isBlank()) {
            return null;
        }
        return new DiscData(
                tag.getStringOr("musicId", ""),
                tag.getStringOr("displayName", ""),
                tag.getStringOr("ownerUuid", ""),
                tag.getStringOr("ownerName", ""),
                tag.getStringOr("hexColor", ""),
                tag.getStringOr("status", MusicStatus.INVALID),
                tag.getStringOr("art", ""),
                // Discs from before the choice existed: with art they were picture discs.
                tag.getIntOr("style", !tag.getStringOr("art", "").isEmpty() || tag.getBooleanOr("designCustomEditor", false)
                        || tag.getBooleanOr("designImported", false) ? PICTURE : VINYL));
    }

    /** The raw tag, also used to read the pixel art of old discs. */
    public static CompoundTag tag(ItemStack stack) {
        CustomData custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (custom.isEmpty()) {
            return null;
        }
        CompoundTag root = custom.copyTag();
        return root.contains(Musicxcst.DISC_DATA_KEY) ? root.getCompoundOrEmpty(Musicxcst.DISC_DATA_KEY) : null;
    }

    public boolean invalid() {
        return MusicStatus.isInvalidLike(status);
    }

    public DiscData withStatus(String newStatus) {
        return new DiscData(musicId, displayName, ownerUuid, ownerName, hexColor, newStatus, artHash, style);
    }

    public DiscData withStyle(int newStyle) {
        return new DiscData(musicId, displayName, ownerUuid, ownerName, hexColor, status, artHash, newStyle);
    }

    /** True if the stack already shows this data, so nothing needs to be rewritten. */
    public boolean matches(ItemStack stack) {
        return equals(fromStack(stack));
    }

    public void writeTo(ItemStack stack) {
        CompoundTag old = tag(stack);
        // Old pixel art only survives rewrites of the same song.
        CompoundTag tag = old != null && musicId.equals(old.getStringOr("musicId", "")) ? old : new CompoundTag();
        tag.putString("musicId", musicId);
        tag.putString("displayName", displayName);
        tag.putString("ownerUuid", ownerUuid);
        tag.putString("ownerName", ownerName);
        tag.putString("hexColor", hexColor);
        tag.putString("status", status);
        tag.putString("art", artHash);
        tag.putInt("style", style);
        tag.putInt("schemaVersion", Musicxcst.DISC_SCHEMA_VERSION);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> root.put(Musicxcst.DISC_DATA_KEY, tag));

        int color = invalid() ? INVALID_COLOR : rgb(hexColor, DEFAULT_COLOR);
        stack.set(DataComponents.CUSTOM_NAME, invalid()
                ? Component.literal("[INVALID] " + displayName).withStyle(ChatFormatting.RED)
                : Component.literal(displayName).withColor(color));
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
        stack.set(DataComponents.ITEM_MODEL, Musicxcst.id(invalid() ? "blueprint_cd_invalid"
                : style == RETRO ? "blueprint_cd_retro" : style == PICTURE ? "blueprint_cd_picture" : "blueprint_cd"));
    }

    public static int rgb(String hexColor, int fallback) {
        String hex = hexColor != null && hexColor.startsWith("#") ? hexColor.substring(1) : hexColor;
        return hex != null && hex.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(hex, 16) : fallback;
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
