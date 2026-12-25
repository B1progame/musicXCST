package de.coulees.B1progame.musicxcst.neoforge;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.ClientMusic;
import de.coulees.B1progame.musicxcst.client.render.NowPlayingHud;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import de.coulees.B1progame.musicxcst.client.render.CdWriterBlockRenderer;
import de.coulees.B1progame.musicxcst.client.render.NowPlayingRenderer;
import de.coulees.B1progame.musicxcst.client.screen.CdWriterScreen;
import de.coulees.B1progame.musicxcst.client.screen.SpeakerScreen;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import de.coulees.B1progame.musicxcst.client.screen.SettingsScreen;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Musicxcst.MOD_ID, dist = Dist.CLIENT)
public final class MusicxcstNeoForgeClient {
    public MusicxcstNeoForgeClient(IEventBus bus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new SettingsScreen(parent));
        bus.addListener(RegisterClientPayloadHandlersEvent.class, event -> Packets.TO_CLIENT.forEach(entry -> receive(event, entry)));
        bus.addListener(RegisterMenuScreensEvent.class, event -> {
            event.register(Content.CD_WRITER_MENU, CdWriterScreen::new);
            event.register(Content.SPEAKER_MENU, de.coulees.B1progame.musicxcst.client.screen.Screens::create);
        });
        bus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> {
            event.registerBlockEntityRenderer(Content.CD_WRITER_ENTITY, CdWriterBlockRenderer::new);
            for (var type : java.util.List.of(Content.SPEAKER_ENTITY, Content.SOUNDBAR_ENTITY, Content.SUBWOOFER_ENTITY, Content.TOWER_ENTITY)) {
                event.registerBlockEntityRenderer(type, context -> new de.coulees.B1progame.musicxcst.client.render.WrenchOverlayRenderer());
            }
            event.registerBlockEntityRenderer(Content.DJ_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.DjLightsRenderer());
            de.coulees.B1progame.musicxcst.client.screen.Screens.register("dj", de.coulees.B1progame.musicxcst.client.screen.DjScreen::new);
            event.registerBlockEntityRenderer(Content.VIDEO_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.TvRenderer());
            event.registerBlockEntityRenderer(Content.BIGTV_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.TvRenderer());
            event.registerBlockEntityRenderer(Content.PROJECTOR_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.TvRenderer());
            event.registerBlockEntityRenderer(BlockEntityTypes.JUKEBOX, context -> new NowPlayingRenderer());
        });
        bus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAboveAll(Musicxcst.id("now_playing"),
                (graphics, delta) -> NowPlayingHud.extract(graphics)));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ClientMusic.tick());
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> ClientMusic.disconnected());
    }

    private static <T extends CustomPacketPayload> void receive(RegisterClientPayloadHandlersEvent event, Packets.Entry<T> entry) {
        event.register(entry.type(), (payload, context) -> ClientMusic.receive(payload));
    }
}
