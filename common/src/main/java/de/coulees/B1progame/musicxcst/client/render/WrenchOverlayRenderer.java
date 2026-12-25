package de.coulees.B1progame.musicxcst.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.List;

/**
 * For speakers, soundbars and subwoofers: the wrench's coloured box, and while they play a copy of the block that
 * swells and shakes with the bass, so that the sound can be seen.
 */
public final class WrenchOverlayRenderer implements BlockEntityRenderer<SpeakerBlockEntity, WrenchOverlayRenderer.State> {
    private static final Map<BlockStateModel, List<BlockStateModelPart>> PARTS = new IdentityHashMap<>();

    public static final class State extends BlockEntityRenderState {
        private int wrench;
        private final float[] box = new float[6];
        private BlockState block;
        private float swell;
        private float shake;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SpeakerBlockEntity device, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(device, state, partialTick, camera, breaking);
        state.wrench = WrenchOverlay.extract(device, state.box);
        state.block = device.getBlockState();
        state.swell = 0;
        Playback.Now now = Playback.now(device.getBlockPos());
        if (now != null && now.bands() != null && now.volume() > 0 && Playback.audibleAt(device.getBlockPos())) {
            boolean sub = state.block.is(Content.SUBWOOFER);
            float[] bands = now.bands();
            float level = sub ? Math.max(bands[0], bands[1] * 0.8F) : (bands[0] + bands[1] + bands[2]) / 3F;
            state.swell = (float) Math.sqrt(Math.min(1F, level)) * (sub ? 0.09F : 0.05F);
            state.shake = sub ? 0.012F : 0.006F;
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        WrenchOverlay.submit(pose, collector, state.wrench, state.box);
        if (state.swell < 0.008F || state.block == null) {
            return;
        }
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state.block);
        // collected once per model and not on every frame; a resource reload brings new models and so new entries
        if (PARTS.size() > 256) {
            PARTS.clear();
        }
        List<BlockStateModelPart> parts = PARTS.computeIfAbsent(model, one -> {
            List<BlockStateModelPart> found = new ArrayList<>();
            one.collectParts(RandomSource.create(42L), found);
            return found;
        });
        long time = System.nanoTime() / 1_000_000L;
        float amount = Math.min(1F, state.swell / 0.07F);
        pose.pushPose();
        pose.translate(0.5F + (float) Math.sin(time * 0.09) * state.shake * amount, 0.5F + (float) Math.sin(time * 0.071 + 1) * state.shake * amount,
                0.5F + (float) Math.cos(time * 0.083) * state.shake * amount);
        float scale = 1F + state.swell;
        pose.scale(scale, scale, scale);
        pose.translate(-0.5F, -0.5F, -0.5F);
        collector.submitBlockModel(pose, RenderTypes.cutoutMovingBlock(), parts, new int[0], state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
