package de.coulees.B1progame.musicxcst.client.render;

import de.coulees.B1progame.musicxcst.client.ClientSettings;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.client.screen.Player;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The card that stays in the corner while a jukebox is heard, for those who prefer it to the toast. It
 * looks the same as {@link NowPlayingToast}.
 */
public final class NowPlayingHud {
    private static final Player PLAYER = new Player();

    private NowPlayingHud() {
    }

    public static void extract(GuiGraphicsExtractor g) {
        Minecraft minecraft = Minecraft.getInstance();
        SoundFinderHud.extract(g);
        ClientSettings.NowPlaying mode = ClientSettings.nowPlaying();
        float passed = PLAYER.frame();
        if (ClientSettings.popupStyle() != ClientSettings.PopupStyle.CARD || mode == ClientSettings.NowPlaying.OFF
                || minecraft.player == null || minecraft.gui.screen() != null || minecraft.gui.hud.isHidden()) {
            return;
        }
        Playback.Now now = Playback.nearest(minecraft.player.position());
        if (now == null) {
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(4, 4);
        NowPlayingToast.draw(g, minecraft.font, PLAYER, now, mode == ClientSettings.NowPlaying.COMPACT, true, passed);
        g.pose().popMatrix();
    }
}
