package de.coulees.B1progame.musicxcst.block.entity;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A placed speaker keeps the item it was, disc and all. */
public final class SpeakerBlockEntity extends BlockEntity {
    private ItemStack item = new ItemStack(Content.SPEAKER_ITEM);

    public SpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(Content.SPEAKER_ENTITY, pos, state);
    }

    public ItemStack item() {
        return item;
    }

    public void set(ItemStack stack) {
        item = stack;
        setChanged();
    }

    public void serverTick() {
        Musicxcst.SERVER.speakers().placed(this);
    }

    /** Broken, blown up or replaced: it falls out as the item it was. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null && !item.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, item);
            item = ItemStack.EMPTY;
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!item.isEmpty()) {
            output.store("speaker", ItemStack.CODEC, item);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        item = input.read("speaker", ItemStack.CODEC).orElseGet(() -> new ItemStack(Content.SPEAKER_ITEM));
    }
}
