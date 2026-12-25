package de.coulees.B1progame.musicxcst.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.coulees.B1progame.musicxcst.block.BigTvBlock;
import de.coulees.B1progame.musicxcst.block.SpeakerBlock;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.client.DiscArt;
import de.coulees.B1progame.musicxcst.client.Films;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.ScreenData;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the picture on the screens: the film while it plays, otherwise a preview picture of the disc inside.
 * Everything is worked out as if the screen faced north; the whole piece is turned to its real direction.
 */
public final class TvRenderer implements BlockEntityRenderer<SpeakerBlockEntity, TvRenderer.State> {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int TV = 0;
    private static final int PROJECTOR = 1;
    private static final int VIDEO = 2;
    private static final int BIG = 3;

    public static final class State extends BlockEntityRenderState {
        private int wrench;
        private final float[] box = new float[6];
        private boolean film;
        private Identifier art;
        private float turn;
        float quarter;
        private int kind;
        private int px;
        private int py;
        private int fit;
        private int shade = -1;
        private int size = 4;
        private int distance = 4;
        private int lift;
        private boolean mirror;
        int shift;
        int tilt;
    }

    /** The colour every corner gets in the picture being drawn: white at full brightness. */
    private static int shade = -1;

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SpeakerBlockEntity tv, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(tv, state, partialTick, camera, breaking);
        BlockState block = tv.getBlockState();
        state.kind = Content.isProjector(block) ? PROJECTOR : block.is(Content.VIDEO) ? VIDEO : block.is(Content.BIGTV) ? BIG : TV;
        state.wrench = WrenchOverlay.extract(tv, state.box);
        BlockPos holder = tv.getBlockPos();
        state.px = 0;
        state.py = 0;
        if (state.kind == BIG) {
            holder = BigTvBlock.controller(block, holder);
            state.px = block.getValue(BigTvBlock.PX);
            state.py = block.getValue(BigTvBlock.PY);
        }
        SpeakerBlockEntity holderBe = tv.getLevel() != null && tv.getLevel().getBlockEntity(holder) instanceof SpeakerBlockEntity own ? own : tv;
        var set = holderBe.item();
        state.fit = ScreenData.fit(set);
        int level = Math.round(255 * ScreenData.bright(set) / 100F);
        state.shade = 0xFF000000 | level << 16 | level << 8 | level;
        state.size = ScreenData.size(set);
        state.distance = ScreenData.distance(set);
        state.lift = ScreenData.lift(set);
        state.mirror = ScreenData.mirror(set);
        state.shift = ScreenData.shift(set);
        state.tilt = ScreenData.tilt(set);
        boolean filmHere = Films.showing(de.coulees.B1progame.musicxcst.client.Playback.videoAt(holder));
        state.film = Films.hasPicture() && filmHere;
        state.art = null;
        // while a film is on its way the screen stays dark: the disc cover must not cover the film
        if (!filmHere && state.kind != PROJECTOR && tv.getLevel() != null
                && tv.getLevel().getBlockEntity(holder) instanceof SpeakerBlockEntity source) {
            DiscData disc = DiscData.fromStack(SpeakerData.disc(source.item()));
            if (disc != null && !disc.artHash().isEmpty()) {
                state.art = DiscArt.square(disc.artHash());
            }
        }
        Direction facing = block.getValue(SpeakerBlock.FACING);
        state.turn = -((facing.toYRot() + 180) % 360);
        state.quarter = state.turn;
        // a projector's picture stays flat on the wall; a screen turns with its block
        if (state.kind != PROJECTOR) {
            state.turn -= de.coulees.B1progame.musicxcst.block.Turn.degrees(block);
        }
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        WrenchOverlay.submit(pose, collector, state.wrench, state.box);
        if (!state.film && state.art == null) {
            return;
        }
        pose.pushPose();
        float around = state.kind == BIG ? state.quarter : state.turn;
        float middle = state.kind == BIG ? state.px - 1 : 0;
        pose.translate(0.5F, 0, 0.5F);
        pose.rotateDegrees(Axis.YP, around);
        pose.translate(middle, 0, 0);
        pose.rotateDegrees(Axis.YP, state.turn - around);
        pose.translate(-middle, 0, 0);
        pose.translate(-0.5F, 0, -0.5F);
        Identifier texture = state.film ? Films.SCREEN : state.art;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (entry, buffer) -> {
            shade = state.shade;
            if (state.kind == PROJECTOR) {
                projector(state, buffer, entry);
                return;
            }
            // the screen in the block, as the viewer sees it: left edge xl (the larger x), right edge xr
            float xl;
            float xr;
            float yb;
            float yt;
            float z;
            switch (state.kind) {
                case VIDEO -> {
                    xl = 14.5F / 16;
                    xr = 1.5F / 16;
                    yb = 1.5F / 16;
                    yt = 14.5F / 16;
                    z = -0.01F;
                }
                case BIG -> {
                    big(state, buffer, entry, state.film);
                    return;
                }
                default -> {
                    xl = 15F / 16;
                    xr = 1F / 16;
                    yb = 3.8F / 16;
                    yt = 11.675F / 16;
                    z = 6.97F / 16;
                }
            }
            float width = xl - xr;
            float height = yt - yb;
            float aspect = state.film ? 16F / 9 : 1F;
            float w = Math.min(width, height * aspect);
            float h = w / aspect;
            float u0 = 0;
            float u1 = 1;
            float v0 = 0;
            float v1 = 1;
            if (state.fit != ScreenData.FIT) {
                w = width;
                h = height;
                if (state.fit == ScreenData.FILL) {
                    float frame = width / height;
                    if (aspect > frame) {
                        u0 = (1 - frame / aspect) / 2;
                        u1 = 1 - u0;
                    } else {
                        v0 = (1 - aspect / frame) / 2;
                        v1 = 1 - v0;
                    }
                }
            }
            float cx = (xl + xr) / 2;
            float cy = (yb + yt) / 2;
            quad(buffer, entry, cx + w / 2, cx - w / 2, cy - h / 2, cy + h / 2, z, u0, u1, v0, v1);
        });
        pose.popPose();
    }

    /** One piece of the 3 x 2 screen: the picture, kept in its shape, cut to the part that lies in this block. */
    private static void big(State state, VertexConsumer buffer, PoseStack.Pose entry, boolean film) {
        float aspect = film ? 16F / 9 : 1F;
        float picW = Math.min(3F, 2F * aspect);
        float picH = picW / aspect;
        float uS = 0;
        float uSpan = 1;
        float vS = 0;
        float vSpan = 1;
        if (state.fit != ScreenData.FIT) {
            picW = 3F;
            picH = 2F;
            if (state.fit == ScreenData.FILL) {
                if (aspect > 1.5F) {
                    uSpan = 1.5F / aspect;
                    uS = (1 - uSpan) / 2;
                } else {
                    vSpan = aspect / 1.5F;
                    vS = (1 - vSpan) / 2;
                }
            }
        }
        float x0 = (3F - picW) / 2;
        float y0 = (2F - picH) / 2;
        float left = Math.max(x0, state.px);
        float right = Math.min(x0 + picW, state.px + 1);
        float bottom = Math.max(y0, state.py);
        float top = Math.min(y0 + picH, state.py + 1);
        if (right <= left || top <= bottom) {
            return;
        }
        float z = 5.97F / 16;
        quad(buffer, entry, 1 - (left - state.px), 1 - (right - state.px), bottom - state.py, top - state.py, z,
                uS + uSpan * (left - x0) / picW, uS + uSpan * (right - x0) / picW,
                vS + vSpan * (1 - (top - y0) / picH), vS + vSpan * (1 - (bottom - y0) / picH));
    }

    private static void projector(State state, VertexConsumer buffer, PoseStack.Pose entry) {
        float x0 = 0.5F - state.size / 2F - state.shift * 0.5F;
        float x1 = x0 + state.size;
        float y0 = 0.3F + state.lift * 0.5F;
        float height = state.size * 9F / 16;
        // leaning turns the picture about its lower edge
        double lean = Math.toRadians(state.tilt);
        float y1 = y0 + (float) (height * Math.cos(lean));
        float z = 0.5F - state.distance;
        float zt = z + (float) (height * Math.sin(lean));
        float ul = state.mirror ? 1 : 0;
        float ur = state.mirror ? 0 : 1;
        vertex(buffer, entry, x0, y0, z, ul, 1);
        vertex(buffer, entry, x1, y0, z, ur, 1);
        vertex(buffer, entry, x1, y1, zt, ur, 0);
        vertex(buffer, entry, x0, y1, zt, ul, 0);
        float zb = z - 0.01F;
        float ztb = zt - 0.01F;
        vertex(buffer, entry, x1, y0, zb, ur, 1);
        vertex(buffer, entry, x0, y0, zb, ul, 1);
        vertex(buffer, entry, x0, y1, ztb, ul, 0);
        vertex(buffer, entry, x1, y1, ztb, ur, 0);
    }

    /** A flat picture seen from the front; xl is the viewer's left edge, so u grows towards xr. */
    private static void quad(VertexConsumer buffer, PoseStack.Pose entry,
                             float xl, float xr, float yb, float yt, float z, float uL, float uR, float vT, float vB) {
        vertex(buffer, entry, xr, yb, z, uR, vB);
        vertex(buffer, entry, xl, yb, z, uL, vB);
        vertex(buffer, entry, xl, yt, z, uL, vT);
        vertex(buffer, entry, xr, yt, z, uR, vT);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        buffer.addVertex(pose, x, y, z).setColor(shade).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT)
                .setNormal(pose, 0, 0, -1);
    }

    @Override
    public int getViewDistance() {
        return 384;
    }
}
