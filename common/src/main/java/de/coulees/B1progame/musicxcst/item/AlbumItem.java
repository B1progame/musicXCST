package de.coulees.B1progame.musicxcst.item;

import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * Many discs in one sleeve. It goes wherever a disc goes and plays them in random order. Discs are put in and
 * taken out in the inventory, like with the portable speaker.
 */
public final class AlbumItem extends Item {
    private final int slots;

    public AlbumItem(Properties properties, int slots) {
        super(properties);
        this.slots = slots;
    }

    public int slots() {
        return slots;
    }

    /** Right click into the air (or at a plain block) opens the book. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            de.coulees.B1progame.musicxcst.client.screen.AlbumScreen.open(hand);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack album, Slot slot, ClickAction action, Player player) {
        ItemStack other = slot.getItem();
        if (action != ClickAction.SECONDARY) {
            return false;
        }
        if (other.isEmpty()) {
            ItemStack out = Albums.take(album);
            if (!out.isEmpty()) {
                slot.safeInsert(out);
            }
            return !out.isEmpty();
        }
        if (Albums.accepts(other) && slot.mayPickup(player) && Albums.add(album, other)) {
            other.shrink(1);
            slot.setChanged();
            return true;
        }
        return false;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack album, ItemStack carried, Slot slot, ClickAction action,
                                            Player player, SlotAccess access) {
        if (!slot.allowModification(player)) {
            return false;
        }
        if (Albums.accepts(carried)) {
            if (Albums.add(album, carried)) {
                carried.shrink(1);
                slot.setChanged();
            }
            return true;
        }
        if (action == ClickAction.SECONDARY && carried.isEmpty() && Albums.count(album) > 0) {
            access.set(Albums.take(album));
            slot.setChanged();
            return true;
        }
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        out.accept(Component.translatable("item.musicxcst.album.count", Albums.count(stack), slots).withStyle(ChatFormatting.GRAY));
        int shown = 0;
        for (ItemStack disc : Albums.discs(stack)) {
            DiscData data = DiscData.fromStack(disc);
            if (data != null && shown++ < 6) {
                out.accept(Component.literal(data.displayName()).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        if (shown > 6) {
            out.accept(Component.literal("...").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (Albums.count(stack) == 0) {
            out.accept(Component.translatable("item.musicxcst.album.hint").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
