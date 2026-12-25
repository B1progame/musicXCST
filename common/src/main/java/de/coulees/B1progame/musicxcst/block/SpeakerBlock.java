package de.coulees.B1progame.musicxcst.block;

import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import net.minecraft.server.level.ServerPlayer;
import de.coulees.B1progame.musicxcst.item.SpeakerItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A small portable speaker. Sneak and right click with an empty hand to pick it up with its disc. */
public class SpeakerBlock extends Block implements EntityBlock {
    public static final Property<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty PLAYING = BooleanProperty.create("playing");
    /** The black version of the same block. */
    public static final BooleanProperty DARK = BooleanProperty.create("dark");
    /**
     * What stands on it. A device that is lower than a block then grows a tiny speaker up to it, with a top as
     * wide as the thing above.
     */
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<OnTop> ON_TOP =
            net.minecraft.world.level.block.state.properties.EnumProperty.create("on_top", OnTop.class);

    public enum OnTop implements net.minecraft.util.StringRepresentable {
        NONE, SMALL, BAR, PILLAR, WIDE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        static OnTop of(BlockState above) {
            if (above.is(de.coulees.B1progame.musicxcst.init.Content.SPEAKER) || above.is(de.coulees.B1progame.musicxcst.init.Content.PROJECTOR)) {
                return SMALL;
            }
            if (above.is(de.coulees.B1progame.musicxcst.init.Content.SOUNDBAR)) {
                return BAR;
            }
            if (above.is(de.coulees.B1progame.musicxcst.init.Content.TOWER)) {
                return PILLAR;
            }
            return above.getBlock() instanceof SpeakerBlock || above.getBlock() instanceof CdWriterBlock || above.isSolid() ? WIDE : NONE;
        }
    }

    private static final VoxelShape NORTH_SOUTH = Block.box(3, 0, 5.5, 13, 8, 10.5);
    private static final VoxelShape EAST_WEST = Block.box(5.5, 0, 3, 10.5, 8, 13);

    public SpeakerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PLAYING, false).setValue(DARK, false)
                .setValue(Turn.TURN, Turn.STRAIGHT).setValue(ON_TOP, OnTop.NONE));
    }

    /** Only the subwoofer grows a stand for what is put on top of it. */
    static OnTop riser(BlockState self, BlockState above) {
        return self.is(de.coulees.B1progame.musicxcst.init.Content.SUBWOOFER) ? OnTop.of(above) : OnTop.NONE;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return Turn.facingPlayer(defaultBlockState(), context, FACING)
                .setValue(ON_TOP, riser(defaultBlockState(), context.getLevel().getBlockState(context.getClickedPos().above())))
                .setValue(DARK, de.coulees.B1progame.musicxcst.init.Content.isDark(context.getItemInHand()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PLAYING, DARK, Turn.TURN, ON_TOP);
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader level,
                                     net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                                     BlockPos neighbourPos, BlockState neighbour, net.minecraft.util.RandomSource random) {
        return direction == Direction.UP ? state.setValue(ON_TOP, riser(state, neighbour))
                : super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbour, random);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (state.is(de.coulees.B1progame.musicxcst.init.Content.DJ_TABLE)) {
            de.coulees.B1progame.musicxcst.server.Achievements.award(placer instanceof net.minecraft.world.entity.player.Player p ? p : null, "mix_master");
        } else if (state.is(de.coulees.B1progame.musicxcst.init.Content.SUBWOOFER)) {
            de.coulees.B1progame.musicxcst.server.Achievements.award(placer instanceof net.minecraft.world.entity.player.Player p ? p : null, "bass_drop");
        }
        if (level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker) {
            speaker.set(stack.copyWithCount(1));
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SpeakerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (world, pos, current, entity) -> {
            if (entity instanceof SpeakerBlockEntity speaker) {
                speaker.serverTick();
            }
        };
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof de.coulees.B1progame.musicxcst.item.WrenchItem) {
            // the wrench gets the click itself instead of the window opening
            return InteractionResult.PASS;
        }
        if (!SpeakerData.fits(stack)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker) {
            ItemStack item = speaker.item().copy();
            SpeakerItem.insert(player, item, stack);
            speaker.set(item);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    /** A redstone pulse on every beat of the song. */
    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker && speaker.beating() ? 15 : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker)) {
            return InteractionResult.SUCCESS;
        }
        // only the portable speaker jumps back into the hand; everything else has to be mined
        if (player.isShiftKeyDown() && state.is(de.coulees.B1progame.musicxcst.init.Content.SPEAKER)) {
            java.util.List<ItemStack> discs = speaker.takeDiscs(state);
            ItemStack item = speaker.item().copy();
            // emptied first, so that removing the block does not drop it a second time
            speaker.set(ItemStack.EMPTY);
            level.removeBlock(pos, false);
            SpeakerItem.give(player, item);
            discs.forEach(disc -> SpeakerItem.give(player, disc));
        } else {
            Musicxcst.SERVER.speakers().openPlaced((ServerPlayer) player, pos);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }
}
