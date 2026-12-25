package de.coulees.B1progame.musicxcst.item;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.block.BigTvBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/**
 * Connects the music devices. The first device that is clicked is chosen; every device clicked after it then plays
 * along with it, from where it stands, so that one disc is enough for all of them. Sneak and click cuts a link.
 */
public final class WrenchItem extends Item {
    private static final double MAX_DISTANCE = 64;

    public WrenchItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockState clicked = level.getBlockState(context.getClickedPos());
        BlockPos pos = clicked.getBlock() instanceof BigTvBlock ? BigTvBlock.controller(clicked, context.getClickedPos()) : context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof SpeakerBlockEntity target)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide() || context.getPlayer() == null) {
            return InteractionResult.SUCCESS;
        }
        var player = context.getPlayer();
        ItemStack wrench = context.getItemInHand();
        String dimension = level.dimension().identifier().toString();
        CompoundTag tag = wrench.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        long chosen = tag.getLongOr("src", Long.MIN_VALUE);
        boolean same = chosen != Long.MIN_VALUE && dimension.equals(tag.getStringOr("dim", ""));
        Component name = level.getBlockState(pos).getBlock().getName();
        if (player.isShiftKeyDown()) {
            if (target.leader() != null) {
                target.setLeader(null);
                player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.unlinked"));
            } else {
                clear(wrench, tag);
                player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.cleared"));
            }
            return InteractionResult.SUCCESS;
        }
        if (!same || BlockPos.of(chosen).equals(pos) || !(level.getBlockEntity(BlockPos.of(chosen)) instanceof SpeakerBlockEntity source)) {
            if (target.leader() != null) {
                player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.is_follower"));
                return InteractionResult.SUCCESS;
            }
            tag.putLong("src", pos.asLong());
            tag.putString("dim", dimension);
            wrench.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.selected", name).withStyle(ChatFormatting.GREEN));
            return InteractionResult.SUCCESS;
        }
        BlockPos from = BlockPos.of(chosen);
        if (pos.equals(target.leader())) {
            target.setLeader(null);
            player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.unlinked"));
        } else if (source.leader() != null) {
            player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.is_follower"));
        } else if (Musicxcst.SERVER.speakers().followersOf(level, pos) > 0) {
            player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.has_followers"));
        } else if (SpeakerData.count(target.item()) > 0) {
            player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.has_discs"));
        } else if (from.distSqr(pos) > MAX_DISTANCE * MAX_DISTANCE) {
            player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.far"));
        } else {
            target.setLeader(from);
            de.coulees.B1progame.musicxcst.server.Achievements.award(player, "surround");
            player.sendOverlayMessage(Component.translatable("message.musicxcst.wrench.linked", name,
                    Musicxcst.SERVER.speakers().followersOf(level, from)).withStyle(ChatFormatting.GREEN));
        }
        return InteractionResult.SUCCESS;
    }

    private static void clear(ItemStack wrench, CompoundTag tag) {
        tag.remove("src");
        tag.remove("dim");
        wrench.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.musicxcst.wrench").withStyle(ChatFormatting.GRAY));
    }
}
