package de.coulees.B1progame.musicxcst.block;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Devices face the player in steps of 15 degrees: the block keeps the nearest of the four directions, plus how far
 * it is turned from it (-30 to +45 degrees, clockwise). The clickable box stays on the four directions.
 */
public final class Turn {
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 5);
    /** Not turned at all; also what blocks placed by older versions get. */
    public static final int STRAIGHT = 2;

    private Turn() {
    }

    /** The state turned so that its front looks at whoever places it. */
    public static BlockState facingPlayer(BlockState state, BlockPlaceContext context,
                                          net.minecraft.world.level.block.state.properties.Property<Direction> property) {
        int steps = Math.round(Mth.wrapDegrees(context.getRotation() + 180) / 15F);
        int quarter = Math.floorDiv(steps + 2, 6);
        int off = steps - quarter * 6;
        Direction facing = Direction.from2DDataValue(Math.floorMod(quarter, 4));
        return state.setValue(property, facing).setValue(TURN, off + STRAIGHT);
    }

    /** Degrees the block is turned clockwise from its direction. */
    public static float degrees(BlockState state) {
        return state.hasProperty(TURN) ? (state.getValue(TURN) - STRAIGHT) * 15F : 0;
    }
}
