package de.coulees.B1progame.musicxcst.item;

import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/**
 * The speaker in the hand or the inventory. Disc in the other hand and right click puts it in, sneak and right
 * click takes it out, right click alone switches it on and off. In the inventory, click a disc onto it, or
 * right click it with an empty cursor to take the disc out.
 */
public final class SpeakerItem extends BlockItem {
    public SpeakerItem(Block block, Item.Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack speaker = player.getItemInHand(hand);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (SpeakerData.fits(other)) {
            player.setItemInHand(otherHand, SpeakerData.swap(speaker, other));
        } else if (SpeakerData.disc(speaker).isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.musicxcst.speaker.empty"));
        } else if (player.isShiftKeyDown()) {
            give(player, SpeakerData.swap(speaker, ItemStack.EMPTY));
        } else {
            boolean on = !SpeakerData.on(speaker);
            SpeakerData.setOn(speaker, on);
            player.sendOverlayMessage(Component.translatable(on ? "message.musicxcst.speaker.on" : "message.musicxcst.speaker.off"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack speaker, ItemStack carried, Slot slot, ClickAction action,
                                            Player player, SlotAccess access) {
        if (!slot.allowModification(player)) {
            return false;
        }
        if (SpeakerData.fits(carried)) {
            access.set(SpeakerData.swap(speaker, carried));
            slot.setChanged();
            return true;
        }
        if (action == ClickAction.SECONDARY && carried.isEmpty() && !SpeakerData.disc(speaker).isEmpty()) {
            access.set(SpeakerData.swap(speaker, ItemStack.EMPTY));
            slot.setChanged();
            return true;
        }
        return false;
    }

    public static void give(Player player, ItemStack stack) {
        if (!stack.isEmpty()) {
            player.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        DiscData disc = DiscData.fromStack(SpeakerData.disc(stack));
        tooltip.accept(disc == null ? Component.translatable("tooltip.musicxcst.speaker.empty").withStyle(ChatFormatting.GRAY)
                : Component.literal(disc.displayName()).withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.musicxcst.speaker.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
