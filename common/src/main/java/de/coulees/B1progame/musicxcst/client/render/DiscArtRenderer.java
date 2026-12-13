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
    private static final DiscArtRenderer INSTANCE = new DiscArtRenderer();
    private static final Identifier BLANK = Musicxcst.id("textures/item/blueprint_cd.png");
    private static final float FRONT = 8.52F / 16;
    private static final float BACK = 7.48F / 16;
    private static final Vector3fc[] EXTENTS = {new Vector3f(0, 0, BACK), new Vector3f(1, 1, FRONT)};

    private DiscArtRenderer() {
    }

    /** Called after Minecraft has built the item's own layers. */
    public static void append(ItemStackRenderState state, ItemStack stack) {
        if (!stack.is(Content.BLUEPRINT_CD)) {
            return;
        }
        Identifier texture = DiscArt.texture(stack);
        DiscData disc = DiscData.fromStack(stack);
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
        layer.setExtents(() -> EXTENTS);
        layer.setupSpecialModel(INSTANCE, texture);
        state.appendModelIdentityElement(texture);
    }

    @Override
    public void submit(Identifier texture, PoseStack pose, SubmitNodeCollector collector, int light, int overlay,
                       boolean foil, int outlineColor) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (entry, buffer) -> {
            vertex(buffer, entry, 0, 0, FRONT, 0, 1, light, overlay, 1);
            vertex(buffer, entry, 1, 0, FRONT, 1, 1, light, overlay, 1);
            vertex(buffer, entry, 1, 1, FRONT, 1, 0, light, overlay, 1);
            vertex(buffer, entry, 0, 1, FRONT, 0, 0, light, overlay, 1);
            vertex(buffer, entry, 1, 0, BACK, 1, 1, light, overlay, -1);
            vertex(buffer, entry, 0, 0, BACK, 0, 1, light, overlay, -1);
            vertex(buffer, entry, 0, 1, BACK, 0, 0, light, overlay, -1);
            vertex(buffer, entry, 1, 1, BACK, 1, 0, light, overlay, -1);
        });
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int light, int overlay, int normal) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light)
                .setNormal(pose, 0, 0, normal);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (Vector3fc corner : EXTENTS) {
            output.accept(corner);
        }
    }

    @Override
    public Identifier extractArgument(ItemStack stack) {
        return DiscArt.texture(stack);
    }
}
