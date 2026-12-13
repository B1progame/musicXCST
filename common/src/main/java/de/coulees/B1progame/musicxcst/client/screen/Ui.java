package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.client.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntFunction;

/**
 * The two looks of the mod's screens: the hand drawn wooden one (the default, its screens use the drawn
 * textures) and "modern", a rounded jukebox cabinet. This class draws what has no texture of its own.
 */
public final class Ui {
    private Ui() {
    }

    public static boolean modern() {
        return ClientSettings.modern();
    }

    public static int text() {
        return modern() ? 0xFFF4EADB : 0xFFF2DDC4;
    }

    public static int faint() {
        return modern() ? 0xFFB7A48E : 0xFFC9A283;
    }

    public static final int ACCENT = 0xFFE0A84A;

    /** A filled rectangle with round corners of radius {@code r}. */
    public static void round(GuiGraphicsExtractor g, int x, int y, int width, int height, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(width, height) / 2));
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
            g.fill(x + inset, y + height - row - 1, x + width - inset, y + height - row, color);
        }
        g.fill(x, y + r, x + width, y + height - r, color);
    }

    public static void panel(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        if (modern()) {
            round(g, x + 1, y + 3, width, height, 7, 0x60000000);
            round(g, x, y, width, height, 7, 0xFF6B4A30);
            round(g, x + 1, y + 1, width - 2, height - 2, 6, 0xFF2A1D16);
            round(g, x + 3, y + 3, width - 6, height - 6, 5, 0xFF231913);
        } else {
            wood(g, x, y, width, height);
        }
    }

    /** The checkered wood of the drawn screens, for the boxes that have no texture. */
    private static void wood(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        round(g, x, y, width, height, 2, 0xFF1C0F09);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF92593C);
        g.fill(x + 3, y + 3, x + width - 1, y + height - 1, 0xFF6E5A52);
        g.fill(x + 3, y + 3, x + width - 3, y + height - 3, 0xFF5A3320);
        for (int row = y + 3; row < y + height - 3; row += 4) {
            for (int column = x + 3 + (row - y - 3) / 4 % 2 * 4; column < x + width - 3; column += 8) {
                g.fill(column, row, Math.min(column + 4, x + width - 3), Math.min(row + 4, y + height - 3), 0xFF45291B);
            }
        }
    }

    /** A sunken area: inventory slots, the preview box, bars. */
    public static void well(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        if (modern()) {
            round(g, x, y, width, height, 3, 0xFF4A3425);
            round(g, x + 1, y + 1, width - 2, height - 2, 2, 0xFF150E0A);
        } else {
            g.fill(x, y, x + width, y + height, 0xFF373737);
            g.fill(x + 1, y + 1, x + width, y + height, 0xFFFFFFFF);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF8B8B8B);
        }
    }

    public static void slot(GuiGraphicsExtractor g, int x, int y) {
        well(g, x - 1, y - 1, 18, 18);
    }

    public static void bar(GuiGraphicsExtractor g, int x, int y, int width, int height, double fraction) {
        round(g, x, y, width, height, height / 2, modern() ? 0xFF120C09 : 0xFF373737);
        int filled = (int) Math.round(width * Math.max(0, Math.min(1, fraction)));
        if (filled > 0) {
            round(g, x, y, Math.max(height, filled), height, height / 2, modern() ? ACCENT : 0xFF59B84A);
        }
    }

    public static void label(GuiGraphicsExtractor g, Font font, String value, int x, int y, int maxWidth, int color) {
        if (font.width(value) > maxWidth) {
            value = font.plainSubstrByWidth(value, maxWidth - font.width("…")) + "…";
        }
        g.text(font, value, x, y, color, false);
    }

    private static void face(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean hover, boolean active,
                             boolean primary) {
        if (modern()) {
            int border = hover && active ? ACCENT : primary && active ? 0xFF7FD69B : 0xFF5C412E;
            int fill = !active ? 0xFF2C211A : primary ? (hover ? 0xFF3F9A62 : 0xFF327D50) : hover ? 0xFF5A4233 : 0xFF453226;
            round(g, x, y, width, height, 4, border);
            round(g, x + 1, y + 1, width - 2, height - 2, 3, fill);
        } else {
            g.fill(x, y, x + width, y + height, 0xFF000000);
            int fill = !active ? 0xFF4F3B30 : primary ? (hover ? 0xFF638A19 : 0xFF4C6912) : hover ? 0xFFAD7350 : 0xFF8F5C40;
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, active ? 0xFF8A807C : 0xFF5A4E48);
            g.fill(x + 2, y + 2, x + width - 1, y + height - 1, 0xFF3A2317);
            g.fill(x + 2, y + 2, x + width - 2, y + height - 2, fill);
        }
    }

    /** A button in the current style. */
    public static class Button extends AbstractButton {
        private final Consumer<Button> action;
        private boolean primary;
        private boolean bare;

        public Button(int x, int y, int width, int height, Component label, Consumer<Button> action) {
            super(x, y, width, height, label);
            this.action = action;
        }

        public Button primary() {
            primary = true;
            return this;
        }

        /** For a spot the drawn texture already shows as a button: only the label and a light on hover. */
        public Button bare() {
            bare = true;
            return this;
        }

        public Button tip(Component tip) {
            setTooltip(Tooltip.create(tip));
            return this;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            action.accept(this);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            if (!bare) {
                face(g, getX(), getY(), getWidth(), getHeight(), isHoveredOrFocused(), active, primary);
            } else if (isHoveredOrFocused() && active) {
                g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0x38FFFFFF);
            }
            Font font = Minecraft.getInstance().font;
            String value = getMessage().getString();
            int room = getWidth() - 6;
            if (font.width(value) > room) {
                value = font.plainSubstrByWidth(value, room);
            }
            g.text(font, value, getX() + (getWidth() - font.width(value)) / 2, getY() + (getHeight() - 8) / 2,
                    active ? 0xFFFFFFFF : 0xFF9A9A9A, true);
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** A 0 to 100 slider in the current style; reports while dragging. */
    public static class Slider extends AbstractSliderButton {
        private final IntFunction<Component> label;
        private final DoubleConsumer changed;

        public Slider(int x, int y, int width, int height, double start, IntFunction<Component> label, DoubleConsumer changed) {
            super(x, y, width, height, Component.empty(), start);
            this.label = label;
            this.changed = changed;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(label.apply((int) Math.round(value * 100)));
        }

        @Override
        protected void applyValue() {
            changed.accept(value);
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            well(g, getX(), getY(), getWidth(), getHeight());
            int filled = (int) (value * (getWidth() - 8));
            round(g, getX() + 2, getY() + 2, filled + 4, getHeight() - 4, 2, modern() ? 0xFF6B4A30 : 0xFF4C6912);
            round(g, getX() + 1 + filled, getY() + 1, 6, getHeight() - 2, 2, isHoveredOrFocused() ? 0xFFFFFFFF : modern() ? ACCENT : 0xFFD8D8D8);
            Font font = Minecraft.getInstance().font;
            g.text(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2,
                    getY() + (getHeight() - 8) / 2, 0xFFFFFFFF, true);
        }
    }
}
