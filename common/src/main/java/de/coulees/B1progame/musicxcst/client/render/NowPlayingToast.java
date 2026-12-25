package de.coulees.B1progame.musicxcst.client.render;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.ClientSettings;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.client.screen.Player;
import de.coulees.B1progame.musicxcst.client.screen.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * The now playing popup: a vanilla toast that behaves like Minecraft's music toast. It slides in when a
 * song starts, leaves after a few seconds and stays while the pause menu is open. How the popup looks is
 * drawn here for both styles, this one and the corner card of {@link NowPlayingHud}.
 */
public final class NowPlayingToast implements Toast {
    private static final Identifier CARD = Musicxcst.id("textures/gui/toast_card.png");
    private static final Identifier COMPACT = Musicxcst.id("textures/gui/toast_compact.png");
    private static final int CARD_WIDTH = 168;
    private static final int CARD_HEIGHT = 46;
    private static final int COMPACT_WIDTH = 160;
    private static final int COMPACT_HEIGHT = 26;
    /** As long as the music toast, plus the time the slide takes. */
    private static final long SHOWN_MILLIS = 5000;
    private static final long SLIDE_MILLIS = 600;
    private static final int INK = 0xFF1C0F09;
    private static final int BLACK = 0xFF000000;
    private static final int TAN = 0xFFA89186;
    private static final int ORANGE = 0xFFC37751;

    private static final NowPlayingToast TOAST = new NowPlayingToast();

    private final Player player = new Player();
    /** The song last heard; kept so that the toast still has something to show while it slides out. */
    private Playback.Now song;
    private boolean compact;
    /** A new song that has not been on screen yet. */
    private boolean due;
    private long shownSince;
    private Visibility wanted = Visibility.HIDE;

    private NowPlayingToast() {
    }

    /** Once every client tick. */
    public static void tick() {
        TOAST.follow();
    }

    private void follow() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            song = null;
            due = false;
            shownSince = 0;
            wanted = Visibility.HIDE;
            return;
        }
        ClientSettings.NowPlaying mode = ClientSettings.nowPlaying();
        Playback.Now heard = Playback.nearest(minecraft.player.position());
        if (heard != null) {
            if (song == null || !heard.name().equals(song.name()) || !heard.artHash().equals(song.artHash())
                    || heard.elapsedMillis() + 1000 < song.elapsedMillis()) {
                due = true;
            }
            song = heard;
        }
        if (heard == null || mode == ClientSettings.NowPlaying.OFF
                || ClientSettings.popupStyle() != ClientSettings.PopupStyle.TOAST) {
            due = false;
            shownSince = 0;
            wanted = Visibility.HIDE;
            return;
        }
        compact = mode == ClientSettings.NowPlaying.COMPACT;
        ToastManager toasts = minecraft.gui.toastManager();
        boolean fresh = due || shownSince > 0 && Util.getMillis() - shownSince
                < SLIDE_MILLIS + SHOWN_MILLIS * toasts.getNotificationDisplayTimeMultiplier();
        wanted = fresh || minecraft.gui.screen() instanceof PauseScreen ? Visibility.SHOW : Visibility.HIDE;
        if (wanted == Visibility.SHOW && toasts.getToast(NowPlayingToast.class, NO_TOKEN) == null) {
            toasts.addToast(this);
        }
    }

    @Override
    public Visibility getWantedVisibility() {
        return wanted;
    }

    @Override
    public void update(ToastManager toasts, long fullyVisibleFor) {
        // the time counts from when the toast is really there, also if it had to wait for a free slot
        if (due) {
            due = false;
            shownSince = Util.getMillis();
        }
    }

    @Override
    public int width() {
        return width(compact);
    }

    @Override
    public int height() {
        return height(compact);
    }

    static int width(boolean compact) {
        return compact ? COMPACT_WIDTH : CARD_WIDTH;
    }

    static int height(boolean compact) {
        return compact ? COMPACT_HEIGHT : CARD_HEIGHT;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, Font font, long fullyVisibleFor) {
        Minecraft minecraft = Minecraft.getInstance();
        float passed = player.frame();
        // an open menu keeps its place: the card must not lie on top of its title and buttons
        if (minecraft.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                || minecraft.gui.screen() instanceof de.coulees.B1progame.musicxcst.client.screen.SongPickerScreen
                || minecraft.gui.screen() instanceof de.coulees.B1progame.musicxcst.client.screen.AlbumScreen
                || minecraft.gui.screen() instanceof de.coulees.B1progame.musicxcst.client.screen.AlbumCustomiseScreen) {
            return;
        }
        // asked every frame, so that the time and the bar never lag behind a tick
        Playback.Now live = minecraft.player == null ? null : Playback.nearest(minecraft.player.position());
        Playback.Now now = live != null ? live : song;
        if (now == null) {
            return;
        }
        draw(g, font, player, now, compact, live != null && !minecraft.isPaused(), passed);
    }

    /** The popup with its upper left corner at 0, 0; {@code compact} is the slim one. */
    static void draw(GuiGraphicsExtractor g, Font font, Player player, Playback.Now now, boolean compact,
                     boolean turning, float passed) {
        double done = now.durationMillis() > 0 ? now.elapsedMillis() / (double) now.durationMillis() : 0;
        String time = Player.time(now.elapsedMillis())
                + (now.durationMillis() > 0 ? " / " + Player.time(now.durationMillis()) : "");
        boolean modern = Ui.modern();
        if (modern) {
            Ui.panel(g, 0, 0, width(compact), height(compact));
        } else {
            g.blit(RenderPipelines.GUI_TEXTURED, compact ? COMPACT : CARD, 0, 0, 0, 0, width(compact), height(compact),
                    width(compact), height(compact));
        }
        boolean bar = ClientSettings.popupBar();
        if (compact) {
            int timeWidth = font.width(time);
            int field = COMPACT_WIDTH - 37 - timeWidth;
            player.record(g, 13, 13, 9, now.artHash(), turning, passed);
            if (!modern) {
                field(g, 25, 5, field, 15);
            }
            Ui.label(g, font, now.name(), 29, 9, field - 7, modern ? Ui.text() : INK);
            g.text(font, time, COMPACT_WIDTH - 7 - timeWidth, 9, Ui.text(), false);
            if (bar) {
                progress(g, 25, 20, COMPACT_WIDTH - 31, 4, done, modern);
            }
            return;
        }
        player.record(g, 23, 23, 17, now.artHash(), turning, passed);
        Ui.label(g, font, now.name(), 50, 9, 107, modern ? Ui.text() : INK);
        g.text(font, time, 46, bar ? 23 : 28, Ui.text(), false);
        player.equalizer(g, 130, 21, 32, 11, now.bands(), passed);
        if (bar) {
            progress(g, 45, 34, 118, 7, done, modern);
        }
    }

    /** The drawn text field: tan, outlined in black, with a few orange strokes. */
    private static void field(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        g.fill(x, y, x + width, y + height, BLACK);
        g.fill(x + 2, y + 2, x + width - 2, y + height - 2, TAN);
        for (int at = x + 4; at < x + width - 7; at += 19) {
            g.fill(at, y + 2, at + 3, y + 3, ORANGE);
            g.fill(at + 9, y + height - 3, at + 12, y + height - 2, ORANGE);
        }
    }

    private static void progress(GuiGraphicsExtractor g, int x, int y, int width, int height, double done,
                                 boolean modern) {
        if (modern) {
            Ui.bar(g, x, y, width, height, done);
            return;
        }
        g.fill(x, y, x + width, y + height, BLACK);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF8B8B8B);
        int filled = (int) Math.round((width - 2) * Math.max(0, Math.min(1, done)));
        g.fill(x + 1, y + 1, x + 1 + filled, y + height - 1, 0xFF638A19);
        if (height > 4) {
            g.fill(x + 1, y + height - 2, x + 1 + filled, y + height - 1, 0xFF4C6912);
        }
    }
}
