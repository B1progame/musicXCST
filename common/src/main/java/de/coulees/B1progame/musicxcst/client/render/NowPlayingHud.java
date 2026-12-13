package de.coulees.B1progame.musicxcst.client.render;

import de.coulees.B1progame.musicxcst.client.ClientSettings;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.client.screen.Player;
import de.coulees.B1progame.musicxcst.client.screen.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The small player in the corner while a jukebox is heard. Can be a card, one line, or off. */
public final class NowPlayingHud {
    private static final Player PLAYER = new Player();

    private NowPlayingHud() {
    }

    public static void extract(GuiGraphicsExtractor g) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientSettings.NowPlaying mode = ClientSettings.nowPlaying();
        float passed = PLAYER.frame();
        if (mode == ClientSettings.NowPlaying.OFF || minecraft.player == null || minecraft.gui.screen() != null
                || minecraft.gui.hud.isHidden()) {
            return;
        }
        Playback.Now now = Playback.nearest(minecraft.player.position());
        if (now == null) {
            return;
        }
        Font font = minecraft.font;
        double done = now.durationMillis() > 0 ? now.elapsedMillis() / (double) now.durationMillis() : 0;
        String time = Player.time(now.elapsedMillis())
                + (now.durationMillis() > 0 ? " / " + Player.time(now.durationMillis()) : "");
        if (mode == ClientSettings.NowPlaying.COMPACT) {
            int timeWidth = font.width(time);
            int name = Math.min(110, font.width(now.name()));
            int width = name + timeWidth + 20;
            Ui.panel(g, 4, 4, width, 19);
            Ui.label(g, font, now.name(), 10, 9, name, Ui.text());
            g.text(font, time, 4 + width - 6 - timeWidth, 9, Ui.faint(), false);
            Ui.bar(g, 10, 18, width - 12, 2, done);
            return;
        }
        Ui.panel(g, 4, 4, 164, 46);
        PLAYER.record(g, 26, 27, 17, now.artHash(), true, passed);
        Ui.label(g, font, now.name(), 49, 11, 112, Ui.text());
        g.text(font, time, 49, 23, Ui.faint(), false);
        PLAYER.equalizer(g, 137, 21, 24, 11, now.bands(), passed);
        Ui.bar(g, 49, 37, 112, 4, done);
    }
}
