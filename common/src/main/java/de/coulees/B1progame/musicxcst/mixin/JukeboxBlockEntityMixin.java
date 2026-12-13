package de.coulees.B1progame.musicxcst.mixin;

import de.coulees.B1progame.musicxcst.Musicxcst;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(JukeboxBlockEntity.class)
public abstract class JukeboxBlockEntityMixin extends BlockEntity {
    protected JukeboxBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    @Inject(method = "setTheItem", at = @At("TAIL"))
    private void musicxcst$inserted(ItemStack stack, CallbackInfo ci) {
        if (getLevel() instanceof ServerLevel level) {
            Musicxcst.SERVER.jukeboxes().holds(level, getBlockPos(), stack);
        }
    }

    /** Once a second, so jukeboxes loaded with the world start playing again. */
    @Inject(method = "tick", at = @At("TAIL"))
    private static void musicxcst$tick(Level level, BlockPos pos, BlockState state, JukeboxBlockEntity jukebox, CallbackInfo ci) {
        if (level instanceof ServerLevel server && server.getGameTime() % 20L == 0L) {
            Musicxcst.SERVER.jukeboxes().holds(server, pos, jukebox.getTheItem());
        }
    }

    @Inject(method = "popOutTheItem", at = @At("HEAD"))
    private void musicxcst$popped(CallbackInfo ci) {
        musicxcst$stop();
    }

    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void musicxcst$removed(CallbackInfo ci) {
        musicxcst$stop();
    }

    @Unique
    private void musicxcst$stop() {
        if (getLevel() instanceof ServerLevel level) {
            Musicxcst.SERVER.jukeboxes().stop(level, getBlockPos());
        }
    }
}
