package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.client.ClientFfmpeg;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Downloads FFmpeg to this computer. Closing the screen does not stop the download. */
public final class FfmpegScreen extends Screen {
    private static final int WIDTH = 220;
    private static final int HEIGHT = 130;

    private final Screen parent;
    private Ui.Button download;

    public FfmpegScreen(Screen parent) {
        super(Component.translatable("screen.musicxcst.ffmpeg.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        download = addRenderableWidget(new Ui.Button(left + 10, top + HEIGHT - 28, 98, 20, Component.empty(), button -> {
            if (ClientFfmpeg.installing()) {
                ClientFfmpeg.cancel();
            } else {
                ClientFfmpeg.install();
            }
        }).primary());
        addRenderableWidget(new Ui.Button(left + 112, top + HEIGHT - 28, 98, 20, CommonComponents.GUI_BACK, button -> onClose()));
        tick();
    }

    @Override
    public void tick() {
        download.active = ClientFfmpeg.canDownload();
        download.setMessage(Component.translatable(ClientFfmpeg.installing()
                ? "gui.cancel" : "screen.musicxcst.ffmpeg.download"));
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
        graphics.textWithWordWrap(font, Component.translatable(ClientFfmpeg.canDownload()
                        ? "screen.musicxcst.ffmpeg.why" : "screen.musicxcst.ffmpeg.manual"),
                left + 10, top + 26, WIDTH - 20, Ui.faint(), false);
        graphics.textWithWordWrap(font, ClientFfmpeg.status(), left + 10, top + 66, WIDTH - 20, Ui.text(), false);
        if (ClientFfmpeg.installing()) {
            Ui.bar(graphics, left + 10, top + 88, WIDTH - 20, 7, ClientFfmpeg.progress());
        }
    }
}
