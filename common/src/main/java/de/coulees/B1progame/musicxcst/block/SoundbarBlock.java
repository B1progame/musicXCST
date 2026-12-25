package de.coulees.B1progame.musicxcst.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A wide speaker for the wall or the TV table. Speakers without discs near it play along from where they stand. */
public final class SoundbarBlock extends SpeakerBlock {
    private static final VoxelShape NORTH_SOUTH = Block.box(0, 0, 5.5, 16, 4.5, 10.5);
    private static final VoxelShape EAST_WEST = Block.box(5.5, 0, 0, 10.5, 4.5, 16);

    public SoundbarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }
}
