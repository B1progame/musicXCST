package de.coulees.B1progame.musicxcst;

import de.coulees.B1progame.musicxcst.block.entity.CdWriterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;

/** The few things Fabric and NeoForge do differently. */
public interface Platform {
    <T> T register(Registry<? super T> registry, Identifier id, T value);

    <T extends BlockEntity> BlockEntityType<T> blockEntityType(BlockEntityFactory<T> factory, Block block);

    <T extends AbstractContainerMenu> MenuType<T> menuType(PositionMenuFactory<T> factory);

    void openCdWriter(ServerPlayer player, CdWriterBlockEntity writer, BlockPos pos);

    /** Does nothing if the player's client does not have the mod. */
    void send(ServerPlayer player, CustomPacketPayload payload);

    interface BlockEntityFactory<T extends BlockEntity> {
        T create(BlockPos pos, BlockState state);
    }

    interface PositionMenuFactory<T extends AbstractContainerMenu> {
        T create(int containerId, Inventory inventory, BlockPos pos);
    }
}
