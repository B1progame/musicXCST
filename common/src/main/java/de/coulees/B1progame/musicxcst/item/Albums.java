package de.coulees.B1progame.musicxcst.item;

import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** What an album holds, which of its discs is on, and its painted cover. */
public final class Albums {
    private static final String NOW = "musicxcst_album_now";
    private static final String ART = "musicxcst_album_art";

    private Albums() {
    }

    public static boolean is(ItemStack stack) {
        return stack.getItem() instanceof AlbumItem;
    }

    /** Only written blueprint discs go into an album. */
    public static boolean accepts(ItemStack stack) {
        DiscData disc = stack.is(Content.BLUEPRINT_CD) ? DiscData.fromStack(stack) : null;
        return disc != null && !disc.invalid();
    }

    private static NonNullList<ItemStack> slots(ItemStack album) {
        NonNullList<ItemStack> slots = NonNullList.withSize(((AlbumItem) album.getItem()).slots(), ItemStack.EMPTY);
        ItemContainerContents contents = album.get(DataComponents.CONTAINER);
        if (contents != null) {
            contents.copyInto(slots);
        }
        return slots;
    }

    public static List<ItemStack> discs(ItemStack album) {
        List<ItemStack> discs = new ArrayList<>();
        for (ItemStack stack : slots(album)) {
            if (!stack.isEmpty()) {
                discs.add(stack);
            }
        }
        return discs;
    }

    public static int count(ItemStack album) {
        return discs(album).size();
    }

    public static boolean add(ItemStack album, ItemStack disc) {
        List<ItemStack> discs = discs(album);
        if (discs.size() >= ((AlbumItem) album.getItem()).slots()) {
            return false;
        }
        discs.add(disc.copyWithCount(1));
        album.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(discs));
        CompoundTag tag = tag(album);
        tag.putInt(NOW, ThreadLocalRandom.current().nextInt(discs.size()));
        album.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return true;
    }

    /** Takes the disc that was put in last. */
    public static ItemStack take(ItemStack album) {
        List<ItemStack> discs = discs(album);
        if (discs.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return takeAt(album, discs.size() - 1);
    }

    private static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    /** The place of the disc that is on. */
    public static int playing(ItemStack album) {
        return now(album, count(album));
    }

    private static void select(ItemStack album, int index) {
        CompoundTag tag = tag(album);
        tag.putInt(NOW, index);
        album.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static ItemStack takeAt(ItemStack album, int index) {
        List<ItemStack> discs = discs(album);
        if (index < 0 || index >= discs.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = discs.remove(index).copy();
        if (discs.isEmpty()) {
            album.remove(DataComponents.CONTAINER);
        } else {
            album.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(discs));
        }
        return out;
    }

    /** A click in the book. The album is checked again here: the client's word is not enough. */
    public static void click(Player player, Packets.AlbumAction click) {
        ItemStack album = player.getItemInHand(click.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!is(album)) {
            return;
        }
        int index = click.index();
        if (click.action() == Packets.AlbumAction.SELECT && index >= 0 && index < count(album)) {
            select(album, index);
        } else if (click.action() == Packets.AlbumAction.TAKE) {
            ItemStack out = takeAt(album, index);
            if (!out.isEmpty()) {
                SpeakerItem.give(player, out);
            }
        } else if (click.action() == Packets.AlbumAction.PUT && index >= 0 && index < 36) {
            ItemStack disc = player.getInventory().getItem(index);
            if (accepts(disc) && add(album, disc)) {
                disc.shrink(1);
                if (count(album) >= ((AlbumItem) album.getItem()).slots()) {
                    de.coulees.B1progame.musicxcst.server.Achievements.award(player, "album_full");
                    if (((AlbumItem) album.getItem()).slots() >= 30) {
                        de.coulees.B1progame.musicxcst.server.Achievements.award(player, "album_collection");
                    }
                }
            }
        }
    }

    private static int now(ItemStack album, int count) {
        return count == 0 ? 0 : Math.floorMod(tag(album).getIntOr(NOW, 0), count);
    }

    /** Picks another disc at random for the next song. */
    public static void shuffle(ItemStack album) {
        int count = count(album);
        if (count > 1) {
            CompoundTag tag = tag(album);
            tag.putInt(NOW, (now(album, count) + 1 + ThreadLocalRandom.current().nextInt(count - 1)) % count);
            album.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
    }

    public static String art(ItemStack album) {
        return tag(album).getStringOr(ART, "");
    }

    public static void paint(ItemStack album, String art) {
        CompoundTag tag = tag(album);
        tag.putString(ART, art);
        album.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static final String BOOK = "musicxcst_album_book";

    public static String book(ItemStack album) {
        return tag(album).getStringOr(BOOK, "");
    }

    /** Takes over what was written, checked and cut to size. */
    public static void write(ItemStack album, String json) {
        java.util.Set<String> songs = new java.util.LinkedHashSet<>();
        for (ItemStack stack : discs(album)) {
            DiscData disc = DiscData.fromStack(stack);
            if (disc != null) {
                songs.add(disc.musicId());
            }
        }
        CompoundTag tag = tag(album);
        tag.putString(BOOK, de.coulees.B1progame.musicxcst.data.AlbumBook.clean(json, songs));
        album.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** The disc that is on, wearing the album's cover if it has one. Null for an empty album. */
    public static DiscData current(ItemStack album) {
        List<ItemStack> discs = discs(album);
        if (discs.isEmpty()) {
            return null;
        }
        DiscData disc = DiscData.fromStack(discs.get(now(album, discs.size())));
        String art = art(album);
        if (disc == null || art.isEmpty()) {
            return disc;
        }
        return new DiscData(disc.musicId(), disc.displayName(), disc.ownerUuid(), disc.ownerName(), disc.hexColor(),
                disc.status(), art, DiscData.PICTURE);
    }
}
