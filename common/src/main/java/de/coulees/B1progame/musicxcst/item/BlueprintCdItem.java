package de.coulees.B1progame.musicxcst.item;

import de.coulees.B1progame.musicxcst.data.DiscData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

public final class BlueprintCdItem extends Item {
    public BlueprintCdItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        DiscData data = DiscData.fromStack(stack);
        if (data == null) {
            tooltip.accept(Component.translatable("tooltip.musicxcst.blueprint_cd.blank").withStyle(ChatFormatting.AQUA));
            tooltip.accept(Component.translatable("tooltip.musicxcst.blueprint_cd.blank_hint").withStyle(ChatFormatting.GRAY));
            return;
        }

        if (data.invalid()) {
            tooltip.accept(Component.translatable("tooltip.musicxcst.blueprint_cd.invalid_warning").withStyle(ChatFormatting.RED));
            return;
        }
        tooltip.accept(Component.translatable("tooltip.musicxcst.blueprint_cd.owner", data.ownerName()).withStyle(ChatFormatting.GRAY));
    }
}
