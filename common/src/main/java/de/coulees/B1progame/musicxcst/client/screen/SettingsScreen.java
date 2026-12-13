package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.client.ClientSettings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** This player's choices, opened from the mod list (NeoForge "Config", or Mod Menu on Fabric). */
public final class SettingsScreen extends Screen {
    private static final int WIDTH = 220;
    private static final int HEIGHT = 150;

    private final Screen parent;

    public SettingsScreen(Screen parent) {
        super(Component.translatable("screen.musicxcst.settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2 + 10;
        int top = (height - HEIGHT) / 2;
        addRenderableWidget(new Ui.Button(left, top + 24, WIDTH - 20, 20, popup(), button -> {
            ClientSettings.cycleNowPlaying();
            button.setMessage(popup());
        }));
        addRenderableWidget(new Ui.Button(left, top + 48, WIDTH - 20, 20, style(), button -> {
            ClientSettings.togglePopupStyle();
            button.setMessage(style());
        }));
        addRenderableWidget(new Ui.Button(left, top + 72, WIDTH - 20, 20, bar(), button -> {
            ClientSettings.togglePopupBar();
            button.setMessage(bar());
        }));
        addRenderableWidget(new Ui.Button(left, top + 96, WIDTH - 20, 20, design(), button -> {
            ClientSettings.toggleStyle();
            button.setMessage(design());
        }));
        addRenderableWidget(new Ui.Button(left, top + HEIGHT - 28, WIDTH - 20, 20, CommonComponents.GUI_DONE,
                button -> onClose()).primary());
    }

    private static Component popup() {
        return Component.translatable("screen.musicxcst.settings.popup", Component.translatable(
                "screen.musicxcst.settings.popup." + ClientSettings.nowPlaying().name().toLowerCase(Locale.ROOT)));
    }

    private static Component style() {
        return Component.translatable("screen.musicxcst.settings.style", Component.translatable(
                "screen.musicxcst.settings.style." + ClientSettings.popupStyle().name().toLowerCase(Locale.ROOT)));
    }

    private static Component bar() {
        return Component.translatable("screen.musicxcst.settings.bar",
                ClientSettings.popupBar() ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private static Component design() {
        return Component.translatable("screen.musicxcst.settings.design", Component.translatable(
                ClientSettings.modern() ? "screen.musicxcst.settings.design.modern" : "screen.musicxcst.settings.design.drawn"));
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        Ui.panel(graphics, left, top, WIDTH, HEIGHT);
        graphics.text(font, title, left + 10, top + 10, Ui.text(), false);
    }
}
