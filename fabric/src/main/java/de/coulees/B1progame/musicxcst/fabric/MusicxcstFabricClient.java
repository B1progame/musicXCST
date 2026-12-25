package de.coulees.B1progame.musicxcst.fabric;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.ClientMusic;
import de.coulees.B1progame.musicxcst.client.render.NowPlayingHud;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import de.coulees.B1progame.musicxcst.client.render.CdWriterBlockRenderer;
import de.coulees.B1progame.musicxcst.client.render.NowPlayingRenderer;
import de.coulees.B1progame.musicxcst.client.screen.CdWriterScreen;
import de.coulees.B1progame.musicxcst.client.screen.SpeakerScreen;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.entity.BlockEntityTypes;

public final class MusicxcstFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Packets.TO_CLIENT.forEach(entry -> receive(entry));
        MenuScreens.register(Content.CD_WRITER_MENU, CdWriterScreen::new);
        MenuScreens.register(Content.SPEAKER_MENU, de.coulees.B1progame.musicxcst.client.screen.Screens::create);
        BlockEntityRenderers.register(Content.CD_WRITER_ENTITY, CdWriterBlockRenderer::new);
        for (var type : java.util.List.of(Content.SPEAKER_ENTITY, Content.SOUNDBAR_ENTITY, Content.SUBWOOFER_ENTITY, Content.TOWER_ENTITY)) {
            BlockEntityRenderers.register(type, context -> new de.coulees.B1progame.musicxcst.client.render.WrenchOverlayRenderer());
        }
        BlockEntityRenderers.register(Content.DJ_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.DjLightsRenderer());
        de.coulees.B1progame.musicxcst.client.screen.Screens.register("dj", de.coulees.B1progame.musicxcst.client.screen.DjScreen::new);
        BlockEntityRenderers.register(Content.VIDEO_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.TvRenderer());
        BlockEntityRenderers.register(Content.BIGTV_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.TvRenderer());
        BlockEntityRenderers.register(Content.PROJECTOR_ENTITY, context -> new de.coulees.B1progame.musicxcst.client.render.TvRenderer());
        BlockEntityRenderers.register(BlockEntityTypes.JUKEBOX, context -> new NowPlayingRenderer());
        HudElementRegistry.addLast(Musicxcst.id("now_playing"), (graphics, delta) -> NowPlayingHud.extract(graphics));
        ClientTickEvents.END_CLIENT_TICK.register(client -> ClientMusic.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ClientMusic::disconnected));
    }

    private static <T extends CustomPacketPayload> void receive(Packets.Entry<T> entry) {
        ClientPlayNetworking.registerGlobalReceiver(entry.type(), (payload, context) -> ClientMusic.receive(payload));
    }
}
