package de.coulees.B1progame.musicxcst.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import de.coulees.B1progame.musicxcst.client.Playback;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.Vec3;

/** The song title floating above a jukebox that plays one of our discs. */
public final class NowPlayingRenderer implements BlockEntityRenderer<JukeboxBlockEntity, NowPlayingRenderer.State> {
    public static final class State extends BlockEntityRenderState {
        private String title;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(JukeboxBlockEntity jukebox, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(jukebox, state, partialTick, camera, breaking);
        state.title = Playback.title(jukebox.getBlockPos());
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.title != null) {
            collector.submitNameTag(pose, new Vec3(0.5, 1.1, 0.5), 0, Component.literal("♫ " + state.title),
                    false, state.lightCoords, camera);
        }
    }

    @Override
    public int getViewDistance() {
        return 24;
    }
}
