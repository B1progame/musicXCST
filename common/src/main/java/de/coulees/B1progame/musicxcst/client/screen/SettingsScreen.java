package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.client.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** This player's choices, opened from the mod list (NeoForge "Config", or Mod Menu on Fabric). */
public final class SettingsScreen extends Screen {
    private static final int WIDTH_MAX = 440;
    private int WIDTH = WIDTH_MAX;
    private static final int ROW = 20;
    private static final int CYAN = 0xFF4FD8FF;
    private static final int CARD = 0xFF171B26;
    private static final int LINE = 0xFF2C3446;
    private static final int TEXT = 0xFFE8ECF4;
    private static final int FAINT = 0xFF8B95A8;

    private final Screen parent;
    private long opened;
    private int top;
    private int height2;

    public SettingsScreen(Screen parent) {
        super(Component.translatable("screen.musicxcst.settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        opened = Util.getMillis();
        sections.clear();
        WIDTH = Math.min(WIDTH_MAX, width - 8);
        int gap = 12;
        int col = (WIDTH - 36 - gap) / 2;
        height2 = 52 + 14 + 3 * (ROW + 2) + 14 + 2 * (ROW + 2) + 12 + 22 + 10;
        top = Math.max(4, (height - height2) / 2);
        int left = (width - WIDTH) / 2 + 18;
        int right = left + col + gap;
        int y0 = top + 48;
        int index = 0;
        int y = section(left, y0, "screen.musicxcst.settings.group.popup", col);
        addRenderableWidget(new Row(left, y, col, index++, null, null, ClientSettings::cycleNowPlaying, popup()));
        y += ROW + 2;
        addRenderableWidget(new Row(left, y, col, index++, null, null, ClientSettings::togglePopupStyle, style()));
        y += ROW + 2;
        addRenderableWidget(new Row(left, y, col, index++, null, ClientSettings::popupBar, ClientSettings::togglePopupBar, bar()));
        y += ROW + 2;
        y = section(left, y + 2, "screen.musicxcst.settings.group.video", col);
        addRenderableWidget(new Row(left, y, col, index++, null, null, ClientSettings::cycleFilmSize, filmSize())
                .hint(Component.translatable("screen.musicxcst.settings.film_size.tip")));
        y += ROW + 2;
        addRenderableWidget(new Row(left, y, col, index++, null, null, ClientSettings::cycleFilmRate, filmRate())
                .hint(Component.translatable("screen.musicxcst.settings.film_rate.tip")));
        int ry = section(right, y0, "screen.musicxcst.settings.group.look", col);
        addRenderableWidget(new Row(right, ry, col, index++, null, null, ClientSettings::toggleStyle, design()));
        ry += ROW + 2;
        addRenderableWidget(new Row(right, ry, col, index++, null, ClientSettings::noteEffects, ClientSettings::toggleNoteEffects, notes()));
        ry += ROW + 2;
        addRenderableWidget(new Row(right, ry, col, index++, null, ClientSettings::bassShake, ClientSettings::toggleBassShake, shake()));
        addRenderableWidget(new Ui.Button(left, top + height2 - 32, WIDTH - 36, 20, CommonComponents.GUI_DONE, button -> onClose()).primary());
    }

    private int section(int left, int y, String key, int w) {
        sections.add(new Object[] {y, Component.translatable(key).getString(), left, w});
        return y + 14;
    }

    private final java.util.List<Object[]> sections = new java.util.ArrayList<>();

    /** One setting: the name on the left; a sliding switch or the current value on the right. */
    private final class Row extends AbstractButton {
        private final BooleanSupplier on;
        private final Runnable change;
        private final Supplier<Component> text;
        private final int order;
        private float knob;
        private Component label;

        private Row(int x, int y, int width, int order, Object unused, BooleanSupplier on, Runnable change, Supplier<Component> text) {
            super(x, y, width, ROW, text.get());
            this.on = on;
            this.change = change;
            this.text = text;
            this.order = order;
            this.knob = on != null && on.getAsBoolean() ? 1 : 0;
        }

        private Row hint(Component hint) {
            setTooltip(Tooltip.create(hint));
            return this;
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }

        @Override
        public void onPress(InputWithModifiers input) {
            change.run();
            setMessage(text.get());
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            float arrive = Mth.clamp((Util.getMillis() - opened - order * 45L) / 260F, 0F, 1F);
            arrive = 1 - (1 - arrive) * (1 - arrive);
            if (arrive <= 0) {
                return;
            }
            int slide = Math.round((1 - arrive) * 14);
            int alpha = (int) (255 * arrive) << 24;
            int x = getX() + slide;
            int y = getY();
            boolean hover = isHoveredOrFocused();
            Ui.round(g, x, y, getWidth(), ROW - 2, 5, (hover ? CYAN : LINE) & 0x00FFFFFF | alpha);
            Ui.shade(g, x + 1, y + 1, getWidth() - 2, ROW - 4, 4, (hover ? 0xFF222A3B : 0xFF1D2331) & 0x00FFFFFF | alpha,
                    CARD & 0x00FFFFFF | alpha);
            Font font = Minecraft.getInstance().font;
            String full = getMessage().getString();
            int cut = full.lastIndexOf(": ");
            String name = cut > 0 ? full.substring(0, cut) : full;
            String value = cut > 0 ? full.substring(cut + 2) : "";
            int color = (hover ? TEXT : 0xFFC4CCDA) & 0x00FFFFFF | alpha;
            g.text(font, name, x + 8, y + 5, color, false);
            if (on != null) {
                knob += ((on.getAsBoolean() ? 1 : 0) - knob) * 0.3F;
                int sx = x + getWidth() - 34;
                int track = mixColor(0xFF2B3243, 0xFF1E7E96, knob);
                Ui.round(g, sx, y + 3, 26, 12, 6, track & 0x00FFFFFF | alpha);
                if (knob > 0.5F) {
                    Ui.round(g, sx - 1, y + 2, 28, 14, 7, CYAN & 0x00FFFFFF | (int) (60 * knob * arrive) << 24);
                }
                int kx = sx + 2 + Math.round(knob * 14);
                Ui.round(g, kx, y + 5, 8, 8, 4, mixColor(0xFFB6BECC, 0xFFFFFFFF, knob) & 0x00FFFFFF | alpha);
            } else if (!value.isEmpty()) {
                int vw = font.width(value);
                int cx = x + getWidth() - vw - 18;
                Ui.round(g, cx, y + 2, vw + 12, 14, 6, 0xFF0D1018 & 0x00FFFFFF | alpha);
                g.text(font, value, cx + 6, y + 5, (hover ? CYAN : 0xFFA9E8FA) & 0x00FFFFFF | alpha, false);
            }
        }
    }

    private static int mixColor(int a, int b, float t) {
        int out = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int from = a >>> shift & 255;
            out |= Math.round(from + ((b >>> shift & 255) - from) * t) << shift;
        }
        return out;
    }

    private static Supplier<Component> popup() {
        return () -> Component.translatable("screen.musicxcst.settings.popup", Component.translatable(
                "screen.musicxcst.settings.popup." + ClientSettings.nowPlaying().name().toLowerCase(Locale.ROOT)));
    }

    private static Supplier<Component> style() {
        return () -> Component.translatable("screen.musicxcst.settings.style", Component.translatable(
                "screen.musicxcst.settings.style." + ClientSettings.popupStyle().name().toLowerCase(Locale.ROOT)));
    }

    private static Supplier<Component> bar() {
        return () -> Component.translatable("screen.musicxcst.settings.bar",
                ClientSettings.popupBar() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private static Supplier<Component> shake() {
        return () -> Component.translatable("screen.musicxcst.settings.shake",
                ClientSettings.bassShake() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private static Supplier<Component> notes() {
        return () -> Component.translatable("screen.musicxcst.settings.notes",
                ClientSettings.noteEffects() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private static Supplier<Component> filmSize() {
        return () -> {
            int[] size = ClientSettings.filmDimensions();
            return Component.translatable("screen.musicxcst.settings.film_size", size[1] + "p (" + size[0] + " x " + size[1] + ")");
        };
    }

    private static Supplier<Component> filmRate() {
        return () -> Component.translatable("screen.musicxcst.settings.film_rate", ClientSettings.filmFps());
    }

    private static Supplier<Component> design() {
        return () -> Component.translatable("screen.musicxcst.settings.design", Component.translatable(
                ClientSettings.modern() ? "screen.musicxcst.settings.design.modern" : "screen.musicxcst.settings.design.drawn"));
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int left = (width - WIDTH) / 2;
        float arrive = Mth.clamp((Util.getMillis() - opened) / 320F, 0F, 1F);
        int lift = Math.round((1 - arrive * (2 - arrive)) * 10);
        int y = top + lift;
        Ui.round(g, left - 2, y - 1, WIDTH + 4, height2 + 6, 11, 0x33000000);
        Ui.shade(g, left, y, WIDTH, height2, 9, 0xFF39435A, 0xFF1A1F2B);
        Ui.shade(g, left + 1, y + 1, WIDTH - 2, height2 - 2, 8, 0xFF141824, 0xFF0C0F16);
        // the header: the title and a little equalizer that always moves
        g.text(font, title, left + 14, y + 12, TEXT, false);
        g.text(font, Component.translatable("screen.musicxcst.settings.sub"), left + 14, y + 25, FAINT, false);
        long time = Util.getMillis();
        for (int i = 0; i < 18; i++) {
            int h = 3 + (int) (13 * Math.abs(Math.sin(time / (260.0 + i * 31 % 140) + i * 0.9)));
            int bx = left + WIDTH - 14 - (18 - i) * 5;
            g.fill(bx, y + 26 - h, bx + 3, y + 26, (i % 2 == 0 ? CYAN : 0xFFFF5FA8) & 0x00FFFFFF | 0xC0000000);
        }
        g.fill(left + 12, y + 38, left + WIDTH - 12, y + 39, LINE);
        for (Object[] section : sections) {
            int sy = (Integer) section[0] + lift;
            int sx = (Integer) section[2];
            g.text(font, (String) section[1], sx + 2, sy + 2, 0xFFE0A84A, false);
            g.fill(sx + 2 + font.width((String) section[1]) + 6, sy + 6, sx + (Integer) section[3], sy + 7, 0xFF232B3B);
        }
    }
}
