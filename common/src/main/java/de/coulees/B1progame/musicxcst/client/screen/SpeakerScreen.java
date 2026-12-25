package de.coulees.B1progame.musicxcst.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.ClientSettings;
import de.coulees.B1progame.musicxcst.client.DiscArt;
import de.coulees.B1progame.musicxcst.api.Extensions;
import de.coulees.B1progame.musicxcst.init.Content;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.menu.SpeakerMenu;
import de.coulees.B1progame.musicxcst.mixin.client.SlotAccessor;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.client.Films;
import de.coulees.B1progame.musicxcst.data.ScreenData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The speaker's window: what plays now as a turning record, nine slots that take discs, play controls,
 * volume and range, over the player's own inventory.
 */
public final class SpeakerScreen extends AbstractContainerScreen<SpeakerMenu> {
    private static final int WIDTH = 200;
    private static final int HEIGHT = 248;
    private static final Identifier DRAWN = Musicxcst.id("textures/gui/speaker.png");

    private final Player player = new Player();
    private Ui.Button power;
    private Ui.Button rangeButton;
    private final Ui.Button[] lamps = new Ui.Button[SpeakerData.MAX_DISCS];
    /** The slider's value, and what the server was last told; -1 until the server's value arrived. */
    private int volume = -1;
    private int sentVolume = -1;
    private int quiet;
    private int shownRange;
    private boolean shownOn;
    private float pulse;
    private final Player second = new Player();
    private net.minecraft.world.level.block.state.BlockState device;
    /** Where the mouse holds the progress bar, in milliseconds; -1 while it does not. */
    private long aim = -1;
    private int strength = -1;
    private int sentStrength = -1;

    private boolean onBar(double x, double y) {
        return x >= leftPos + 74 && x <= leftPos + 182 && y >= topPos + 72 && y < topPos + 82;
    }

    private long barTime(Playback.Now now, double x) {
        return (long) (Math.max(0, Math.min(1, (x - leftPos - 76) / 104.0)) * now.durationMillis());
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        Playback.Now now = now();
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && now != null && now.durationMillis() > 0 && onBar(event.x(), event.y())) {
            aim = barTime(now, event.x());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
        Playback.Now now = now();
        if (aim >= 0 && now != null) {
            aim = barTime(now, event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (aim >= 0) {
            press(SpeakerMenu.SEEK + (int) (aim / 1000));
            aim = -1;
            return true;
        }
        return super.mouseReleased(event);
    }

    public SpeakerScreen(SpeakerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, width(menu), HEIGHT);
    }

    private static final int SIDE = 148;

    private static boolean screenBlock(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(Content.BIGTV) || state.is(Content.VIDEO) || Content.isProjector(state);
    }

    /** The screens get a second panel to the right, with the picture and its settings. */
    private static int width(SpeakerMenu menu) {
        var level = Minecraft.getInstance().level;
        return !menu.held() && level != null && screenBlock(level.getBlockState(menu.pos())) ? WIDTH + SIDE : WIDTH;
    }

    private boolean side() {
        return device != null && screenBlock(device);
    }

    private ItemStack deviceItem() {
        return minecraft.level != null && !menu.held() && minecraft.level.getBlockEntity(menu.pos()) instanceof SpeakerBlockEntity block
                ? block.item() : ItemStack.EMPTY;
    }

    private Ui.Button fitButton;
    private Ui.Button mirrorButton;

    private void sideWidgets(int left, int top) {
        int x = left + WIDTH + 6;
        int[] rows = {98, 134, 152, 170, 188, 206};
        int[][] pairs = {{ScreenData.DARKER, ScreenData.BRIGHTER}, {ScreenData.SMALLER, ScreenData.BIGGER},
                {ScreenData.CLOSER, ScreenData.FARTHER}, {ScreenData.LOWER, ScreenData.HIGHER},
                {ScreenData.LEFT, ScreenData.RIGHT}, {ScreenData.LEAN_BACK, ScreenData.LEAN}};
        for (int i = 0; i < (projector() ? 6 : 1); i++) {
            int[] pair = pairs[i];
            addRenderableWidget(new Ui.Button(x + 98, top + rows[i], 16, 14, Component.literal("-"),
                    button -> press(SpeakerMenu.SCREEN + pair[0])));
            addRenderableWidget(new Ui.Button(x + 118, top + rows[i], 16, 14, Component.literal("+"),
                    button -> press(SpeakerMenu.SCREEN + pair[1])));
        }
        fitButton = addRenderableWidget(new Ui.Button(x + 8, top + 116, 126, 14, Component.empty(),
                button -> press(SpeakerMenu.SCREEN + ScreenData.SHAPE))
                .tip(Component.translatable("screen.musicxcst.tv.fit.tip")));
        if (projector()) {
            mirrorButton = addRenderableWidget(new Ui.Button(x + 8, top + 226, 126, 14, Component.empty(),
                    button -> press(SpeakerMenu.SCREEN + ScreenData.MIRROR))
                    .tip(Component.translatable("screen.musicxcst.tv.mirror.tip")));
        }
    }

    private static Component percent(String key, int value) {
        return Component.translatable(key, value);
    }

    private void sidePanel(GuiGraphicsExtractor g, int left, int top) {
        ItemStack item = deviceItem();
        boolean projector = projector();
        int x = left + WIDTH + 6;
        Ui.panel(g, x, top, SIDE - 6, projector ? 246 : 140);
        g.text(font, Component.translatable("screen.musicxcst.tv.picture"), x + 8, top + 8, Ui.text(), true);
        Ui.round(g, x + 6, top + 20, 130, 75, 4, 0xFF0E1015);
        DiscData disc = DiscData.fromStack(menu.disc(menu.track()));
        float shade = ScreenData.bright(item) / 100F;
        int tint = 0xFF000000 | Math.round(255 * shade) << 16 | Math.round(255 * shade) << 8 | Math.round(255 * shade);
        if (Films.hasPicture() && menu.pos().equals(Films.showingAt())) {
            g.blit(RenderPipelines.GUI_TEXTURED, Films.SCREEN, x + 8, top + 22, 0, 0, 126, 71, Films.WIDTH, Films.HEIGHT, Films.WIDTH, Films.HEIGHT, tint);
        } else if (disc != null && DiscArt.square(disc.artHash()) != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, DiscArt.square(disc.artHash()), x + 8, top + 22, 0, 56, 126, 71, 256, 144, 256, 256, tint);
        }
        g.text(font, percent("screen.musicxcst.tv.bright", ScreenData.bright(item)), x + 8, top + 101, Ui.text(), false);
        Component fit = Component.translatable("screen.musicxcst.tv.fit." + ScreenData.fit(item));
        if (fitButton != null) {
            fitButton.setMessage(Component.translatable("screen.musicxcst.tv.fit", fit));
        }
        if (projector) {
            g.text(font, percent("screen.musicxcst.tv.size", ScreenData.size(item)), x + 8, top + 137, Ui.text(), false);
            g.text(font, percent("screen.musicxcst.tv.throw", ScreenData.distance(item)), x + 8, top + 155, Ui.text(), false);
            g.text(font, percent("screen.musicxcst.tv.lift", ScreenData.lift(item) * 50), x + 8, top + 173, Ui.text(), false);
            g.text(font, percent("screen.musicxcst.tv.shift", ScreenData.shift(item) * 50), x + 8, top + 191, Ui.text(), false);
            g.text(font, percent("screen.musicxcst.tv.tilt", ScreenData.tilt(item)), x + 8, top + 209, Ui.text(), false);
            if (mirrorButton != null) {
                mirrorButton.setMessage(Component.translatable("screen.musicxcst.tv.mirror",
                        Component.translatable(ScreenData.mirror(item) ? "options.on" : "options.off")));
            }
        }
    }

    private boolean shownLoop;

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void init() {
        super.init();
        int left = leftPos;
        int top = topPos;
        device = menu.held() || minecraft.level == null ? null : minecraft.level.getBlockState(menu.pos());
        fitButton = null;
        mirrorButton = null;
        shownOn = menu.on();
        shownRange = menu.range();

        addRenderableWidget(new Ui.Button(left + WIDTH - 66, top + 4, 58, 14, JukeboxScreen.styleLabel(), button -> {
            ClientSettings.toggleStyle();
            rebuildWidgets();
        }).tip(Component.translatable("screen.musicxcst.style.tip")));

        for (int i = 0; i < SpeakerData.MAX_DISCS; i++) {
            int slot = i;
            lamps[i] = addRenderableWidget(new Ui.Button(left + 20 + i * 18, top + 124, 16, 7, CommonComponents.EMPTY,
                    button -> press(SpeakerMenu.SELECT + slot))
                    .icon((g, x, y) -> g.fill(x - 5, y - 1, x + 5, y + 1, menu.track() == slot ? 0xFF8CF27A : 0x80000000))
                    .tip(Component.translatable("screen.musicxcst.speaker.play")));
        }

        if (side()) {
            sideWidgets(left, top);
        }
        boolean looping = de.coulees.B1progame.musicxcst.data.DeviceData.loopSong(deviceItem());
        shownLoop = looping;
        Ui.Button loop = addRenderableWidget(new Ui.Button(left + 10, top + 82, 36, 11, Component.translatable("screen.musicxcst.speaker.loop"),
                button -> press(SpeakerMenu.LOOP)).tip(Component.translatable("screen.musicxcst.speaker.loop.tip")));
        if (looping) {
            loop.primary();
        }
        addRenderableWidget(new Ui.Button(left + 76 + 34, top + 82, 20, 11, Component.literal("-10"), button -> skip(-10)));
        addRenderableWidget(new Ui.Button(left + 76 + 56, top + 82, 20, 11, Component.literal("+10"), button -> skip(10)));
        addRenderableWidget(new Ui.Button(left + 76 + 80, top + 82, 34, 11, Component.translatable("screen.musicxcst.speaker.party"),
                button -> press(SpeakerMenu.PARTY)).tip(Component.translatable("screen.musicxcst.speaker.party.tip")));
        addRenderableWidget(new Ui.Button(left + 10, top + 135, 18, 16,
                Component.translatable("screen.musicxcst.speaker.previous"), button -> press(SpeakerMenu.PREVIOUS))
                .icon(Ui.PREVIOUS).tip(Component.translatable("screen.musicxcst.speaker.previous")));
        Component powerName = Component.translatable(shownOn ? "screen.musicxcst.speaker.stop" : "screen.musicxcst.speaker.play");
        power = addRenderableWidget(new Ui.Button(left + 30, top + 135, 22, 16, powerName, button -> press(SpeakerMenu.POWER))
                .icon(shownOn ? Ui.PAUSE : Ui.PLAY).tip(powerName));
        if (shownOn) {
            power.primary();
        }
        addRenderableWidget(new Ui.Button(left + 54, top + 135, 18, 16,
                Component.translatable("screen.musicxcst.speaker.next"), button -> press(SpeakerMenu.NEXT))
                .icon(Ui.NEXT).tip(Component.translatable("screen.musicxcst.speaker.next")));

        addRenderableWidget(new Ui.Slider(left + 76, top + 135, 56, 16, Math.max(0, volume) / 100.0,
                value -> Component.literal(value + "%"),
                value -> volume = (int) Math.round(value * 100)));
        if (is(Content.SUBWOOFER)) {
            strength = sentStrength = de.coulees.B1progame.musicxcst.data.DeviceData.knob(deviceItem(),
                    de.coulees.B1progame.musicxcst.data.DeviceData.BASS, 50);
            addRenderableWidget(new Ui.Slider(left + 76, top + 58, 114, 14, (strength >= 50 ? 100 + 6 * (strength - 50) : 2 * strength) / 400.0,
                    value -> Component.translatable("screen.musicxcst.speaker.strength", value * 4),
                    value -> {
                        double percent = value * 400;
                        strength = (int) Math.round(percent >= 100 ? 50 + (percent - 100) / 6 : percent / 2);
                    }));
        }
        rangeButton = addRenderableWidget(new Ui.Button(left + 135, top + 135, 55, 16,
                Component.translatable("screen.musicxcst.speaker.range", shownRange), button -> press(SpeakerMenu.RANGE))
                .tip(Component.translatable("screen.musicxcst.speaker.range.tip")));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (de.coulees.B1progame.musicxcst.data.DeviceData.loopSong(deviceItem()) != shownLoop) {
            rebuildWidgets();
            return;
        }
        if (strength >= 0 && strength != sentStrength) {
            sentStrength = strength;
            press(SpeakerMenu.KNOB + de.coulees.B1progame.musicxcst.data.DeviceData.BASS * 101 + strength);
        }
        if (volume != sentVolume && sentVolume >= 0) {
            // at most ten messages a second while the slider is dragged
            if (++quiet >= 2) {
                sendVolume();
            }
        } else if (menu.range() > 0 && menu.volume() != volume && ++quiet >= 10) {
            // the server's value: on opening, or changed by someone else
            volume = sentVolume = menu.volume();
            quiet = 0;
            rebuildWidgets();
        }
        if (volume < 0 && menu.range() > 0) {
            volume = sentVolume = menu.volume();
            rebuildWidgets();
        }
        if (menu.on() != shownOn || menu.range() != shownRange) {
            rebuildWidgets();
        }
    }

    private Playback.Now now() {
        return menu.held() ? Playback.carried(menu.entity()) : Playback.now(menu.pos());
    }

    private void skip(int seconds) {
        Playback.Now now = now();
        if (now != null) {
            press(SpeakerMenu.SEEK + (int) Math.max(0, now.elapsedMillis() / 1000 + seconds));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int x = leftPos + 76;
        if (scrollY != 0 && now() != null && mouseX >= x - 4 && mouseX < x + 108 && mouseY >= topPos + 48 && mouseY < topPos + 90) {
            skip(scrollY > 0 ? 5 : -5);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void sendVolume() {
        if (volume >= 0 && volume != sentVolume) {
            sentVolume = volume;
            quiet = 0;
            press(SpeakerMenu.VOLUME + volume);
        }
    }

    @Override
    public void removed() {
        sendVolume();
        super.removed();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int left = leftPos;
        int top = topPos;
        if (Ui.modern()) {
            Ui.panel(g, left, top, WIDTH, HEIGHT);
            Ui.round(g, left + 9, top + 20, WIDTH - 18, 74, 5, 0xFF120C09);
            for (var slot : menu.slots) {
                Ui.slot(g, left + slot.x, top + slot.y);
            }
        } else {
            g.blit(RenderPipelines.GUI_TEXTURED, DRAWN, left, top, 0, 0, WIDTH, HEIGHT, 256, 256);
        }
        screen(g, left, top);
        if (side()) {
            sidePanel(g, left, top);
        }
        // the slot that is on
        if (!menu.disc(menu.track()).isEmpty()) {
            int x = left + 19 + menu.track() * 18;
            int y = top + 103;
            g.fill(x, y, x + 18, y + 1, Ui.ACCENT);
            g.fill(x, y + 17, x + 18, y + 18, Ui.ACCENT);
            g.fill(x, y, x + 1, y + 18, Ui.ACCENT);
            g.fill(x + 17, y, x + 18, y + 18, Ui.ACCENT);
        }
        for (int i = 0; i < lamps.length; i++) {
            lamps[i].visible = !menu.disc(i).isEmpty();
        }
    }

    private boolean projector() {
        return device != null && Content.isProjector(device);
    }

    private boolean is(net.minecraft.world.level.block.Block block) {
        return device != null && device.is(block);
    }

    /** The left half of the display is drawn by what the device is: a record, a bar, a cone or a screen. */
    private void drawDevice(GuiGraphicsExtractor g, int left, int top, DiscData disc, boolean playing, Playback.Now now, float passed) {
        String art = disc == null ? "" : disc.artHash();
        int cx = left + 42;
        int cy = top + 57;
        if ("dj".equals(Extensions.kind(device))) {
            dj(g, left, top, disc, playing, now, passed);
        } else if (is(Content.SOUNDBAR)) {
            Ui.round(g, left + 8, cy - 11, 68, 22, 6, 0xFF2B3039);
            Ui.round(g, left + 10, cy - 9, 64, 18, 5, 0xFF161920);
            for (int i = 0; i < 16; i++) {
                g.fill(left + 13 + i * 4, cy - 7, left + 15 + i * 4, cy - 5, 0xFF2B3039);
                g.fill(left + 13 + i * 4, cy + 5, left + 15 + i * 4, cy + 7, 0xFF2B3039);
            }
            player.equalizer(g, left + 14, cy - 4, 56, 8, playing ? now.bands() : null, passed);
            g.fill(left + 38, cy + 11, left + 46, cy + 12, playing ? Ui.ACCENT : 0xFF555B66);
        } else if (is(Content.SUBWOOFER)) {
            float bass = playing && now.bands() != null ? now.bands()[0] : 0;
            pulse = Math.max(bass, pulse - passed * 3F);
            Ui.round(g, cx - 28, cy - 28, 56, 56, 8, 0xFF2B3039);
            Ui.round(g, cx - 25, cy - 25, 50, 50, 25, 0xFF101216);
            int ring = 20 + Math.round(pulse * 3);
            Ui.round(g, cx - ring, cy - ring, ring * 2, ring * 2, ring, 0xFF2D3138);
            int cone = 13 + Math.round(pulse * 4);
            Ui.round(g, cx - cone, cy - cone, cone * 2, cone * 2, cone, 0xFF3A3F48);
            int cap = 5 + Math.round(pulse * 2);
            Ui.round(g, cx - cap, cy - cap, cap * 2, cap * 2, cap, pulse > 0.4F ? Ui.ACCENT : 0xFF555B66);
        } else if (device != null && (is(Content.BIGTV) || is(Content.VIDEO) || projector())) {
            screenDevice(g, left, top, art, playing);
        } else {
            player.record(g, cx, cy, 27, art, playing, passed);
        }
    }

    /** Two decks: the one that plays now, and the next disc on the playlist, which waits and takes over. */
    private void dj(GuiGraphicsExtractor g, int left, int top, DiscData disc, boolean playing, Playback.Now now, float passed) {
        int cy = top + 57;
        int track = menu.track();
        int next = -1;
        for (int i = 1; i < SpeakerData.MAX_DISCS && next < 0; i++) {
            int slot = (track + i) % SpeakerData.MAX_DISCS;
            if (!menu.disc(slot).isEmpty()) {
                next = slot;
            }
        }
        DiscData waiting = next < 0 || next == track ? null : DiscData.fromStack(menu.disc(next));
        Ui.round(g, left + 6, cy - 26, 72, 54, 6, 0xFF2B3039);
        Ui.round(g, left + 8, cy - 24, 68, 50, 5, 0xFF14161C);
        player.equalizer(g, left + 12, cy - 22, 60, 7, playing ? now.bands() : null, passed);
        player.record(g, left + 26, cy + 3, 14, disc == null ? "" : disc.artHash(), playing, passed);
        second.record(g, left + 58, cy + 3, 14, waiting == null ? "" : waiting.artHash(), false, passed);
        double done = playing && now.durationMillis() > 0 ? Math.min(1, (double) now.elapsedMillis() / now.durationMillis()) : 0;
        g.fill(left + 28, cy + 21, left + 56, cy + 22, 0xFF3A3F48);
        int knob = left + 28 + (int) Math.round(done * 24);
        Ui.round(g, knob, cy + 18, 4, 7, 1, Ui.ACCENT);
    }

    private void screenDevice(GuiGraphicsExtractor g, int left, int top, String art, boolean playing) {
        net.minecraft.resources.Identifier picture = DiscArt.square(art);
        boolean video = is(Content.VIDEO);
        boolean projector = projector();
        boolean big = is(Content.BIGTV);
        int w = video ? 40 : projector ? 34 : 60;
        int h = video ? 40 : projector ? 19 : 34;
        int x = projector ? left + 38 : left + 42 - w / 2;
        int y = projector ? top + 38 : top + 57 - h / 2 - (video ? 0 : 3);
        if (projector) {
            // the box at the left, and the light that runs to the picture
            Ui.round(g, left + 8, top + 60, 24, 14, 4, 0xFF2B3039);
            g.fill(left + 12, top + 64, left + 16, top + 70, 0xFF101216);
            for (int i = 0; i < 6; i++) {
                g.fill(left + 32 + i * 2, top + 66 - i * 3, left + 34 + i * 2, top + 67 - i, playing ? 0x40FFFFFF : 0x20FFFFFF);
            }
        } else {
            Ui.round(g, x - 3, y - 3, w + 6, h + 6, 4, 0xFF2B3039);
        }
        if (picture == null) {
            g.fill(x, y, x + w, y + h, 0xFF10141C);
        } else if (video) {
            g.blit(RenderPipelines.GUI_TEXTURED, picture, x, y, 0, 0, w, h, 256, 256, 256, 256);
        } else {
            g.blit(RenderPipelines.GUI_TEXTURED, picture, x, y, 0, 56, w, h, 256, 144, 256, 256);
        }
        if (big) {
            // six blocks make the picture: show where they meet
            for (int i = 1; i < 3; i++) {
                g.fill(x + w * i / 3, y, x + w * i / 3 + 1, y + h, 0x60000000);
            }
            g.fill(x, y + h / 2, x + w, y + h / 2 + 1, 0x60000000);
        }
        if (!video && !projector) {
            g.fill(left + 36, y + h + 3, left + 48, y + h + 5, 0xFF2B3039);
        }
        if (playing) {
            g.fill(x + 3, y + h - 5, x + 6, y + h - 3, Ui.ACCENT);
        }
    }

    /** The speaker's little display: the record, the song, how far it is. */
    private void screen(GuiGraphicsExtractor g, int left, int top) {
        float passed = player.frame();
        DiscData disc = DiscData.fromStack(menu.disc(menu.track()));
        Playback.Now now = now();
        boolean playing = menu.on() && now != null;
        drawDevice(g, left, top, disc, playing, now, passed);
        int x = left + 76;
        if (disc == null) {
            Component empty = menu.follows() ? Component.translatable("screen.musicxcst.speaker.follows")
                    : Component.translatable(is(Content.SUBWOOFER) ? "screen.musicxcst.speaker.empty.short" : "screen.musicxcst.speaker.empty");
            g.textWithWordWrap(font, empty, x, top + 34, WIDTH - 88, 0xFFC9A283, false);
            return;
        }
        Ui.label(g, font, disc.displayName(), x, top + 28, WIDTH - 88, 0xFFF2DDC4);
        int number = 0;
        int count = 0;
        for (int i = 0; i < SpeakerData.MAX_DISCS; i++) {
            if (!menu.disc(i).isEmpty()) {
                count++;
                if (i <= menu.track()) {
                    number++;
                }
            }
        }
        g.text(font, Component.translatable("tooltip.musicxcst.speaker.playlist", number, count), x, top + 40,
                0xFF9C7A62, false);
        if (!is(Content.SUBWOOFER)) {
            player.equalizer(g, x, top + 51, 104, 22, playing ? now.bands() : null, passed);
        }
        long elapsed = playing ? now.elapsedMillis() : 0;
        long duration = playing ? now.durationMillis() : 0;
        if (aim >= 0) {
            elapsed = aim;
        }
        double done = duration <= 0 ? 0 : Math.min(1, (double) elapsed / duration);
        Ui.bar(g, x, top + 75, 104, 4, done);
        if (duration > 0) {
            Ui.round(g, x + (int) Math.round(done * 100), top + 73, 4, 8, 2, aim >= 0 ? 0xFFFFFFFF : Ui.ACCENT);
        }
        if (menu.followers() > 0) {
            g.text(font, Component.translatable("screen.musicxcst.speaker.followers", menu.followers()), x, top + 96,
                    Ui.ACCENT, false);
        }
        g.text(font, Player.time(elapsed), x, top + 84, 0xFF9C7A62, false);
        String end = Player.time(duration);
        g.text(font, end, x + 104 - font.width(end), top + 84, 0xFF9C7A62, false);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title, 10, 8, Ui.text(), true);
    }
}
