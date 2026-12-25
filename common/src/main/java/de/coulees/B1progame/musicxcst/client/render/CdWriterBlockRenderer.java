package de.coulees.B1progame.musicxcst.client.render;

import com.geckolib.renderer.GeoBlockRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.coulees.B1progame.musicxcst.block.Turn;
import de.coulees.B1progame.musicxcst.block.CdWriterBlock;
import de.coulees.B1progame.musicxcst.block.entity.CdWriterBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.Direction;

public final class CdWriterBlockRenderer extends GeoBlockRenderer<CdWriterBlockEntity, BlockEntityRenderState> {
    public CdWriterBlockRenderer(BlockEntityRendererProvider.Context context) {
        super(context, new CdWriterGeoModel());
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    protected void tryRotateByBlockstate(RenderPassInfo pass, PoseStack pose) {
        super.tryRotateByBlockstate(pass, pose);
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null) {
            pose.rotateDegrees(Axis.YP, -Turn.degrees(level.getBlockState(((BlockEntityRenderState) (Object) pass.renderState()).blockPos)));
        }
    }

    @Override
    protected Direction getBlockStateDirection(CdWriterBlockEntity blockEntity) {
        return blockEntity.getBlockState().getValue(CdWriterBlock.FACING);
    }
}
