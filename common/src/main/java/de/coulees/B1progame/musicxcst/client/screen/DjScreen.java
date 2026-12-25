package de.coulees.B1progame.musicxcst.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import java.util.HashMap;
import de.coulees.B1progame.musicxcst.block.entity.SpeakerBlockEntity;
import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.client.screen.Player;
import de.coulees.B1progame.musicxcst.client.screen.Ui;
import de.coulees.B1progame.musicxcst.data.DeviceData;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.data.SpeakerData;
import de.coulees.B1progame.musicxcst.menu.SpeakerMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/**
 * The DJ table's window, in a flat dark look: two decks with turning records, a live spectrum, a seekable progress bar
 * per deck, channel and master faders, bass / treble / filter dials, a crossfader with automatic fades, sound presets
 * and a button that swaps the decks. Everything is dragged with the mouse; right click puts a control back to its start.
 */
public final class DjScreen extends AbstractContainerScreen<SpeakerMenu> {
    private static final int LEFT_WIDTH = 200;
    private static final int MIX_X = 206;
    private static final int MIX_WIDTH = 194;
    private static final int WIDTH = MIX_X + MIX_WIDTH;
    private static final int HEIGHT = 248;

    // the dark look
    private static final int BACKDROP = 0xFF07090D;
    private static final int PANEL = 0xFF0E1117;
    private static final int CARD = 0xFF141821;
    private static final int LINE = 0xFF252B37;
    private static final int TEXT = 0xFFE6EAF2;
    private static final int DIM = 0xFF7C8596;
    private static final int CYAN = 0xFF35D6FF;
    private static final int PINK = 0xFFFF4FD8;
    private static final int GREEN = 0xFF5CFF9D;
    private static final int AMBER = 0xFFFFC857;

    private static final int FADER_TOP = 74;
    private static final int FADER_HEIGHT = 44;
    private static final int DIAL_Y = 150;
    private static final int DIAL_R = 13;
    private static final int CROSS_Y = 234;

    /** What can be dragged: the knob numbers 0 to 5 of the device, 6 for the master volume. */
    private static final int CROSS = 0;
    private static final int GAIN_A = 1;
    private static final int GAIN_B = 2;
    private static final int BASS = DeviceData.BASS;
    private static final int TREBLE = DeviceData.TREBLE;
    private static final int FILTER = DeviceData.FILTER;
    private static final int ECHO = DeviceData.ECHO;
    private static final int MASTER = 7;
    private static final int[] START = {50, 100, 100, 50, 50, 0, 0, 100, 0, 0, 0, 0};
    /** The two banks of dials: the mixer's and the effects'. */
    private static final int[][] BANKS = {{BASS, TREBLE, FILTER, ECHO},
            {DeviceData.FLANGER, DeviceData.CRUSH, DeviceData.GATE, DeviceData.WOBBLE}};
    private static final String[][] DIAL_NAMES = {{"bass", "treble", "filter", "echo"}, {"flanger", "crush", "gate", "wobble"}};
    private static final int[] DIAL_TINTS = {CYAN, AMBER, PINK, GREEN};
    private static final String[] SOUNDS = {"horn", "kick", "snare", "hat", "bell", "rise", "up", "boom"};
    private static boolean effects;
    private final Dark[] sounds = new Dark[8];
    /** Where the mouse stood on the dial's circle, and the value it has been turned to since. */
    private double dialAngle;
    private double dialValue;
    private static final int FADE_TICKS = 160;

    private final Player deckA = new Player();
    private final Player deckB = new Player();
    private final float[] shownA = new float[8];
    private final float[] shownB = new float[8];
    private final int[] value = START.clone();
    private final int[] sent = START.clone();
    private final Dark[] toA = new Dark[SpeakerData.MAX_DISCS];
    private final Dark[] toB = new Dark[SpeakerData.MAX_DISCS];
    private int dragging = -1;
    private int quiet;
    private int refresh;
    private boolean shownOn;
    private int shownRange;
    private int fadeTo = -1;
    private int fadeFrom;
    private int fadeLeft;

    // pads above the faders: three hot cues, three beat repeats, two kill switches
    private static final Map<String, long[]> CUES = new HashMap<>();
    private final Dark[] pads = new Dark[8];
    private int bassBefore = 50;
    private int trebleBefore = 50;
    private boolean slidingB;
    private boolean loopShown;
    private long aimB;

    private long[] cues() {
        return CUES.computeIfAbsent(songOfA(), song -> new long[] {-1, -1, -1});
    }

    private void pad(int i) {
        Playback.Now now = Playback.now(menu.pos());
        if (i < 3) {
            if (now != null && now.durationMillis() > 0) {
                if (cues()[i] < 0) {
                    cues()[i] = now.elapsedMillis();
                } else {
                    jump(now, cues()[i]);
                }
            }
        } else if (i < 6) {
            int repeat = i - 2;
            int on = DeviceData.knob(device(), DeviceData.LOOP, 0);
            press(SpeakerMenu.KNOB + DeviceData.LOOP * 101 + (on == repeat ? 0 : repeat));
        } else {
            int knob = i == 6 ? BASS : TREBLE;
            fadeTo = -1;
            if (value[knob] > 0) {
                if (i == 6) {
                    bassBefore = value[knob];
                } else {
                    trebleBefore = value[knob];
                }
                value[knob] = 0;
            } else {
                value[knob] = i == 6 ? bassBefore : trebleBefore;
            }
        }
    }

    private boolean onRecordB(double x, double y) {
        double dx = x - (leftPos + 146);
        double dy = y - (topPos + 54);
        return dx * dx + dy * dy <= 27 * 27;
    }

    private boolean onBarB(double x, double y) {
        return x >= leftPos + 103 && x <= leftPos + 189 && y >= topPos + 91 && y < topPos + 99;
    }

    private long barTimeB(Playback.Now now, double x) {
        return (long) (Mth.clamp((x - (leftPos + 105)) / 82.0, 0, 1) * now.durationMillis());
    }

    /** A disc held on the mouse and let go over a platter goes into a free place and onto that deck. */
    private boolean dropOnDeck(double x, double y) {
        boolean a = onRecord(x, y);
        if (menu.getCarried().isEmpty() || !a && !onRecordB(x, y) || !SpeakerData.fits(menu.getCarried())) {
            return false;
        }
        for (var slot : menu.slots) {
            if (slot.container != minecraft.player.getInventory() && !slot.hasItem()) {
                slotClicked(slot, slot.index, 0, net.minecraft.world.inventory.ContainerInput.PICKUP);
                press((a ? SpeakerMenu.SELECT : SpeakerMenu.DECK) + slot.getContainerSlot());
                return true;
            }
        }
        return false;
    }

    public DjScreen(SpeakerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    // ---------------------------------------------------------------- the dark button

    private static final class Dark extends AbstractButton {
        private final Consumer<Dark> action;
        private Ui.Icon icon;
        private int accent = CYAN;
        private boolean lit;

        private Dark(int x, int y, int width, int height, Component label, Consumer<Dark> action) {
            super(x, y, width, height, label);
            this.action = action;
        }

        private Dark icon(Ui.Icon icon) {
            this.icon = icon;
            return this;
        }

        private Dark accent(int accent) {
            this.accent = accent;
            return this;
        }

        private Dark lit() {
            this.lit = true;
            return this;
        }

        private Dark tip(Component tip) {
            setTooltip(Tooltip.create(tip));
            return this;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            action.accept(this);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            boolean hover = isHoveredOrFocused() && active;
            int border = lit ? accent : hover ? accent : LINE;
            int fill = lit ? (accent & 0x00FFFFFF) | 0xFF000000 : CARD;
            if (lit) {
                fill = 0xFF10242B;
                if (accent == PINK) {
                    fill = 0xFF2B1226;
                }
            } else if (hover) {
                fill = 0xFF1C2230;
            }
            if (lit || hover) {
                Ui.round(g, getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, 5, accent & 0x00FFFFFF | 0x48000000);
            }
            Ui.round(g, getX(), getY(), getWidth(), getHeight(), 4, border);
            // lit from above, like a real pad
            Ui.shade(g, getX() + 1, getY() + 1, getWidth() - 2, getHeight() - 2, 3, lit ? fill + 0x00141A20 : hover ? 0xFF2A3346 : 0xFF222937, fill);
            g.fill(getX() + 3, getY() + 1, getX() + getWidth() - 3, getY() + 2, 0x24FFFFFF);
            if (icon != null) {
                icon.draw(g, getX() + getWidth() / 2, getY() + getHeight() / 2);
                return;
            }
            Font font = Minecraft.getInstance().font;
            String text = getMessage().getString();
            int room = getWidth() - 4;
            float scale = font.width(text) > room ? Math.max(0.7F, room / (float) font.width(text)) : 1F;
            if (font.width(text) * scale > room) {
                text = font.plainSubstrByWidth(text, (int) (room / scale));
            }
            g.pose().pushMatrix();
            g.pose().translate(getX() + getWidth() / 2F, getY() + getHeight() / 2F);
            g.pose().scale(scale, scale);
            g.text(font, text, -font.width(text) / 2, -4, lit || hover ? TEXT : 0xFFB6BECC, false);
            g.pose().popMatrix();
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // ---------------------------------------------------------------- state

    private ItemStack device() {
        return minecraft.level != null && minecraft.level.getBlockEntity(menu.pos()) instanceof SpeakerBlockEntity block
                ? block.item() : ItemStack.EMPTY;
    }

    private void press(int code) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, code);
    }

    private void load() {
        ItemStack item = device();
        knobs(item);
    }

    private void knobs(ItemStack item) {
        for (int i = 0; i < value.length; i++) {
            value[i] = sent[i] = i == MASTER ? SpeakerData.volume(item) : DeviceData.knob(item, i, START[i]);
        }
    }

    private void send(int control) {
        sent[control] = value[control];
        press(control == MASTER ? SpeakerMenu.VOLUME + value[control] : SpeakerMenu.KNOB + control * 101 + value[control]);
    }

    private void preset(int bass, int treble, int filter) {
        value[BASS] = bass;
        value[TREBLE] = treble;
        value[FILTER] = filter;
    }

    private int dropLeft;

    /** First press: build up (everything muffled). Second press: the filter opens and the bass kicks in. */
    private void drop() {
        fadeTo = -1;
        if (value[FILTER] < 60) {
            value[FILTER] = 100;
            value[BASS] = 50;
        } else {
            dropLeft = 30;
        }
    }

    private void reset() {
        fadeTo = -1;
        System.arraycopy(START, 0, value, 0, START.length);
    }

    private void fade(int to) {
        fadeFrom = value[CROSS];
        fadeTo = to;
        fadeLeft = FADE_TICKS;
    }

    private void swap() {
        int b = DeviceData.deckB(device());
        if (b >= 0 && !menu.disc(b).isEmpty()) {
            int a = menu.track();
            press(SpeakerMenu.SELECT + b);
            press(SpeakerMenu.DECK + a);
        }
    }

    @Override
    protected void init() {
        super.init();
        load();
        shownOn = menu.on();
        shownRange = menu.range();
        int left = leftPos;
        int top = topPos;
        for (int i = 0; i < SpeakerData.MAX_DISCS; i++) {
            int slot = i;
            toA[i] = addRenderableWidget(new Dark(left + 20 + i * 18, top + 124, 8, 9, Component.literal("A"),
                    button -> press(SpeakerMenu.SELECT + slot)).accent(CYAN)
                    .icon((g, x, y) -> g.text(font, "A", x - 2, y - 4, CYAN, false))
                    .tip(Component.translatable("screen.musicxcst.dj.load_a")));
            toB[i] = addRenderableWidget(new Dark(left + 30 + i * 18, top + 124, 8, 9, Component.literal("B"),
                    button -> press(SpeakerMenu.DECK + slot)).accent(PINK)
                    .icon((g, x, y) -> g.text(font, "B", x - 2, y - 4, PINK, false))
                    .tip(Component.translatable("screen.musicxcst.dj.load_b")));
        }
        addRenderableWidget(new Dark(left + 10, top + 140, 20, 16, Component.translatable("screen.musicxcst.speaker.previous"),
                button -> press(SpeakerMenu.PREVIOUS)).icon(Ui.PREVIOUS));
        Component powerName = Component.translatable(shownOn ? "screen.musicxcst.speaker.stop" : "screen.musicxcst.speaker.play");
        Dark power = addRenderableWidget(new Dark(left + 32, top + 140, 26, 16, powerName, button -> press(SpeakerMenu.POWER))
                .icon(shownOn ? Ui.PAUSE : Ui.PLAY).accent(GREEN).tip(powerName));
        if (shownOn) {
            power.lit();
        }
        addRenderableWidget(new Dark(left + 60, top + 140, 20, 16, Component.translatable("screen.musicxcst.speaker.next"),
                button -> press(SpeakerMenu.NEXT)).icon(Ui.NEXT));
        boolean looping = DeviceData.loopSong(device());
        loopShown = looping;
        Dark loop = addRenderableWidget(new Dark(left + 162, top + 140, 28, 16, Component.translatable("screen.musicxcst.speaker.loop"),
                button -> press(SpeakerMenu.LOOP)).accent(GREEN).tip(Component.translatable("screen.musicxcst.speaker.loop.tip")));
        if (looping) {
            loop.lit();
        }
        addRenderableWidget(new Dark(left + 86, top + 140, 36, 16, Component.translatable("screen.musicxcst.dj.swap"),
                button -> swap()).tip(Component.translatable("screen.musicxcst.dj.swap.tip")));
        addRenderableWidget(new Dark(left + 124, top + 140, 36, 16, Component.translatable("screen.musicxcst.dj.eject_b"),
                button -> press(SpeakerMenu.DECK + SpeakerData.MAX_DISCS)).accent(PINK)
                .tip(Component.translatable("screen.musicxcst.dj.eject_b.tip")));
        addRenderableWidget(new Dark(left + 132, top + 3, 58, 12, Component.translatable("screen.musicxcst.speaker.range", menu.range()),
                button -> press(SpeakerMenu.RANGE)).tip(Component.translatable("screen.musicxcst.speaker.range.tip")));

        int mx = left + MIX_X;
        String[] padNames = {"1", "2", "3", "\u00bc", "\u00bd", "1s", "Lo", "Hi"};
        for (int i = 0; i < pads.length; i++) {
            int pad = i;
            pads[i] = addRenderableWidget(new Dark(mx + 5 + i * 23 + (i >= 3 ? 1 : 0) + (i >= 6 ? 1 : 0), top + 43, 21, 14,
                    Component.literal(padNames[i]), button -> pad(pad)).accent(i < 3 ? AMBER : i < 6 ? GREEN : PINK)
                    .tip(Component.translatable("screen.musicxcst.dj.pad" + (i < 3 ? "_cue" : i < 6 ? "_loop" : "_kill"))));
        }
        for (int i = 0; i < sounds.length; i++) {
            int sound = i;
            sounds[i] = addRenderableWidget(new Dark(mx + 5 + i * 23 + (i >= 4 ? 2 : 0), top + 43, 21, 14,
                    Component.translatable("screen.musicxcst.dj.sound." + SOUNDS[i]), button -> press(SpeakerMenu.PAD + sound))
                    .accent(DIAL_TINTS[i % 4]).tip(Component.translatable("screen.musicxcst.dj.sound." + SOUNDS[i] + ".tip")));
        }
        Component bank = Component.translatable(effects ? "screen.musicxcst.dj.bank.mix" : "screen.musicxcst.dj.bank.fx");
        Dark swap = addRenderableWidget(new Dark(mx + MIX_WIDTH - 56, top + 3, 50, 12, bank, button -> {
            effects = !effects;
            dragging = -1;
            rebuildWidgets();
        }).accent(AMBER).tip(Component.translatable("screen.musicxcst.dj.bank.tip")));
        swap.lit = effects;
        for (int i = 0; i < sounds.length; i++) {
            sounds[i].visible = effects;
            pads[i].visible = !effects;
        }
        String[] names = {"reset", "club", "chill", "vocal", "drop"};
        Runnable[] actions = {this::reset, () -> preset(75, 58, 0), () -> preset(62, 40, 25), () -> preset(35, 68, 0), this::drop};
        for (int i = 0; i < 5; i++) {
            Runnable action = actions[i];
            addRenderableWidget(new Dark(mx + i * 39, top + 194, 36, 14, Component.translatable("screen.musicxcst.dj.preset." + names[i]),
                    button -> action.run()).accent(i == 0 ? AMBER : i == 4 ? PINK : CYAN)
                    .tip(Component.translatable("screen.musicxcst.dj.preset." + names[i] + ".tip")));
        }
        addRenderableWidget(new Dark(mx + 8, top + 215, 44, 11, Component.translatable("screen.musicxcst.dj.fade_ab"),
                button -> fade(100)).accent(PINK).tip(Component.translatable("screen.musicxcst.dj.fade.tip")));
        addRenderableWidget(new Dark(mx + MIX_WIDTH - 52, top + 215, 44, 11, Component.translatable("screen.musicxcst.dj.fade_ba"),
                button -> fade(0)).accent(CYAN).tip(Component.translatable("screen.musicxcst.dj.fade.tip")));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (menu.on() != shownOn || menu.range() != shownRange || DeviceData.loopSong(device()) != loopShown) {
            rebuildWidgets();
            return;
        }
        if (fadeTo >= 0) {
            fadeLeft--;
            value[CROSS] = Math.round(Mth.lerp(1F - (float) Math.max(0, fadeLeft) / FADE_TICKS, fadeFrom, fadeTo));
            if (fadeLeft <= 0) {
                fadeTo = -1;
            }
        }
        if (dropLeft > 0) {
            dropLeft--;
            double progress = 1 - dropLeft / 30.0;
            value[FILTER] = (int) Math.round(100 * (1 - progress));
            value[BASS] = 50 + (int) Math.round(30 * Math.sin(Math.PI * progress));
        }
        if (++quiet >= 2) {
            quiet = 0;
            for (int i = 0; i < value.length; i++) {
                if (value[i] != sent[i]) {
                    send(i);
                }
            }
        }
        if (dragging < 0 && fadeTo < 0 && ++refresh >= 20) {
            // what someone else (or the remote) changed
            refresh = 0;
            ItemStack item = device();
            boolean same = true;
            for (int i = 0; i < value.length; i++) {
                same &= value[i] == sent[i];
            }
            if (same) {
                knobs(item);
            }
        }
    }

    // ---------------------------------------------------------------- geometry and mouse

    private int faderX(int control) {
        return leftPos + MIX_X + (control == GAIN_A ? 14 : control == MASTER ? 90 : 152);
    }

    private int dialX(int control) {
        int[] bank = BANKS[effects ? 1 : 0];
        return leftPos + MIX_X + 26 + 48 * (control == bank[0] ? 0 : control == bank[1] ? 1 : control == bank[2] ? 2 : 3);
    }

    private int dialY() {
        return topPos + DIAL_Y;
    }

    private int crossLeft() {
        return leftPos + MIX_X + 14;
    }

    private int crossWidth() {
        return 166;
    }

    private int control(double x, double y) {
        for (int c : new int[] {GAIN_A, MASTER, GAIN_B}) {
            if (x >= faderX(c) - 3 && x <= faderX(c) + 17 && y >= topPos + FADER_TOP - 6 && y <= topPos + FADER_TOP + FADER_HEIGHT + 6) {
                return c;
            }
        }
        for (int c : BANKS[effects ? 1 : 0]) {
            double dx = x - dialX(c);
            double dy = y - dialY();
            if (dx * dx + dy * dy <= (DIAL_R + 4) * (DIAL_R + 4)) {
                return c;
            }
        }
        if (x >= crossLeft() - 6 && x <= crossLeft() + crossWidth() + 6 && y >= topPos + CROSS_Y - 8 && y <= topPos + CROSS_Y + 8) {
            return CROSS;
        }
        return -1;
    }

    private void drag(int control, double x, double y) {
        int next;
        if (control == CROSS) {
            next = (int) Math.round((x - crossLeft()) / crossWidth() * 100);
        } else if (control == GAIN_A || control == GAIN_B || control == MASTER) {
            next = (int) Math.round(100 - (y - (topPos + FADER_TOP)) / FADER_HEIGHT * 100);
        } else {
            // a dial is turned like a real one: by circling around it with the mouse
            double dx = x - dialX(control);
            double dy = y - dialY();
            if (dx * dx + dy * dy < 9) {
                return; // right on the axle there is no direction
            }
            double angle = Math.atan2(dx, -dy);
            double turned = angle - dialAngle;
            turned -= Math.round(turned / (2 * Math.PI)) * 2 * Math.PI;
            dialAngle = angle;
            dialValue = Mth.clamp(dialValue + Math.toDegrees(turned) / 2.7, 0, 100);
            next = (int) Math.round(dialValue);
        }
        value[control] = Mth.clamp(next, 0, 100);
    }

    // the record of deck A is turned and its bar is pulled with the mouse; the song jumps there on release
    private static final int TURN_MILLIS = 8000;
    private boolean scratching;
    private boolean sliding;
    private boolean moved;
    private double lastAngle;
    private long aim;
    private static long cue = -1;
    private static String cueSong = "";

    private boolean onRecord(double x, double y) {
        double dx = x - (leftPos + 54);
        double dy = y - (topPos + 54);
        return dx * dx + dy * dy <= 27 * 27;
    }

    private boolean onBar(double x, double y) {
        return x >= leftPos + 11 && x <= leftPos + 97 && y >= topPos + 91 && y < topPos + 99;
    }

    private void jump(Playback.Now now, long millis) {
        press(SpeakerMenu.SEEK + (int) (Mth.clamp(millis, 0, Math.max(0, now.durationMillis() - 1000)) / 1000));
    }

    private long barTime(Playback.Now now, double x) {
        return (long) (Mth.clamp((x - (leftPos + 13)) / 82.0, 0, 1) * now.durationMillis());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (dropOnDeck(event.x(), event.y())) {
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            for (int i = 0; i < 3; i++) {
                if (pads[i].isMouseOver(event.x(), event.y())) {
                    cues()[i] = -1;
                    return true;
                }
            }
        }
        Playback.Now other = Playback.now(menu.pos().above());
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && other != null && other.durationMillis() > 0 && onBarB(event.x(), event.y())) {
            slidingB = true;
            aimB = barTimeB(other, event.x());
            return true;
        }
        Playback.Now now = Playback.now(menu.pos());
        if (now != null && now.durationMillis() > 0) {
            if (onBar(event.x(), event.y())) {
                if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                    cue = barTime(now, event.x());
                    cueSong = songOfA();
                } else {
                    sliding = true;
                    aim = barTime(now, event.x());
                }
                return true;
            }
            if (onRecord(event.x(), event.y())) {
                if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                    if (cue >= 0 && cueSong.equals(songOfA())) {
                        jump(now, cue);
                    }
                } else {
                    scratching = true;
                    moved = false;
                    aim = now.elapsedMillis();
                    lastAngle = Math.atan2(event.y() - (topPos + 54), event.x() - (leftPos + 54));
                }
                return true;
            }
        } else if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && onRecord(event.x(), event.y())) {
            press(SpeakerMenu.POWER);
            return true;
        }
        int control = control(event.x(), event.y());
        if (control >= 0) {
            fadeTo = -1;
            if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                value[control] = START[control];
            } else {
                dragging = control;
                dialAngle = Math.atan2(event.x() - dialX(control), dialY() - event.y());
                dialValue = value[control];
                drag(control, event.x(), event.y());
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        Playback.Now now = Playback.now(menu.pos());
        if (scrollY != 0 && now != null && now.durationMillis() > 0 && (onRecord(x, y) || onBar(x, y))) {
            jump(now, now.elapsedMillis() + (long) Math.signum(scrollY) * 5000);
            return true;
        }
        int control = control(x, y);
        if (control >= 0 && scrollY != 0) {
            fadeTo = -1;
            value[control] = Mth.clamp(value[control] + (int) Math.signum(scrollY) * (control == CROSS ? 4 : 5), 0, 100);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        Playback.Now now = Playback.now(menu.pos());
        Playback.Now other = Playback.now(menu.pos().above());
        if (slidingB && other != null) {
            aimB = barTimeB(other, event.x());
            return true;
        }
        if (sliding && now != null) {
            aim = barTime(now, event.x());
            return true;
        }
        if (scratching && now != null) {
            double angle = Math.atan2(event.y() - (topPos + 54), event.x() - (leftPos + 54));
            double turned = angle - lastAngle;
            turned -= Math.round(turned / (2 * Math.PI)) * 2 * Math.PI;
            lastAngle = angle;
            aim = Mth.clamp(aim + (long) (turned / (2 * Math.PI) * TURN_MILLIS), 0, now.durationMillis());
            moved |= Math.abs(turned) > 0.02;
            return true;
        }
        if (dragging >= 0) {
            drag(dragging, event.x(), event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dropOnDeck(event.x(), event.y())) {
            return true;
        }
        if (slidingB) {
            slidingB = false;
            press(SpeakerMenu.SEEK_B + (int) (aimB / 1000));
            return true;
        }
        if (sliding || scratching) {
            Playback.Now now = Playback.now(menu.pos());
            if (sliding && now != null) {
                jump(now, aim);
            } else if (scratching && moved && now != null) {
                jump(now, aim);
            } else if (scratching) {
                press(SpeakerMenu.POWER); // a tap on the record: stop or play
            }
            sliding = false;
            scratching = false;
            return true;
        }
        if (dragging >= 0) {
            dragging = -1;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void removed() {
        for (int i = 0; i < value.length; i++) {
            if (value[i] != sent[i]) {
                send(i);
            }
        }
        super.removed();
    }

    // ---------------------------------------------------------------- drawing

    private void card(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        y += topPos;
        Ui.round(g, x, y, width, height, 5, LINE);
        Ui.round(g, x + 1, y + 1, width - 2, height - 2, 4, CARD);
    }

    private static double average(float[] bands) {
        if (bands == null) {
            return 0;
        }
        double sum = 0;
        for (float band : bands) {
            sum += band;
        }
        return Math.min(1, sum / bands.length * 1.6);
    }

    private void vu(GuiGraphicsExtractor g, int x, int y, double level) {
        int segments = FADER_HEIGHT / 3;
        for (int i = 0; i < segments; i++) {
            boolean lit = i < level * segments;
            int hue = i * 100 / segments;
            int color = !lit ? 0xFF1B2029 : hue > 82 ? 0xFFFF5470 : hue > 58 ? AMBER : GREEN;
            g.fill(x, y + FADER_HEIGHT - 3 * (i + 1) + 1, x + 5, y + FADER_HEIGHT - 3 * i - 1, color);
        }
    }

    private void fader(GuiGraphicsExtractor g, int control, String name, int accent) {
        int x = faderX(control);
        int y = topPos + FADER_TOP;
        g.fill(x + 6, y, x + 8, y + FADER_HEIGHT, 0xFF222835);
        int top = y + (int) Math.round((100 - value[control]) / 100.0 * FADER_HEIGHT);
        g.fill(x + 6, top, x + 8, y + FADER_HEIGHT, accent);
        for (int i = 0; i <= 4; i++) {
            g.fill(x + 2, y + i * FADER_HEIGHT / 4, x + 4, y + i * FADER_HEIGHT / 4 + 1, 0xFF3A4252);
        }
        Ui.round(g, x, top - 4, 14, 8, 2, dragging == control ? 0xFFFFFFFF : 0xFFCBD2DF);
        g.fill(x + 2, top - 1, x + 12, top, accent);
        g.text(font, name, x + 7 - font.width(name) / 2, y - 11, accent, false);
    }

    private void dial(GuiGraphicsExtractor g, int control, String name, int accent) {
        int cx = dialX(control);
        int cy = dialY();
        Ui.round(g, cx - DIAL_R - 1, cy - DIAL_R - 1, 2 * DIAL_R + 2, 2 * DIAL_R + 2, DIAL_R + 1, dragging == control ? accent : 0xFF2C3342);
        Ui.round(g, cx - DIAL_R, cy - DIAL_R, 2 * DIAL_R, 2 * DIAL_R, DIAL_R, 0xFF0B0E13);
        Ui.round(g, cx - DIAL_R + 3, cy - DIAL_R + 3, 2 * DIAL_R - 6, 2 * DIAL_R - 6, DIAL_R - 3, 0xFF1A1F29);
        double angle = Math.toRadians(-135 + value[control] * 2.7);
        for (int t = 2; t <= DIAL_R - 2; t++) {
            int px = cx + (int) Math.round(Math.sin(angle) * t);
            int py = cy - (int) Math.round(Math.cos(angle) * t);
            g.fill(px, py, px + 2, py + 2, 0xFFFFFFFF);
        }
        for (int i = 0; i <= 14; i++) {
            double a = Math.toRadians(-135 + i * 270.0 / 14);
            int px = cx + (int) Math.round(Math.sin(a) * (DIAL_R + 5));
            int py = cy - (int) Math.round(Math.cos(a) * (DIAL_R + 5));
            g.fill(px, py, px + 2, py + 1, i * 100 / 14 <= value[control] ? accent : 0xFF2C3342);
        }
        // the grip marks turn with the dial
        for (int i = 0; i < 6; i++) {
            double a = angle + Math.PI / 3 * i + Math.PI / 6;
            int px = cx + (int) Math.round(Math.sin(a) * (DIAL_R - 2));
            int py = cy - (int) Math.round(Math.cos(a) * (DIAL_R - 2));
            g.fill(px, py, px + 1, py + 1, 0xFF4A5366);
        }
        g.text(font, name, cx - font.width(name) / 2, cy + DIAL_R + 8, DIM, false);
        String shown = control != BASS && control != TREBLE ? value[control] + "%" : value[control] - 50 > 0 ? "+" + (value[control] - 50) : String.valueOf(value[control] - 50);
        g.text(font, shown, cx - font.width(shown) / 2, cy + DIAL_R + 17, TEXT, false);
    }

    private static long now(Playback.Now now) {
        return now == null ? 0 : now.durationMillis();
    }

    private String songOfA() {
        DiscData disc = DiscData.fromStack(menu.disc(menu.track()));
        return disc == null ? "" : disc.displayName();
    }

    private void deck(GuiGraphicsExtractor g, int cx, String letter, int accent, DiscData disc, boolean playing, Playback.Now now,
                      Player player, float passed, int cardX) {
        card(g, cardX, 18, 92, 82);
        g.text(font, letter, cardX + 5, 22, accent, false);
        int ring = playing ? accent : 0xFF2C3342;
        int y = topPos + 54;
        Ui.round(g, cx - 27, y - 27, 54, 54, 27, ring);
        Ui.round(g, cx - 26, y - 26, 52, 52, 26, CARD);
        player.record(g, cx, y, 25, disc == null ? "" : disc.artHash(), playing, passed);
        Ui.label(g, font, disc == null ? "-" : disc.displayName(), cardX + 5, topPos + 84, 82, TEXT);
        double done = playing && now.durationMillis() > 0 ? Math.min(1, (double) now.elapsedMillis() / now.durationMillis()) : 0;
        g.fill(cardX + 5, topPos + 94, cardX + 87, topPos + 96, 0xFF222835);
        g.fill(cardX + 5, topPos + 94, cardX + 5 + (int) Math.round(82 * done), topPos + 96, accent);
        if (playing && now.durationMillis() > 0) {
            // the handle to drag through the song
            int handle = cardX + 3 + (int) Math.round(82 * done);
            Ui.round(g, handle, topPos + 93, 5, 6, 2, 0xFFE8ECF5);
            g.fill(handle + 2, topPos + 94, handle + 3, topPos + 98, accent);
        }
        if (playing) {
            String time = Player.time(now.elapsedMillis());
            g.text(font, time, cardX + 87 - font.width(time), topPos + 22, DIM, false);
        }
    }

    private void spectrum(GuiGraphicsExtractor g, int x, int y, float[] shown, float[] target, int accent, float passed, boolean mirror) {
        for (int i = 0; i < 8; i++) {
            float level = target == null ? 0 : target[i];
            shown[i] = Math.max(level, shown[i] - passed * 2.4F);
            int tall = Math.max(1, Math.round(shown[i] * 15));
            int bar = mirror ? 7 - i : i;
            int bx = x + bar * 11;
            g.fill(bx, y + 15 - tall, bx + 9, y + 15, (accent & 0x00FFFFFF) | 0x66000000);
            g.fill(bx, y + 15 - tall, bx + 9, y + 17 - tall, accent);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        if (dragging >= 0 && minecraft.mouseHandler.isLeftPressed()) {
            // some inventory mods swallow the drag events: the held button still moves the control
            drag(dragging, mouseX, mouseY);
        }
        Playback.Now heldA = Playback.now(menu.pos());
        Playback.Now heldB = Playback.now(menu.pos().above());
        if (sliding && heldA != null && minecraft.mouseHandler.isLeftPressed()) {
            aim = barTime(heldA, mouseX);
        }
        if (slidingB && heldB != null && minecraft.mouseHandler.isLeftPressed()) {
            aimB = barTimeB(heldB, mouseX);
        }
        float passed = deckA.frame();
        deckB.frame();
        int left = leftPos;
        int top = topPos;
        int mx = left + MIX_X;
        Ui.round(g, left - 1, top - 1, LEFT_WIDTH + 2, HEIGHT + 2, 8, LINE);
        Ui.round(g, left, top, LEFT_WIDTH, HEIGHT, 7, BACKDROP);
        Ui.round(g, mx - 1, top - 1, MIX_WIDTH + 2, HEIGHT + 2, 8, LINE);
        Ui.round(g, mx, top, MIX_WIDTH, HEIGHT, 7, BACKDROP);

        // ---- slots
        int trackA = menu.track();
        int trackB = DeviceData.deckB(device());
        for (var slot : menu.slots) {
            int sx = left + slot.x - 1;
            int sy = top + slot.y - 1;
            Ui.round(g, sx, sy, 18, 18, 3, LINE);
            Ui.round(g, sx + 1, sy + 1, 16, 16, 2, PANEL);
        }
        if (!menu.disc(trackA).isEmpty()) {
            outline(g, left + 19 + trackA * 18, top + 103, CYAN);
        }
        if (trackB >= 0 && !menu.disc(trackB).isEmpty()) {
            outline(g, left + 19 + trackB * 18, top + 103, PINK);
        }
        for (int i = 0; i < toA.length; i++) {
            boolean has = !menu.disc(i).isEmpty();
            toA[i].visible = has;
            toB[i].visible = has;
        }

        // ---- decks
        Playback.Now nowA = Playback.now(menu.pos());
        Playback.Now nowB = Playback.now(menu.pos().above());
        boolean playingA = menu.on() && nowA != null;
        boolean playingB = menu.on() && nowB != null && trackB >= 0;
        DiscData discA = DiscData.fromStack(menu.disc(trackA));
        DiscData discB = trackB < 0 ? null : DiscData.fromStack(menu.disc(trackB));
        deck(g, left + 54, "A", CYAN, discA, playingA, nowA, deckA, passed, left + 8);
        if (playingA && now(nowA) > 0) {
            if (cue >= 0 && cueSong.equals(songOfA())) {
                int at = left + 13 + (int) (82 * Math.min(1, (double) cue / nowA.durationMillis()));
                g.fill(at, top + 92, at + 1, top + 98, AMBER);
            }
            if (sliding || scratching) {
                int at = left + 13 + (int) (82 * Math.min(1, (double) aim / nowA.durationMillis()));
                g.fill(at - 1, top + 91, at + 2, top + 99, 0xFFFFFFFF);
                String time = Player.time(aim);
                g.text(font, time, left + 54 - font.width(time) / 2, top + 50, 0xFFFFFFFF, true);
            }
        }
        if (!sliding && !scratching && dragging < 0 && onRecord(mouseX, mouseY)) {
            g.setTooltipForNextFrame(font, Component.translatable("screen.musicxcst.dj.record.tip"), mouseX, mouseY);
        }
        deck(g, left + 146, "B", PINK, discB, playingB, nowB, deckB, passed, left + 100);
        if (slidingB && playingB && now(nowB) > 0) {
            int at = left + 105 + (int) (82 * Math.min(1, (double) aimB / nowB.durationMillis()));
            g.fill(at - 1, top + 91, at + 2, top + 99, 0xFFFFFFFF);
        }
        int repeat = DeviceData.knob(device(), DeviceData.LOOP, 0);
        for (int i = 0; i < pads.length; i++) {
            pads[i].lit = i < 3 ? playingA && cues()[i] >= 0 : i < 6 ? repeat == i - 2 : value[i == 6 ? BASS : TREBLE] == 0;
        }

        // ---- mixer: spectrum
        card(g, mx, 18, MIX_WIDTH, 22);
        spectrum(g, mx + 4, top + 22, shownA, playingA ? nowA.bands() : null, CYAN, passed, true);
        spectrum(g, mx + MIX_WIDTH - 92, top + 22, shownB, playingB ? nowB.bands() : null, PINK, passed, false);
        g.fill(mx + MIX_WIDTH / 2, top + 22, mx + MIX_WIDTH / 2 + 1, top + 37, LINE);

        // ---- faders and meters
        card(g, mx, 60, MIX_WIDTH, 68);
        double levelA = playingA ? average(nowA.bands()) * value[GAIN_A] / 100.0
                * (trackB >= 0 ? Math.min(1, 2 * (1 - value[CROSS] / 100.0)) : 1) : 0;
        double levelB = playingB ? average(nowB.bands()) * value[GAIN_B] / 100.0 * Math.min(1, 2 * value[CROSS] / 100.0) : 0;
        int y = top + FADER_TOP;
        vu(g, faderX(GAIN_A) + 19, y, levelA);
        vu(g, faderX(MASTER) + 19, y, Math.max(levelA, levelB) * value[MASTER] / 100.0);
        vu(g, faderX(GAIN_B) - 9, y, levelB);
        fader(g, GAIN_A, "A", CYAN);
        fader(g, MASTER, "M", GREEN);
        fader(g, GAIN_B, "B", PINK);

        // ---- dials
        card(g, mx, 132, MIX_WIDTH, 58);
        for (int i = 0; i < 4; i++) {
            dial(g, BANKS[effects ? 1 : 0][i], Component.translatable("screen.musicxcst.dj." + DIAL_NAMES[effects ? 1 : 0][i]).getString(), DIAL_TINTS[i]);
        }

        // ---- crossfader
        card(g, mx, 212, MIX_WIDTH, 34);
        int cy = top + CROSS_Y;
        g.fill(crossLeft(), cy, crossLeft() + crossWidth(), cy + 2, 0xFF222835);
        int knobX = crossLeft() + (int) Math.round(value[CROSS] / 100.0 * crossWidth());
        g.fill(crossLeft(), cy, Math.min(knobX, crossLeft() + crossWidth() / 2), cy + 2, CYAN);
        g.fill(Math.max(knobX, crossLeft() + crossWidth() / 2), cy, crossLeft() + crossWidth(), cy + 2, PINK);
        for (int i = 0; i <= 4; i++) {
            g.fill(crossLeft() + i * crossWidth() / 4, cy - 4, crossLeft() + i * crossWidth() / 4 + 1, cy - 2, 0xFF3A4252);
        }
        Ui.round(g, knobX - 4, cy - 7, 8, 16, 2, dragging == CROSS ? 0xFFFFFFFF : 0xFFCBD2DF);
        g.fill(knobX, cy - 5, knobX + 1, cy + 7, fadeTo >= 0 ? AMBER : 0xFF5B6475);
        String cross = Component.translatable("screen.musicxcst.dj.crossfade").getString();
        g.text(font, cross, mx + MIX_WIDTH / 2 - font.width(cross) / 2, top + 216, DIM, false);
    }

    private static void outline(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x, y, x + 18, y + 1, color);
        g.fill(x, y + 17, x + 18, y + 18, color);
        g.fill(x, y, x + 1, y + 18, color);
        g.fill(x + 17, y, x + 18, y + 18, color);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title.getString().toUpperCase(java.util.Locale.ROOT), 10, 6, TEXT, false);
        if (menu.followers() > 0) {
            Ui.label(g, font, Component.translatable("screen.musicxcst.speaker.followers", menu.followers()).getString(), 70, 6, 58, GREEN);
        }
        g.text(font, Component.translatable("screen.musicxcst.dj.mixer").getString().toUpperCase(java.util.Locale.ROOT), MIX_X + 8, 6, DIM, false);
    }
}
