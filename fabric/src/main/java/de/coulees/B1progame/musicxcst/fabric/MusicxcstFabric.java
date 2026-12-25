package de.coulees.B1progame.musicxcst.fabric;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.Platform;
import de.coulees.B1progame.musicxcst.command.MusicCommands;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class MusicxcstFabric implements ModInitializer, Platform {
    @Override
    public void onInitialize() {
        Musicxcst.init(this);
        Content.sounds(this);
        Content.blocks(this);
        Content.items(this);
        Content.blockEntities(this);
        Content.menus(this);
        Packets.TO_SERVER.forEach(entry -> toServer(entry));
        Packets.TO_CLIENT.forEach(entry -> toClient(entry));

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(Content.BLUEPRINT_CD);
            entries.accept(Content.CD_WRITER_ITEM);
            entries.accept(Content.SPEAKER_ITEM);
            entries.accept(Content.SOUNDBAR_ITEM);
            entries.accept(Content.PROJECTOR_ITEM);
            entries.accept(Content.CINEMA_ITEM);
            entries.accept(Content.WRENCH);
            entries.accept(Content.DJ_ITEM);
            entries.accept(Content.TOWER_ITEM);
            entries.accept(Content.SOUND_FINDER);
            Content.ALBUMS.forEach(entries::accept);
            entries.accept(Content.REMOTE);
            entries.accept(Content.VIDEO_ITEM);
            entries.accept(Content.VIDEO_DARK_ITEM);
            entries.accept(Content.BIGTV_ITEM);
            entries.accept(Content.BIGTV_DARK_ITEM);
            entries.accept(Content.SUBWOOFER_ITEM);
            entries.accept(Content.SUBWOOFER_DARK_ITEM);
            entries.accept(Content.SPEAKER_DARK_ITEM);
            entries.accept(Content.SOUNDBAR_DARK_ITEM);
            entries.accept(Content.PROJECTOR_DARK_ITEM);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> MusicCommands.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(Musicxcst.SERVER::started);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> Musicxcst.SERVER.stopping());
        ServerTickEvents.END_SERVER_TICK.register(server -> Musicxcst.SERVER.tick());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Musicxcst.SERVER.disconnected(handler.player));
    }

    private static <T extends CustomPacketPayload> void toServer(Packets.Entry<T> entry) {
        PayloadTypeRegistry.serverboundPlay().register(entry.type(), entry.codec());
        ServerPlayNetworking.registerGlobalReceiver(entry.type(),
                (payload, context) -> Musicxcst.SERVER.receive(context.player(), payload));
    }

    private static <T extends CustomPacketPayload> void toClient(Packets.Entry<T> entry) {
        PayloadTypeRegistry.clientboundPlay().register(entry.type(), entry.codec());
    }

    @Override
    public <T> T register(Registry<? super T> registry, Identifier id, T value) {
        return Registry.register(registry, id, value);
    }

    @Override
    public <T extends BlockEntity> BlockEntityType<T> blockEntityType(BlockEntityFactory<T> factory, Block... blocks) {
        return FabricBlockEntityTypeBuilder.create(factory::create, blocks).build();
    }

    @Override
    public <T extends AbstractContainerMenu> MenuType<T> menuType(PositionMenuFactory<T> factory) {
        return new ExtendedMenuType<>(factory::create, BlockPos.STREAM_CODEC.cast());
    }

    @Override
    public void openMenu(ServerPlayer player, Component title, BlockPos pos, ServerMenuFactory factory) {
        player.openMenu(new ExtendedMenuProvider<BlockPos>() {
            @Override
            public BlockPos getScreenOpeningData(ServerPlayer serverPlayer) {
                return pos;
            }

            @Override
            public Component getDisplayName() {
                return title;
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player menuPlayer) {
                return factory.create(containerId, inventory);
            }
        });
    }

    @Override
    public void send(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}
