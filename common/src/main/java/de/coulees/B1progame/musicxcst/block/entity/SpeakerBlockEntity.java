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
    private ItemStack item;
    /** The device this one plays along with (set with the wrench), or null. */
    private BlockPos leader;
    private long beatAt = Long.MIN_VALUE / 2;
    private boolean beatOn;

    /** The bass of the song hit just now: redstone gets a short pulse. */
    public void beat(long now) {
        if (now - beatAt < 2) {
            return;
        }
        beatAt = now;
        if (!beatOn) {
            beatOn = true;
            poke();
        }
    }

    public boolean beating() {
        return level != null && level.getGameTime() - beatAt <= 3;
    }

    private void poke() {
        if (level != null) {
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    public SpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(Content.entityTypeFor(state), pos, state);
        item = fresh(state);
    }

    /** The pieces of a big TV other than the first hold nothing. */
    private static ItemStack fresh(BlockState state) {
        if (state.is(Content.BIGTV) && !de.coulees.B1progame.musicxcst.block.BigTvBlock.isController(state)) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(own(state));
    }

    private boolean controller() {
        return !getBlockState().is(Content.BIGTV) || de.coulees.B1progame.musicxcst.block.BigTvBlock.isController(getBlockState());
    }

    private static net.minecraft.world.item.Item own(BlockState state) {
        return Content.itemFor(state);
    }

    /** The bass box: it only ever plays the deep sounds. */
    public boolean isSubwoofer() {
        return getBlockState().is(Content.SUBWOOFER);
    }

    /** The soundbar leads: speakers around it follow it. */
    public boolean isSoundbar() {
        // a big TV only is one with a soundbar mounted in its middle
        if (getBlockState().is(Content.BIGTV) && de.coulees.B1progame.musicxcst.data.ScreenData.bar(item) == 0) {
            return false;
        }
        return getBlockState().is(Content.SOUNDBAR) || Content.isProjector(getBlockState())
                || getBlockState().is(Content.VIDEO) || getBlockState().is(Content.BIGTV)
                || de.coulees.B1progame.musicxcst.api.Extensions.leader(getBlockState());
    }

    public BlockPos leader() {
        return leader;
    }

    public void setLeader(BlockPos pos) {
        leader = pos == null ? null : pos.immutable();
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public ItemStack item() {
        return item;
    }

    public void set(ItemStack stack) {
        item = stack;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    public void serverTick() {
        if (beatOn && !beating()) {
            beatOn = false;
            poke();
        }
        if (!controller()) {
            return;
        }
        Musicxcst.SERVER.speakers().placed(this);
    }

    /**
     * Takes the discs out before the device is broken or picked up, and returns them. Only the small speaker,
     * which is made to be carried around, keeps them inside.
     */
    public java.util.List<ItemStack> takeDiscs(BlockState state) {
        java.util.List<ItemStack> discs = new java.util.ArrayList<>();
        if (state.is(Content.SPEAKER) || item.isEmpty()) {
            return discs;
        }
        for (int slot = 0; slot < de.coulees.B1progame.musicxcst.data.SpeakerData.MAX_DISCS; slot++) {
            ItemStack disc = de.coulees.B1progame.musicxcst.data.SpeakerData.remove(item, slot);
            if (!disc.isEmpty()) {
                discs.add(disc);
            }
        }
        if (!discs.isEmpty()) {
            de.coulees.B1progame.musicxcst.data.DeviceData.setDeckB(item, -1);
            de.coulees.B1progame.musicxcst.data.SpeakerData.setOn(item, true);
        }
        return discs;
    }

    /** Broken, blown up or replaced: it falls out as the item it was. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null && !item.isEmpty()) {
            for (ItemStack disc : takeDiscs(state)) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, disc);
            }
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
        if (leader != null) {
            output.putLong("leader", leader.asLong());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        long link = input.getLongOr("leader", Long.MIN_VALUE);
        leader = link == Long.MIN_VALUE ? null : BlockPos.of(link);
        item = input.read("speaker", ItemStack.CODEC).orElseGet(() -> fresh(getBlockState()));
    }
}
