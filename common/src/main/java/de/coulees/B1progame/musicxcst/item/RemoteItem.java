package de.coulees.B1progame.musicxcst.item;

import de.coulees.B1progame.musicxcst.block.BigTvBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.Musicxcst;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/** Click a device to link the remote to it. Click in the air to play or pause it from far away. */
public final class RemoteItem extends Item {
    private static final double RANGE = 128;

    public RemoteItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof SpeakerBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide() || context.getPlayer() == null) {
            return InteractionResult.SUCCESS;
        }
        BlockState clicked = level.getBlockState(context.getClickedPos());
        BlockPos pos = clicked.getBlock() instanceof BigTvBlock ? BigTvBlock.controller(clicked, context.getClickedPos()) : context.getClickedPos();
        ItemStack remote = context.getItemInHand();
        CompoundTag tag = remote.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putLong("dev", pos.asLong());
        tag.putString("dim", level.dimension().identifier().toString());
        remote.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        context.getPlayer().sendOverlayMessage(Component.translatable("message." + Musicxcst.MOD_ID + ".remote.linked",
                level.getBlockState(pos).getBlock().getName()).withStyle(ChatFormatting.GREEN));
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        CompoundTag tag = player.getItemInHand(hand).getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        long dev = tag.getLongOr("dev", Long.MIN_VALUE);
        if (dev == Long.MIN_VALUE || !level.dimension().identifier().toString().equals(tag.getStringOr("dim", ""))) {
            player.sendOverlayMessage(Component.translatable("message." + Musicxcst.MOD_ID + ".remote.unlinked"));
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = BlockPos.of(dev);
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof SpeakerBlockEntity device)) {
            player.sendOverlayMessage(Component.translatable("message." + Musicxcst.MOD_ID + ".remote.gone"));
            return InteractionResult.SUCCESS;
        }
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > RANGE * RANGE) {
            player.sendOverlayMessage(Component.translatable("message." + Musicxcst.MOD_ID + ".remote.far"));
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = device.item().copy();
        if (player.isShiftKeyDown()) {
            int volume = SpeakerData.volume(stack) + 20;
            volume = volume > 100 ? 20 : volume;
            SpeakerData.setVolume(stack, volume);
            player.sendOverlayMessage(Component.translatable("message." + Musicxcst.MOD_ID + ".remote.volume", volume));
        } else {
            boolean on = !SpeakerData.on(stack);
            SpeakerData.setOn(stack, on);
            player.sendOverlayMessage(Component.translatable("message." + Musicxcst.MOD_ID + (on ? ".remote.playing" : ".remote.paused")));
        }
        device.set(stack);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip." + Musicxcst.MOD_ID + ".remote").withStyle(ChatFormatting.GRAY));
    }
}
