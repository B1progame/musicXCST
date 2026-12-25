package de.coulees.B1progame.musicxcst.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.coulees.B1progame.musicxcst.block.SpeakerBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.Musicxcst;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Eight colour bars along the back of the DJ table that jump with the music. */
public final class DjLightsRenderer implements BlockEntityRenderer<SpeakerBlockEntity, DjLightsRenderer.State> {
    private static final Identifier LIGHT = Musicxcst.id("textures/block/dj_light.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    public static final class State extends BlockEntityRenderState {
        private final float[] bands = new float[8];
        private boolean on;
        private float turn;
        private int wrench;
        private final float[] box = new float[6];
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SpeakerBlockEntity table, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(table, state, partialTick, camera, breaking);
        Playback.Now now = Playback.now(table.getBlockPos());
        state.on = now != null && now.bands() != null;
        for (int i = 0; i < 8; i++) {
            state.bands[i] = state.on ? now.bands()[i] : 0;
        }
        state.wrench = WrenchOverlay.extract(table, state.box);
        state.turn = -((table.getBlockState().getValue(SpeakerBlock.FACING).toYRot() + 180) % 360)
                - de.coulees.B1progame.musicxcst.block.Turn.degrees(table.getBlockState());
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        WrenchOverlay.submit(pose, collector, state.wrench, state.box);
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.rotateDegrees(Axis.YP, state.turn);
        pose.translate(-0.5F, 0, -0.5F);
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(LIGHT), (entry, buffer) -> {
            for (int i = 0; i < 8; i++) {
                float x0 = (2 + i * 1.5F) / 16;
                float x1 = x0 + 1.2F / 16;
                float y0 = 8.02F / 16;
                float y1 = y0 + (state.on ? 1 + 5 * state.bands[i] : 0.6F) / 16;
                int color = state.on ? 0xFF000000 | Mth.hsvToRgb((1 - i / 7F) * 0.33F, 0.85F, 0.5F + 0.5F * state.bands[i])
                        : 0xFF3A3F48;
                z(buffer, entry, x0, x1, y0, y1, 11.5F / 16, color);
            }
        });
        pose.popPose();
    }

    private static void z(VertexConsumer buffer, PoseStack.Pose pose, float x0, float x1, float y0, float y1, float z, int color) {
        vertex(buffer, pose, x1, y0, z, 1, 1, color);
        vertex(buffer, pose, x0, y0, z, 0, 1, color);
        vertex(buffer, pose, x0, y1, z, 0, 0, color);
        vertex(buffer, pose, x1, y1, z, 1, 0, color);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0, 0, -1);
    }
}
