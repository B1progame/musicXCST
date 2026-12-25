package de.coulees.B1progame.musicxcst.client;

import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.chunk.LevelChunk;

/** While a wrench is in the hand: lights run along every link towards the device that plays, and the chosen one glows. */
final class WrenchView {
    private static final int LINES = 40;
    private static final DustParticleOptions CYAN = new DustParticleOptions(0x35D6FF, 0.55F);
    private static final DustParticleOptions GREEN = new DustParticleOptions(0x5CFF9D, 0.8F);
    private static final DustParticleOptions PINK = new DustParticleOptions(0xFF4FD8, 0.8F);

    private WrenchView() {
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.level.getGameTime() % 3 != 0) {
            return;
        }
        ItemStack wrench = mc.player.getMainHandItem().is(Content.WRENCH) ? mc.player.getMainHandItem()
                : mc.player.getOffhandItem().is(Content.WRENCH) ? mc.player.getOffhandItem() : ItemStack.EMPTY;
        if (wrench.isEmpty()) {
            return;
        }
        int phase = (int) (mc.level.getGameTime() / 3 % 4);
        int lines = 0;
        int chunkX = mc.player.blockPosition().getX() >> 4;
        int chunkZ = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -5; dx <= 5 && lines < LINES; dx++) {
            for (int dz = -5; dz <= 5 && lines < LINES; dz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof SpeakerBlockEntity follower && follower.leader() != null
                            && mc.level.getBlockEntity(follower.leader()) instanceof SpeakerBlockEntity && lines++ < LINES) {
                        line(mc, follower.getBlockPos(), follower.leader(), phase);
                    }
                }
            }
        }
    }

    /** Dots that move from the leader to the one that plays along. */
    private static void line(Minecraft mc, BlockPos follower, BlockPos leader, int phase) {
        double length = Math.sqrt(follower.distSqr(leader));
        int dots = (int) Math.min(80, length);
        for (int i = 0; i < dots; i++) {
            double t = (i + phase / 4.0) / Math.max(1, dots);
            double x = leader.getX() + 0.5 + (follower.getX() - leader.getX()) * t;
            double y = leader.getY() + 0.5 + (follower.getY() - leader.getY()) * t;
            double z = leader.getZ() + 0.5 + (follower.getZ() - leader.getZ()) * t;
            mc.level.addParticle(CYAN, x, y, z, 0, 0, 0);
        }
    }
}
