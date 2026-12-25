package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.ClientMusic;
import de.coulees.B1progame.musicxcst.client.ClientSettings;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/** The player: a turning record, the song's position and equalizer as they sound, volume and looping. */
public final class JukeboxScreen extends Screen {
    private static final int WIDTH = 264;
    private static final int HEIGHT = 158;

    /** The drawn screen is the player's own texture. */
    private static final Identifier DRAWN = Musicxcst.id("textures/gui/jukebox_gui.png");
    private static final int DRAWN_WIDTH = 220;
    private static final int DRAWN_HEIGHT = 119;

    private final Player player = new Player();
    private final BlockPos pos;
    private boolean looping;
    private int volume;
    private boolean unsent;
    private long changedAt;
    private int ticks;
    private float arm;

    public JukeboxScreen(BlockPos pos, boolean looping, int volume) {
        super(Component.translatable("screen.musicxcst.jukebox.title"));
        this.pos = pos;
        this.looping = looping;
        this.volume = Math.max(0, Math.min(100, volume));
    }

    private int left() {
        return (width - (Ui.modern() ? WIDTH : DRAWN_WIDTH)) / 2;
    }

    private int top() {
        return (height - (Ui.modern() ? HEIGHT : DRAWN_HEIGHT)) / 2;
    }

    @Override
    protected void init() {
        int left = left();
        int top = top();
        boolean modern = Ui.modern();
        addRenderableWidget(new Ui.Button(left + (modern ? 110 : 56), top + (modern ? 6 : -17), 90, 14, overlayLabel(), button -> {
            ClientSettings.cycleNowPlaying();
            button.setMessage(overlayLabel());
        }).tip(Component.translatable("screen.musicxcst.overlay.tip")));
        addRenderableWidget(new Ui.Button(left + (modern ? 204 : 150), top + (modern ? 6 : -17), 52, 14, styleLabel(), button -> {
            ClientSettings.toggleStyle();
            rebuildWidgets();
        }).tip(Component.translatable("screen.musicxcst.style.tip")));
        addRenderableWidget(new Ui.Slider(left + (modern ? 8 : 59), top + (modern ? 113 : 101), modern ? 248 : 102,
                modern ? 16 : 12, volume / 100.0,
                value -> Component.translatable("screen.musicxcst.jukebox.volume", value), value -> {
                    volume = (int) Math.round(value * 100);
                    changed();
                }));
        Ui.Button loop = new Ui.Button(left + (modern ? 8 : 9), top + (modern ? 134 : 84), modern ? 122 : 50,
                modern ? 16 : 15, loopLabel(), button -> {
            looping = !looping;
            button.setMessage(loopLabel());
            changed();
        });
        Ui.Button done = new Ui.Button(left + (modern ? 134 : 161), top + (modern ? 134 : 84), modern ? 122 : 50,
                modern ? 16 : 15, CommonComponents.GUI_DONE, button -> onClose()).primary();
        // the drawing already shows these two as green buttons
        if (modern) {
            addRenderableWidget(new Ui.Button(left + 108 + 54, top + 38, 20, 12, Component.literal("-10"), button -> skip(-10)));
            addRenderableWidget(new Ui.Button(left + 108 + 74, top + 38, 20, 12, Component.literal("+10"), button -> skip(10)));
        }
        addRenderableWidget(modern ? loop : loop.bare());
        addRenderableWidget(modern ? done : done.bare());
    }

    static Component styleLabel() {
        return Component.translatable(Ui.modern() ? "screen.musicxcst.style.modern" : "screen.musicxcst.style.classic");
    }

    private Component overlayLabel() {
        return Component.translatable("screen.musicxcst.overlay."
                + ClientSettings.nowPlaying().name().toLowerCase(Locale.ROOT));
    }

    private Component loopLabel() {
        if (!Ui.modern()) {
            // the drawn button is small
            return Component.translatable("screen.musicxcst.jukebox.loop_" + (looping ? "on" : "off"));
        }
        return Component.translatable("screen.musicxcst.jukebox.loop",
                looping ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    /** Where the progress bar is on screen: x, y, width. */
    private int[] barSpot() {
        return Ui.modern() ? new int[] {left() + 108, top() + 53, 148} : new int[] {left() + 64, top() + 84, 92};
    }

    private void skip(int seconds) {
        Playback.Now now = Playback.now(pos);
        if (now != null) {
            seekTo(now.elapsedMillis() / 1000 + seconds);
        }
    }

    private void seekTo(long seconds) {
        Playback.Now now = Playback.now(pos);
        if (now != null && now.durationMillis() > 0) {
            ClientMusic.send(new Packets.JukeboxSeek(pos, (int) Math.max(0, seconds)));
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        Playback.Now now = Playback.now(pos);
        int[] bar = barSpot();
        if (now != null && now.durationMillis() > 0 && event.x() >= bar[0] && event.x() < bar[0] + bar[2]
                && event.y() >= bar[1] - 3 && event.y() < bar[1] + 8) {
            aim = barTime(now, event.x());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Where the mouse holds the progress bar, in milliseconds; -1 while it does not. */
    private long aim = -1;

    private long barTime(Playback.Now now, double x) {
        int[] bar = barSpot();
        return (long) (Math.max(0, Math.min(1, (x - bar[0]) / bar[2])) * now.durationMillis());
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
        Playback.Now now = Playback.now(pos);
        if (aim >= 0 && now != null) {
            aim = barTime(now, event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (aim >= 0) {
            seekTo(aim / 1000);
            aim = -1;
            return true;
        }
        return super.mouseReleased(event);
    }

    /** Heard at once here; the server is told at most ten times a second. */
    private void changed() {
        unsent = true;
        changedAt = System.currentTimeMillis();
        Playback.update(pos, looping, volume);
    }

    /** True while this player's own change is on its way, so that an older echo must not undo it. */
    public boolean editing(BlockPos other) {
        return pos.equals(other) && System.currentTimeMillis() - changedAt < 600;
    }

    @Override
    public void tick() {
        if (++ticks % 2 == 0) {
            sendChanges();
        }
    }

    private void sendChanges() {
        if (unsent) {
            unsent = false;
            ClientMusic.send(new Packets.JukeboxSettings(pos, looping, volume));
        }
    }

    @Override
    public void removed() {
        sendChanges();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int left = left();
        int top = top();
        float passed = player.frame();
        Playback.Now now = Playback.now(pos);
        if (!Ui.modern()) {
            drawn(g, left, top, now, passed);
            return;
        }
        Ui.panel(g, left, top, WIDTH, HEIGHT);
        g.text(font, title, left + 10, top + 9, Ui.text(), false);

        Ui.well(g, left + 8, top + 24, 92, 84);
        player.record(g, left + 50, top + 66, 39, now == null ? "" : now.artHash(), now != null, passed);
        // the tone arm swings onto the record while it plays
        arm += ((now != null ? 0.55F : 0.0F) - arm) * Math.min(1, passed * 6);
        g.pose().pushMatrix();
        g.pose().translate(left + 92, top + 30);
        g.pose().rotate(arm);
        g.fill(-1, 0, 1, 34, 0xFFC9C9D0);
        g.fill(-2, 34, 2, 41, Ui.ACCENT);
        g.pose().popMatrix();
        Ui.round(g, left + 88, top + 26, 8, 8, 4, 0xFF8A8A92);

        int x = left + 108;
        if (now == null) {
            g.text(font, Component.translatable("screen.musicxcst.jukebox.empty"), x, top + 30, Ui.text(), false);
            g.textWithWordWrap(font, Component.translatable("screen.musicxcst.jukebox.hint"), x, top + 44, 148, Ui.faint(), false);
            player.equalizer(g, x, top + 76, 148, 30, null, passed);
            return;
        }
        Ui.label(g, font, now.name(), x, top + 28, 148, Ui.text());
        String length = now.durationMillis() > 0 ? Player.time(now.durationMillis()) : "-:--";
        g.text(font, Player.time(now.elapsedMillis()), x, top + 42, Ui.faint(), false);
        g.text(font, length, x + 148 - font.width(length), top + 42, Ui.faint(), false);
        double done = now.durationMillis() > 0 ? Math.min(1, (aim >= 0 ? aim : now.elapsedMillis()) / (double) now.durationMillis()) : 0;
        Ui.bar(g, x, top + 53, 148, 5, done);
        if (now.durationMillis() > 0) {
            Ui.round(g, x + (int) Math.round(done * 144), top + 50, 4, 11, 2, aim >= 0 ? 0xFFFFFFFF : Ui.ACCENT);
        }
        player.equalizer(g, x, top + 64, 148, 42, now.bands(), passed);
    }

    /** The drawn jukebox: the song under the record, its position between the buttons, levels at the sides. */
    private void drawn(GuiGraphicsExtractor g, int left, int top, Playback.Now now, float passed) {
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN, left, top, 0, 0, DRAWN_WIDTH, DRAWN_HEIGHT, 256, 256);
        float[] bands = now == null ? null : now.bands();
        player.equalizer(g, left + 5, top + 16, 24, 46, bands, passed);
        player.equalizer(g, left + 192, top + 16, 24, 46, bands, 0);
        if (now == null) {
            centered(g, Component.translatable("screen.musicxcst.jukebox.empty").getString(), left, top + 72, Ui.text());
            return;
        }
        String name = font.width(now.name()) > 200 ? font.plainSubstrByWidth(now.name(), 192) + "…" : now.name();
        centered(g, name, left, top + 71, Ui.text());
        Ui.bar(g, left + 64, top + 84, 92, 5, now.durationMillis() > 0 ? now.elapsedMillis() / (double) now.durationMillis() : 0);
        centered(g, Player.time(now.elapsedMillis())
                + (now.durationMillis() > 0 ? " / " + Player.time(now.durationMillis()) : ""), left, top + 91, Ui.faint());
    }

    private void centered(GuiGraphicsExtractor g, String value, int left, int y, int color) {
        g.text(font, value, left + (DRAWN_WIDTH - font.width(value)) / 2, y, color, true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
