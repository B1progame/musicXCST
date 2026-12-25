package de.coulees.B1progame.musicxcst.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.DiscArt;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.mixin.client.ItemStackLayerRenderStateAccessor;
import de.coulees.B1progame.musicxcst.mixin.client.ItemStackRenderStateAccessor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/** Draws disc art on both faces of the item: on the label of a vinyl, or as the whole of a picture disc. */
public final class DiscArtRenderer implements SpecialModelRenderer<Identifier> {
    /** For vinyls: the art sits just outside the vinyl's own sprite. */
    private static final DiscArtRenderer INSTANCE = new DiscArtRenderer(8.52F / 16, 7.48F / 16, false);
    /** For picture discs there is no vinyl between the faces, so the disc gets a rim of its own: a real, thick disc. */
    private static final DiscArtRenderer FLAT = new DiscArtRenderer(8.5F / 16, 7.5F / 16, true);
    private static final DiscArtRenderer COVER = new DiscArtRenderer(8.52F / 16, 7.48F / 16, false);
    private static final Identifier BLANK = Musicxcst.id("textures/item/blueprint_cd.png");
    private final float front;
    private final float back;
    private final boolean rim;
    private final Vector3fc[] extents;

    private DiscArtRenderer(float front, float back, boolean rim) {
        this.rim = rim;
        this.front = front;
        this.back = back;
        this.extents = new Vector3fc[] {new Vector3f(0, 0, back), new Vector3f(1, 1, front)};
    }

    /** Called after Minecraft has built the item's own layers. */
    public static void append(ItemStackRenderState state, ItemStack stack) {
        boolean album = de.coulees.B1progame.musicxcst.item.Albums.is(stack);
        if (!album && !stack.is(Content.BLUEPRINT_CD)) {
            return;
        }
        Identifier texture = album ? DiscArt.square(de.coulees.B1progame.musicxcst.item.Albums.art(stack)) : DiscArt.texture(stack);
        DiscData disc = album ? null : DiscData.fromStack(stack);
        if (texture == null && disc != null && disc.style() == DiscData.PICTURE && !disc.invalid()) {
            // A picture disc has no vinyl of its own: show one until its art has arrived.
            texture = BLANK;
        }
        ItemStackRenderStateAccessor layers = (ItemStackRenderStateAccessor) state;
        if (texture == null || layers.musicxcst$getActiveLayerCount() <= 0) {
            return;
        }
        ItemStackLayerRenderStateAccessor base = (ItemStackLayerRenderStateAccessor) layers.musicxcst$getLayers()[0];
        ItemStackRenderState.LayerRenderState layer = state.newLayer();
        layer.setItemTransform(base.musicxcst$getItemTransform());
        layer.setLocalTransform(base.musicxcst$getLocalTransform());
        layer.setUsesBlockLight(base.musicxcst$getUsesBlockLight());
        DiscArtRenderer renderer = album ? COVER : disc != null && disc.style() == DiscData.PICTURE ? FLAT : INSTANCE;
        layer.setExtents(() -> renderer.extents);
        layer.setupSpecialModel(renderer, texture);
        state.appendModelIdentityElement(texture);
    }

    @Override
    public void submit(Identifier texture, PoseStack pose, SubmitNodeCollector collector, int light, int overlay,
                       boolean foil, int outlineColor) {
        pose.pushPose();
        if (this == COVER) {
            pose.translate(5F / 16, 5F / 16, 0.001F);
            pose.scale(9F / 16, 9F / 16, 1F);
        }
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (entry, buffer) -> {
            vertex(buffer, entry, 0, 0, front, 0, 1, light, overlay, 1);
            vertex(buffer, entry, 1, 0, front, 1, 1, light, overlay, 1);
            vertex(buffer, entry, 1, 1, front, 1, 0, light, overlay, 1);
            vertex(buffer, entry, 0, 1, front, 0, 0, light, overlay, 1);
            vertex(buffer, entry, 1, 0, back, 1, 1, light, overlay, -1);
            vertex(buffer, entry, 0, 0, back, 0, 1, light, overlay, -1);
            vertex(buffer, entry, 0, 1, back, 0, 0, light, overlay, -1);
            vertex(buffer, entry, 1, 1, back, 1, 0, light, overlay, -1);
            if (rim) {
                // the edge: a band of 64 steps in the colour of the picture's own edge
                int steps = 64;
                for (int i = 0; i < steps; i++) {
                    double a = Math.PI * 2 * i / steps;
                    double b = Math.PI * 2 * (i + 1) / steps;
                    float ax = (float) Math.cos(a);
                    float ay = (float) Math.sin(a);
                    float bx = (float) Math.cos(b);
                    float by = (float) Math.sin(b);
                    float u = 0.5F + 0.46F * (float) Math.cos((a + b) / 2);
                    float v = 0.5F - 0.46F * (float) Math.sin((a + b) / 2);
                    float nx = (float) Math.cos((a + b) / 2);
                    float ny = (float) Math.sin((a + b) / 2);
                    side(buffer, entry, 0.5F + 0.5F * ax, 0.5F + 0.5F * ay, back, u, v, light, overlay, nx, ny);
                    side(buffer, entry, 0.5F + 0.5F * bx, 0.5F + 0.5F * by, back, u, v, light, overlay, nx, ny);
                    side(buffer, entry, 0.5F + 0.5F * bx, 0.5F + 0.5F * by, front, u, v, light, overlay, nx, ny);
                    side(buffer, entry, 0.5F + 0.5F * ax, 0.5F + 0.5F * ay, front, u, v, light, overlay, nx, ny);
                }
            }
        });
        pose.popPose();
    }

    private static void side(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                             int light, int overlay, float nx, float ny) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light)
                .setNormal(pose, nx, ny, 0);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int light, int overlay, int normal) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light)
                .setNormal(pose, 0, 0, normal);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (Vector3fc corner : extents) {
            output.accept(corner);
        }
    }

    @Override
    public Identifier extractArgument(ItemStack stack) {
        return DiscArt.texture(stack);
    }
}
