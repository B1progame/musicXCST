package de.coulees.B1progame.musicxcst.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A TV three blocks wide and two high, made of six blocks. The one at the left bottom (as you look at it) holds the
 * discs; the others only carry their piece of the picture and hand every click on to it.
 */
public final class BigTvBlock extends SpeakerBlock {
    public static final IntegerProperty PX = IntegerProperty.create("px", 0, 2);
    public static final IntegerProperty PY = IntegerProperty.create("py", 0, 1);
    /** The soundbar seen on the bottom middle piece: 0 none, 1 light, 2 black. */
    public static final IntegerProperty BAR = IntegerProperty.create("bar", 0, 2);
    private static final VoxelShape NORTH_SOUTH = Block.box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape EAST_WEST = Block.box(6, 0, 0, 10, 16, 16);

    public BigTvBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PX, 0).setValue(PY, 0).setValue(BAR, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PX, PY, BAR);
    }

    /** The side to the viewer's right when looking at the screen. */
    public static Direction right(BlockState state) {
        return state.getValue(FACING).getCounterClockWise();
    }

    /** The block that holds the discs. */
    public static BlockPos controller(BlockState state, BlockPos pos) {
        return pos.relative(right(state).getOpposite(), state.getValue(PX)).below(state.getValue(PY));
    }

    public static boolean isController(BlockState state) {
        return state.getValue(PX) == 0 && state.getValue(PY) == 0;
    }

    public static BlockPos part(BlockState state, BlockPos controller, int px, int py) {
        return controller.relative(right(state), px).above(py);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        // the block that was clicked becomes the bottom middle, the screen grows to both sides
        state = state.setValue(PX, 1);
        BlockPos left = controller(state, context.getClickedPos());
        for (int px = 0; px < 3; px++) {
            for (int py = 0; py < 2; py++) {
                BlockPos at = part(state, left, px, py);
                if (!(px == 1 && py == 0) && !context.getLevel().getBlockState(at).canBeReplaced()) {
                    if (context.getPlayer() != null) {
                        context.getPlayer().sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.musicxcst.no_room"));
                    }
                    return null;
                }
            }
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        BlockPos left = controller(state, pos);
        for (int px = 0; px < 3; px++) {
            for (int py = 0; py < 2; py++) {
                if (px != 1 || py != 0) {
                    level.setBlock(part(state, left, px, py), state.setValue(PX, px).setValue(PY, py), Block.UPDATE_ALL);
                }
            }
        }
        // the discs live in the bottom left piece
        BlockState corner = level.getBlockState(left);
        super.setPlacedBy(level, left, corner, placer, stack);
        de.coulees.B1progame.musicxcst.server.Achievements.award(placer instanceof net.minecraft.world.entity.player.Player p ? p : null, "home_cinema");
        showBar(level, left, corner, de.coulees.B1progame.musicxcst.data.ScreenData.bar(stack));
    }

    private static void showBar(Level level, BlockPos controller, BlockState state, int bar) {
        BlockPos middle = part(state, controller, 1, 0);
        BlockState piece = level.getBlockState(middle);
        if (piece.getBlock() instanceof BigTvBlock && piece.getValue(BAR) != bar) {
            level.setBlock(middle, piece.setValue(BAR, bar), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        BlockPos controller = controller(state, pos);
        for (int px = 0; px < 3; px++) {
            for (int py = 0; py < 2; py++) {
                BlockPos at = part(state, controller, px, py);
                if (!at.equals(pos) && level.getBlockState(at).is(this)) {
                    level.removeBlock(at, false);
                }
            }
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        BlockPos at = controller(state, pos);
        BlockState held = level.getBlockState(at);
        boolean middle = state.getValue(PX) == 1 && state.getValue(PY) == 0;
        boolean bar = stack.is(de.coulees.B1progame.musicxcst.init.Content.SOUNDBAR_ITEM) || stack.is(de.coulees.B1progame.musicxcst.init.Content.SOUNDBAR_DARK_ITEM);
        if (middle && bar && level.getBlockEntity(at) instanceof de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity tv
                && de.coulees.B1progame.musicxcst.data.ScreenData.bar(tv.item()) == 0
                && de.coulees.B1progame.musicxcst.data.SpeakerData.count(stack) == 0) {
            if (!level.isClientSide()) {
                ItemStack item = tv.item().copy();
                de.coulees.B1progame.musicxcst.data.ScreenData.setBar(item, stack.is(de.coulees.B1progame.musicxcst.init.Content.SOUNDBAR_DARK_ITEM) ? 2 : 1);
                tv.set(item);
                showBar(level, at, held, de.coulees.B1progame.musicxcst.data.ScreenData.bar(item));
                if (!player.isCreative()) {
                    stack.shrink(1);
                }
                player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.musicxcst.bar_mounted"));
                de.coulees.B1progame.musicxcst.server.Achievements.award(player, "sound_wall");
            }
            return InteractionResult.SUCCESS;
        }
        return held.is(this) ? super.useItemOn(stack, held, level, at, player, hand, hit) : InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos at = controller(state, pos);
        BlockState held = level.getBlockState(at);
        if (state.getValue(PX) == 1 && state.getValue(PY) == 0 && player.isShiftKeyDown()
                && level.getBlockEntity(at) instanceof de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity tv
                && de.coulees.B1progame.musicxcst.data.ScreenData.bar(tv.item()) > 0) {
            if (!level.isClientSide()) {
                ItemStack item = tv.item().copy();
                boolean dark = de.coulees.B1progame.musicxcst.data.ScreenData.bar(item) == 2;
                de.coulees.B1progame.musicxcst.data.ScreenData.setBar(item, 0);
                tv.set(item);
                showBar(level, at, held, 0);
                de.coulees.B1progame.musicxcst.item.SpeakerItem.give(player, new ItemStack(dark
                        ? de.coulees.B1progame.musicxcst.init.Content.SOUNDBAR_DARK_ITEM : de.coulees.B1progame.musicxcst.init.Content.SOUNDBAR_ITEM));
            }
            return InteractionResult.SUCCESS;
        }
        return held.is(this) ? super.useWithoutItem(held, level, at, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }
}
