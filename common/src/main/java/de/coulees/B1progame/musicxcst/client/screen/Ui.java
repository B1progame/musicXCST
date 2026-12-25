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

    /** A rounded rectangle that fades from the top colour to the bottom one. */
    public static void shade(GuiGraphicsExtractor g, int x, int y, int width, int height, int r, int top, int bottom) {
        r = Math.max(0, Math.min(r, Math.min(width, height) / 2));
        for (int row = 0; row < height; row++) {
            int edge = Math.min(row, height - 1 - row);
            int inset = 0;
            if (edge < r) {
                double dy = r - edge - 0.5;
                inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            }
            g.fill(x + inset, y + row, x + width - inset, y + row + 1, mix(top, bottom, height <= 1 ? 0 : row / (float) (height - 1)));
        }
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = a >>> shift & 255;
            out |= Math.round(from + ((b >>> shift & 255) - from) * t) << shift;
        }
        return out;
    }

    public static void panel(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        if (modern()) {
            // a soft shadow, a brass rim lit from above, and dark wood that gets deeper towards the bottom
            round(g, x - 3, y, width + 6, height + 7, 11, 0x22000000);
            round(g, x - 1, y + 2, width + 2, height + 3, 9, 0x44000000);
            shade(g, x, y, width, height, 8, 0xFFC9975C, 0xFF4A3021);
            shade(g, x + 1, y + 1, width - 2, height - 2, 7, 0xFF3A2619, 0xFF180F0A);
            shade(g, x + 3, y + 3, width - 6, height - 6, 5, 0xFF2E1F16, 0xFF1B120C);
            // a small gold mark in the middle of the top edge
            g.fill(x + width / 2 - 22, y + 1, x + width / 2 + 22, y + 2, 0x66FFD98F);
            g.fill(x + width / 2 - 12, y + 1, x + width / 2 + 12, y + 2, 0xFFFFD98F);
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
            shade(g, x, y, width, height, 3, 0xFF2A1B11, 0xFF6A4A33);
            shade(g, x + 1, y + 1, width - 2, height - 2, 2, 0xFF0C0705, 0xFF1C130D);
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
        round(g, x, y, width, height, height / 2, modern() ? 0xFF0E0906 : 0xFF373737);
        int filled = (int) Math.round(width * Math.max(0, Math.min(1, fraction)));
        if (filled > 0) {
            if (modern()) {
                shade(g, x, y, Math.max(height, filled), height, height / 2, 0xFFFFE0A0, 0xFFC07F2A);
                if (filled < width) {
                    g.fill(x + Math.max(height, filled) - 2, y - 1, x + Math.max(height, filled), y + height + 1, 0x66FFF3D0);
                }
            } else {
                round(g, x, y, Math.max(height, filled), height, height / 2, 0xFF59B84A);
            }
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
            int border = hover && active ? 0xFFFFCB72 : primary && active ? 0xFF8FE3AB : 0xFF6B4C35;
            int top = !active ? 0xFF2F231B : primary ? (hover ? 0xFF52BD7C : 0xFF3E9A62) : hover ? 0xFF7A5A43 : 0xFF584031;
            int bottom = !active ? 0xFF261C16 : primary ? (hover ? 0xFF2F7A4C : 0xFF24603B) : hover ? 0xFF4E382A : 0xFF37271D;
            if (hover && active) {
                round(g, x - 1, y - 1, width + 2, height + 2, 5, primary ? 0x5573E6A0 : 0x55FFC45E);
            } else if (active) {
                round(g, x, y + 1, width, height, 4, 0x55000000);
            }
            round(g, x, y, width, height, 4, border);
            shade(g, x + 1, y + 1, width - 2, height - 2, 3, top, bottom);
            if (active) {
                g.fill(x + 3, y + 1, x + width - 3, y + 2, 0x38FFFFFF);
            }
        } else {
            g.fill(x, y, x + width, y + height, 0xFF000000);
            int fill = !active ? 0xFF4F3B30 : primary ? (hover ? 0xFF638A19 : 0xFF4C6912) : hover ? 0xFFAD7350 : 0xFF8F5C40;
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, active ? 0xFF8A807C : 0xFF5A4E48);
            g.fill(x + 2, y + 2, x + width - 1, y + height - 1, 0xFF3A2317);
            g.fill(x + 2, y + 2, x + width - 2, y + height - 2, fill);
        }
    }

    /** A symbol drawn around the given centre. */
    public interface Icon {
        void draw(GuiGraphicsExtractor g, int centerX, int centerY);
    }

    public static final Icon PLAY = (g, x, y) -> triangle(g, x - 2, y, 1);
    public static final Icon PAUSE = (g, x, y) -> {
        g.fill(x - 3, y - 4, x - 1, y + 4, 0xFFFFFFFF);
        g.fill(x + 1, y - 4, x + 3, y + 4, 0xFFFFFFFF);
    };
    public static final Icon NEXT = (g, x, y) -> {
        triangle(g, x - 3, y, 1);
        g.fill(x + 2, y - 4, x + 4, y + 4, 0xFFFFFFFF);
    };
    public static final Icon PREVIOUS = (g, x, y) -> {
        triangle(g, x + 2, y, -1);
        g.fill(x - 4, y - 4, x - 2, y + 4, 0xFFFFFFFF);
    };

    /** Four columns of pixels, from eight high to two, pointing right (1) or left (-1). */
    private static void triangle(GuiGraphicsExtractor g, int x, int y, int way) {
        for (int i = 0; i < 4; i++) {
            int column = way > 0 ? x + i : x - i - 1;
            g.fill(column, y - 4 + i, column + 1, y + 4 - i, 0xFFFFFFFF);
        }
    }

    /** A button in the current style. */
    public static class Button extends AbstractButton {
        private final Consumer<Button> action;
        private boolean primary;
        private boolean bare;
        private Icon icon;
        /** A list row: a record with this label colour and the text beside it. */
        private int record;

        public Button record(int color) {
            record = color;
            return this;
        }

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

        /** A drawn symbol in place of the label, which is then only read out. */
        public Button icon(Icon icon) {
            this.icon = icon;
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
            if (icon != null) {
                icon.draw(g, getX() + getWidth() / 2, getY() + getHeight() / 2);
                return;
            }
            Font font = Minecraft.getInstance().font;
            String value = getMessage().getString();
            if (record != 0) {
                int cy = getY() + getHeight() / 2;
                round(g, getX() + 4, cy - 5, 10, 10, 5, 0xFF101014);
                round(g, getX() + 7, cy - 2, 4, 4, 2, record);
                g.text(font, value, getX() + 19, cy - 4, 0xFFFFFFFF, true);
                return;
            }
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
            if (modern()) {
                shade(g, getX() + 2, getY() + 2, filled + 4, getHeight() - 4, 2, 0xFFA8763E, 0xFF5E3D22);
                shade(g, getX() + 1 + filled, getY(), 6, getHeight(), 3, 0xFFFFF0CC, isHoveredOrFocused() ? 0xFFFFCB72 : 0xFFC9842C);
            } else {
                round(g, getX() + 2, getY() + 2, filled + 4, getHeight() - 4, 2, 0xFF4C6912);
                round(g, getX() + 1 + filled, getY() + 1, 6, getHeight() - 2, 2, isHoveredOrFocused() ? 0xFFFFFFFF : 0xFFD8D8D8);
            }
            Font font = Minecraft.getInstance().font;
            g.text(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2,
                    getY() + (getHeight() - 8) / 2, 0xFFFFFFFF, true);
        }
    }
}
