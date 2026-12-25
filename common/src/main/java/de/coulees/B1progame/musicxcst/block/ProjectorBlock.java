package de.coulees.B1progame.musicxcst.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A small projector: the film hangs in the air in front of it. Sneak and right click picks it up with its discs. */
public final class ProjectorBlock extends SpeakerBlock {
    private static final VoxelShape NORTH_SOUTH = Block.box(3, 0, 1.6, 13, 6, 12);
    private static final VoxelShape EAST_WEST = Block.box(1.6, 0, 3, 12, 6, 13);

    public ProjectorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }
}
