package de.coulees.B1progame.musicxcst.neoforge;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.Platform;
import de.coulees.B1progame.musicxcst.command.MusicCommands;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(Musicxcst.MOD_ID)
public final class MusicxcstNeoForge implements Platform {
    public MusicxcstNeoForge(IEventBus bus) {
        Musicxcst.init(this);
        bus.addListener(RegisterEvent.class, this::registerContent);
        bus.addListener(RegisterPayloadHandlersEvent.class, this::registerPayloads);
        bus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(Content.BLUEPRINT_CD);
                event.accept(Content.CD_WRITER_ITEM);
                event.accept(Content.SPEAKER_ITEM);
                event.accept(Content.SOUNDBAR_ITEM);
                event.accept(Content.PROJECTOR_ITEM);
            event.accept(Content.CINEMA_ITEM);
                event.accept(Content.WRENCH);
                event.accept(Content.DJ_ITEM);
                event.accept(Content.TOWER_ITEM);
                event.accept(Content.SOUND_FINDER);
                Content.ALBUMS.forEach(event::accept);
                event.accept(Content.REMOTE);
                event.accept(Content.VIDEO_ITEM);
                event.accept(Content.VIDEO_DARK_ITEM);
                event.accept(Content.BIGTV_ITEM);
                event.accept(Content.BIGTV_DARK_ITEM);
                event.accept(Content.SUBWOOFER_ITEM);
                event.accept(Content.SUBWOOFER_DARK_ITEM);
                event.accept(Content.SPEAKER_DARK_ITEM);
                event.accept(Content.SOUNDBAR_DARK_ITEM);
                event.accept(Content.PROJECTOR_DARK_ITEM);
            }
        });
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> MusicCommands.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> Musicxcst.SERVER.started(event.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> Musicxcst.SERVER.stopping());
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> Musicxcst.SERVER.tick());
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                Musicxcst.SERVER.disconnected(player);
            }
        });
    }

    private void registerContent(RegisterEvent event) {
        var registry = event.getRegistryKey();
        if (registry == Registries.SOUND_EVENT) {
            Content.sounds(this);
        } else if (registry == Registries.BLOCK) {
            Content.blocks(this);
        } else if (registry == Registries.ITEM) {
            Content.items(this);
        } else if (registry == Registries.BLOCK_ENTITY_TYPE) {
            Content.blockEntities(this);
        } else if (registry == Registries.MENU) {
            Content.menus(this);
        }
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        // Optional: players without the mod can still join.
        PayloadRegistrar registrar = event.registrar("1").optional();
        for (Packets.Entry<?> entry : Packets.TO_CLIENT) {
            boolean both = Packets.TO_SERVER.stream().anyMatch(other -> other.type() == entry.type());
            if (both) {
                bidirectional(registrar, entry);
            } else {
                toClient(registrar, entry);
            }
        }
        for (Packets.Entry<?> entry : Packets.TO_SERVER) {
            if (Packets.TO_CLIENT.stream().noneMatch(other -> other.type() == entry.type())) {
                toServer(registrar, entry);
            }
        }
    }

    private static <T extends CustomPacketPayload> void toClient(PayloadRegistrar registrar, Packets.Entry<T> entry) {
        registrar.playToClient(entry.type(), entry.codec());
    }

    private static <T extends CustomPacketPayload> void toServer(PayloadRegistrar registrar, Packets.Entry<T> entry) {
        registrar.playToServer(entry.type(), entry.codec(), MusicxcstNeoForge::onServer);
    }

    private static <T extends CustomPacketPayload> void bidirectional(PayloadRegistrar registrar, Packets.Entry<T> entry) {
        registrar.playBidirectional(entry.type(), entry.codec(), MusicxcstNeoForge::onServer);
    }

    private static <T extends CustomPacketPayload> void onServer(T payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            Musicxcst.SERVER.receive(player, payload);
        }
    }

    @Override
    public <T> T register(Registry<? super T> registry, Identifier id, T value) {
        Registry.register(registry, id, value);
        return value;
    }

    @Override
    public <T extends BlockEntity> BlockEntityType<T> blockEntityType(BlockEntityFactory<T> factory, Block... blocks) {
        return new BlockEntityType<>(factory::create, java.util.Set.of(blocks));
    }

    @Override
    public <T extends AbstractContainerMenu> MenuType<T> menuType(PositionMenuFactory<T> factory) {
        return IMenuTypeExtension.create((id, inventory, buffer) -> factory.create(id, inventory, buffer.readBlockPos()));
    }

    @Override
    public void openMenu(ServerPlayer player, Component title, BlockPos pos, ServerMenuFactory factory) {
        player.openMenu(new SimpleMenuProvider((id, inventory, menuPlayer) -> factory.create(id, inventory), title),
                buffer -> buffer.writeBlockPos(pos));
    }

    @Override
    public void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
