package de.coulees.B1progame.musicxcst.block;

import de.coulees.B1progame.musicxcst.block.SpeakerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A DJ table: a music device with nine discs that leads the speakers around it, with beat lights on top. */
public final class DjTableBlock extends SpeakerBlock {
    private static final VoxelShape NORTH_SOUTH = Block.box(0, 0, 2, 16, 8, 14);
    private static final VoxelShape EAST_WEST = Block.box(2, 0, 0, 14, 8, 16);

    public DjTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }
}
