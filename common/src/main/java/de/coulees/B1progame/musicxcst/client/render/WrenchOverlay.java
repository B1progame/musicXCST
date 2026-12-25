package de.coulees.B1progame.musicxcst.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.block.BigTvBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * While a wrench is in the hand, every device near you is covered in a colour that says what a click would do:
 * green is the chosen one, blue plays along with it, yellow can be linked, red cannot.
 */
public final class WrenchOverlay {
    private static final Identifier WHITE = Musicxcst.id("textures/misc/wrench_overlay.png");
    private static final int GREEN = 0x3DFF8A;
    private static final int BLUE = 0x35B6FF;
    private static final int YELLOW = 0xFFD23D;
    private static final int RED = 0xFF4545;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static volatile Map<BlockPos, Integer> colors = Map.of();

    private WrenchOverlay() {
    }

    /** Works out the colours once per tick, for the devices around the player. */
    public static void update(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            colors = Map.of();
            return;
        }
        ItemStack wrench = mc.player.getMainHandItem().is(Content.WRENCH) ? mc.player.getMainHandItem()
                : mc.player.getOffhandItem().is(Content.WRENCH) ? mc.player.getOffhandItem() : ItemStack.EMPTY;
        if (wrench.isEmpty()) {
            colors = Map.of();
            return;
        }
        CompoundTag tag = wrench.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        long saved = tag.getLongOr("src", Long.MIN_VALUE);
        BlockPos chosen = saved != Long.MIN_VALUE && mc.level.dimension().identifier().toString().equals(tag.getStringOr("dim", ""))
                ? BlockPos.of(saved) : null;
        List<SpeakerBlockEntity> all = new java.util.ArrayList<>();
        int chunkX = mc.player.blockPosition().getX() >> 4;
        int chunkZ = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof SpeakerBlockEntity device && !(device.getBlockState().getBlock() instanceof BigTvBlock
                            && !BigTvBlock.isController(device.getBlockState()))) {
                        all.add(device);
                    }
                }
            }
        }
        Set<BlockPos> leaders = new HashSet<>();
        for (SpeakerBlockEntity device : all) {
            if (device.leader() != null) {
                leaders.add(device.leader());
            }
        }
        SpeakerBlockEntity source = chosen == null ? null : mc.level.getBlockEntity(chosen) instanceof SpeakerBlockEntity own ? own : null;
        Map<BlockPos, Integer> out = new HashMap<>();
        for (SpeakerBlockEntity device : all) {
            BlockPos pos = device.getBlockPos();
            int color;
            if (source != null && pos.equals(chosen)) {
                color = GREEN;
            } else if (device.leader() != null) {
                color = BLUE;
            } else if (source != null) {
                boolean can = source.leader() == null && SpeakerData.count(device.item()) == 0 && !leaders.contains(pos)
                        && chosen.distSqr(pos) <= 64 * 64;
                color = can ? YELLOW : RED;
            } else {
                color = leaders.contains(pos) ? GREEN : YELLOW;
            }
            out.put(pos, color);
            if (device.getBlockState().getBlock() instanceof BigTvBlock) {
                for (int px = 0; px < 3; px++) {
                    for (int py = 0; py < 2; py++) {
                        out.put(BigTvBlock.part(device.getBlockState(), pos, px, py), color);
                    }
                }
            }
        }
        colors = out;
    }

    private static BlockPos anchor(net.minecraft.world.level.Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof BigTvBlock ? BigTvBlock.controller(state, pos) : pos;
    }

    /** The colour for this device (0 if none) and its box in block coordinates. */
    public static int extract(SpeakerBlockEntity device, float[] box) {
        Integer color = colors.get(device.getBlockPos());
        if (color == null) {
            return 0;
        }
        AABB bounds = new AABB(0, 0, 0, 1, 1, 1);
        if (device.getLevel() != null) {
            VoxelShape shape = device.getBlockState().getShape(device.getLevel(), device.getBlockPos());
            if (!shape.isEmpty()) {
                bounds = shape.bounds();
            }
        }
        float e = 0.012F;
        box[0] = (float) bounds.minX - e;
        box[1] = (float) bounds.minY - e;
        box[2] = (float) bounds.minZ - e;
        box[3] = (float) bounds.maxX + e;
        box[4] = (float) bounds.maxY + e;
        box[5] = (float) bounds.maxZ + e;
        boolean aimed = false;
        if (Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && device.getLevel() != null) {
            aimed = anchor(device.getLevel(), hit.getBlockPos()).equals(anchor(device.getLevel(), device.getBlockPos()));
        }
        double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 260.0);
        int alpha = (int) ((aimed ? 150 : 62) + 26 * pulse);
        return alpha << 24 | color;
    }

    /** Draws the coloured box; the pose is the block's corner. */
    public static void submit(PoseStack pose, SubmitNodeCollector collector, int color, float[] box) {
        if (color == 0) {
            return;
        }
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WHITE), (entry, buffer) -> {
            float x0 = box[0];
            float y0 = box[1];
            float z0 = box[2];
            float x1 = box[3];
            float y1 = box[4];
            float z1 = box[5];
            // each side twice, so that it shows from inside as well
            for (int side = 0; side < 2; side++) {
                boolean flip = side == 1;
                quad(buffer, entry, color, flip, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
                quad(buffer, entry, color, flip, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
                quad(buffer, entry, color, flip, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
                quad(buffer, entry, color, flip, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
                quad(buffer, entry, color, flip, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
                quad(buffer, entry, color, flip, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
            }
        });
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, int color, boolean flip,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        if (flip) {
            vertex(buffer, pose, color, dx, dy, dz, 0, 0);
            vertex(buffer, pose, color, cx, cy, cz, 1, 0);
            vertex(buffer, pose, color, bx, by, bz, 1, 1);
            vertex(buffer, pose, color, ax, ay, az, 0, 1);
        } else {
            vertex(buffer, pose, color, ax, ay, az, 0, 1);
            vertex(buffer, pose, color, bx, by, bz, 1, 1);
            vertex(buffer, pose, color, cx, cy, cz, 1, 0);
            vertex(buffer, pose, color, dx, dy, dz, 0, 0);
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, int color, float x, float y, float z, float u, float v) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
