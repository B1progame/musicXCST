package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.ClientFfmpeg;
import de.coulees.B1progame.musicxcst.client.ClientMusic;
import de.coulees.B1progame.musicxcst.client.ClientSettings;
import de.coulees.B1progame.musicxcst.client.DiscArt;
import de.coulees.B1progame.musicxcst.client.FileDialog;
import de.coulees.B1progame.musicxcst.client.Uploads;
import de.coulees.B1progame.musicxcst.client.WebEditor;
import de.coulees.B1progame.musicxcst.core.Pictures;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.menu.CdWriterMenu;
import de.coulees.B1progame.musicxcst.mixin.client.SlotAccessor;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class CdWriterScreen extends AbstractContainerScreen<CdWriterMenu> {
    private static final int WIDTH = 276;
    private static final int HEIGHT = 238;
    private static final int[] COLORS = {0xC93A3A, 0xE8862E, 0xF2D13B, 0x59B84A, 0x2F8F86, 0x3B73D8, 0x7B4FD0, 0xD454B5, 0xF2F2F2, 0x333333};
    private static final List<String> AUDIO = List.of("mp3", "mp4", "wav", "ogg", "flac", "m4a", "aac", "webm", "avi");
    private static final List<String> IMAGES = List.of("png", "jpg", "jpeg", "gif", "bmp");

    // The drawn screen: the player's own textures, and where its boxes are.
    private static final int DRAWN_HEIGHT = 166;
    private static final Identifier DRAWN = gui("cd_writer");
    private static final Identifier DRAWN_PANEL = gui("texture_editor_with_link_placement");
    private static final Identifier DRAWN_FOLDER = gui("explorer_button");
    private static final Identifier DRAWN_PRINT = gui("print_button_with_name");
    private static final int[] SWATCHES = {0xFF0000, 0xFCFF00, 0x15FF00, 0xDF00FF, 0x4400FF, 0x3A4246};

    // What the player has chosen; kept while the screen is closed so nothing is lost.
    private static String name = "";
    private static Path songFile;
    private static Packets.Song ownSong;
    private static byte[] art;
    private static int color = 0x3B73D8;
    private static int style = DiscData.VINYL;

    private final Identifier[] artLayers = new Identifier[3];
    private final int[] artSizes = new int[3];
    private EditBox nameBox;
    private EditBox colorBox;
    private Ui.Button writeButton;
    private Ui.Button ownButton;
    private Component status = Component.empty();
    private boolean confirmReplace;

    public CdWriterScreen(CdWriterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    private static Identifier gui(String name) {
        return Musicxcst.id("textures/gui/" + name + ".png");
    }

    @Override
    protected void init() {
        super.init();
        placeSlots();
        if (Ui.modern()) {
            initModern();
        } else {
            initDrawn();
        }
        setArt(art);
    }

    /** Each style has its slots in other places; the menu itself only knows their numbers. */
    private void placeSlots() {
        boolean modern = Ui.modern();
        if (!modern) {
            topPos = (height - DRAWN_HEIGHT) / 2;
            // room for the buttons beside the drawing
            leftPos = Math.max(leftPos, 42);
        }
        for (int i = 0; i < menu.slots.size(); i++) {
            int x;
            int y;
            if (i == CdWriterMenu.INPUT_SLOT) {
                x = modern ? 58 : 200;
                y = modern ? 125 : 11;
            } else if (i == CdWriterMenu.OUTPUT_SLOT) {
                x = modern ? 202 : 243;
                y = modern ? 125 : 57;
            } else {
                int index = i - 2;
                x = (modern ? 58 : 108) + index % 9 * 18;
                y = index < 27 ? (modern ? 158 : 84) + index / 9 * 18 : modern ? 216 : 142;
            }
            SlotAccessor slot = (SlotAccessor) menu.slots.get(i);
            slot.musicxcst$setX(x);
            slot.musicxcst$setY(y);
        }
    }

    private Ui.Button styleButton(int x, int y, int width) {
        return addRenderableWidget(new Ui.Button(x, y, width, 14, JukeboxScreen.styleLabel(), button -> {
            ClientSettings.toggleStyle();
            rebuildWidgets();
        }).tip(Component.translatable("screen.musicxcst.style.tip")));
    }

    private void initDrawn() {
        nameBox = addRenderableWidget(box(16, 15, 162, name, 64, text("name")));
        nameBox.setHint(text("name"));
        nameBox.setResponder(value -> name = value);
        nameBox.setTextColor(0xFF2A1A10);
        nameBox.setTextShadow(false);
        colorBox = addRenderableWidget(box(18, 138, 66, hex(color), 7, text("hex")));
        colorBox.setTextColor(0xFF202020);
        colorBox.setTextShadow(false);
        colorBox.setResponder(value -> {
            int parsed = DiscData.rgb(value, -1);
            if (parsed >= 0) {
                color = parsed;
            }
        });

        // the second field and the folder next to it both choose the song
        spot(13, 37, 165, 16, "choose", button -> FileDialog.open(AUDIO, this::useFile));
        spot(180, 35, 20, 20, "choose", button -> FileDialog.open(AUDIO, this::useFile));
        writeButton = spot(237, 41, 29, 8, "write", button -> write());
        // on the drawn panel: preview, WEB and the import arrow
        spot(18, 80, 33, 33, "look" + style, button -> {
            style = (style + 1) % 3;
            rebuildWidgets();
        });
        spot(65, 115, 28, 11, "web", button -> openEditor());
        spot(83, 127, 11, 11, "picture", button -> FileDialog.open(IMAGES, this::usePicture));
        addRenderableWidget(new Ui.Button(leftPos + 44, topPos + 74, 8, 8, Component.literal("x"),
                button -> setArt(null)).tip(text("clear.tip")));

        styleButton(leftPos + WIDTH - 56, topPos - 16, 56);
        for (int look = DiscData.RETRO; look <= DiscData.PICTURE; look++) {
            addRenderableWidget(new LookCard(leftPos - 38, topPos + 8 + look * 36, look));
        }
        ownButton = addRenderableWidget(new Ui.Button(leftPos - 42, topPos + 118, 38, 14, text("songs"),
                button -> nextOwnSong()).tip(text("mine")));
        ownButton.active = !ClientMusic.songs().isEmpty();
    }

    /** A clickable place on the drawn textures. */
    private Ui.Button spot(int x, int y, int width, int height, String tip, Consumer<Ui.Button> action) {
        return addRenderableWidget(new Ui.Button(leftPos + x, topPos + y, width, height, Component.empty(), action)
                .bare().tip(text(tip)));
    }

    private void initModern() {
        nameBox = addRenderableWidget(box(14, 24, 144, name, 64, text("name")));
        nameBox.setHint(text("name"));
        nameBox.setResponder(value -> name = value);

        styleButton(leftPos + 208, topPos + 5, 60);
        addRenderableWidget(new Ui.Button(leftPos + 10, topPos + 40, 74, 16, text("choose"),
                button -> FileDialog.open(AUDIO, this::useFile)));
        ownButton = addRenderableWidget(new Ui.Button(leftPos + 88, topPos + 40, 74, 16, text("mine"), button -> nextOwnSong()));
        ownButton.active = !ClientMusic.songs().isEmpty();

        addRenderableWidget(new Ui.Button(leftPos + 10, topPos + 71, 74, 16, text("picture"),
                button -> FileDialog.open(IMAGES, this::usePicture)).tip(text("picture.tip")));
        addRenderableWidget(new Ui.Button(leftPos + 88, topPos + 71, 52, 16, text("editor"), button -> openEditor())
                .tip(text("editor.tip")));
        addRenderableWidget(new Ui.Button(leftPos + 144, topPos + 71, 18, 16, Component.literal("x"),
                button -> setArt(null)).tip(text("clear.tip")));

        colorBox = addRenderableWidget(box(92, 96, 66, hex(color), 7, text("color")));
        colorBox.setResponder(value -> {
            int parsed = DiscData.rgb(value, -1);
            if (parsed >= 0) {
                color = parsed;
            }
        });

        for (int look = DiscData.RETRO; look <= DiscData.PICTURE; look++) {
            addRenderableWidget(new LookCard(leftPos + 171 + look * 33, topPos + 86, look));
        }
        writeButton = addRenderableWidget(new Ui.Button(leftPos + 84, topPos + 124, 108, 18, text("write"), button -> write()).primary());
    }

    /** A text box that fits the current style; {@code x, y} is where its frame starts. */
    private EditBox box(int x, int y, int width, String value, int length, Component narration) {
        EditBox box = new EditBox(font, leftPos + x, topPos + y + 1, width, 10, narration);
        box.setBordered(false);
        box.setMaxLength(length);
        box.setValue(value);
        return box;
    }

    /** One of the three looks, drawn as it will be. */
    private final class LookCard extends Ui.Button {
        private final int look;

        private LookCard(int x, int y, int look) {
            super(x, y, 30, 34, Component.empty(), button -> style = look);
            this.look = look;
            tip(text("look" + look));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            boolean chosen = style == look;
            Ui.round(g, getX(), getY(), getWidth(), getHeight(), 4,
                    chosen ? Ui.ACCENT : isHoveredOrFocused() ? 0xFFFFFFFF : Ui.modern() ? 0xFF5C412E : 0xFF373737);
            int inner = chosen ? 2 : 1;
            Ui.round(g, getX() + inner, getY() + inner, getWidth() - inner * 2, getHeight() - inner * 2, 3,
                    Ui.modern() ? 0xFF150E0A : 0xFF8B8B8B);
            disc(g, getX() + 1, getY() + 1, 28, look);
            String letter = String.valueOf((char) ('A' + look));
            g.text(font, letter, getX() + (getWidth() - font.width(letter)) / 2, getY() + 24, 0xFFFFFFFF, true);
        }
    }

    /** The disc as the item will look, from the same textures the item uses. */
    private void disc(GuiGraphicsExtractor g, int x, int y, int size, int look) {
        boolean hasArt = art != null && artLayers[look] != null;
        if (look == DiscData.PICTURE && hasArt) {
            g.blit(RenderPipelines.GUI_TEXTURED, artLayers[look], x, y, 0, 0, size, size,
                    artSizes[look], artSizes[look], artSizes[look], artSizes[look]);
            return;
        }
        String base = look == DiscData.RETRO ? "blueprint_cd_retro" : "blueprint_cd";
        int pixels = look == DiscData.RETRO ? 16 : 32;
        g.blit(RenderPipelines.GUI_TEXTURED, Musicxcst.id("textures/item/" + base + ".png"), x, y, 0, 0, size, size,
                pixels, pixels, pixels, pixels);
        g.blit(RenderPipelines.GUI_TEXTURED, Musicxcst.id("textures/item/" + base + "_label.png"), x, y, 0, 0, size, size,
                pixels, pixels, pixels, pixels, 0xFF000000 | color);
        if (hasArt) {
            g.blit(RenderPipelines.GUI_TEXTURED, artLayers[look], x, y, 0, 0, size, size,
                    artSizes[look], artSizes[look], artSizes[look], artSizes[look]);
        }
    }

    private void write() {
        if (name.isBlank() || songFile == null && ownSong == null) {
            status = text("need_song");
            return;
        }
        boolean replace = confirmReplace;
        confirmReplace = false;
        Uploads.write(new Uploads.Disc(menu.pos(), name.strip(), hex(color), songFile,
                songFile == null ? ownSong.hash() : "", art, replace, style), report -> status = report);
    }

    public void result(Packets.WriteResult result) {
        status = Component.translatable(result.message());
        confirmReplace = result.limitReached();
        if (result.ok()) {
            name = "";
            songFile = null;
            ownSong = null;
            nameBox.setValue("");
            setArt(null);
        }
    }

    public void songsChanged() {
        if (ownButton != null) {
            ownButton.active = !ClientMusic.songs().isEmpty();
        }
    }

    private void nextOwnSong() {
        List<Packets.Song> songs = ClientMusic.songs();
        if (songs.isEmpty()) {
            return;
        }
        ownSong = songs.get((songs.indexOf(ownSong) + 1) % songs.size());
        songFile = null;
        nameBox.setValue(ownSong.name());
    }

    private void useFile(Path file) {
        songFile = file;
        ownSong = null;
        String fileName = file.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String guess = dot > 0 ? fileName.substring(0, dot) : fileName;
        if (name.isBlank()) {
            nameBox.setValue(guess.substring(0, Math.min(64, guess.length())));
        }
        boolean ogg = "ogg".equalsIgnoreCase(fileName.substring(dot + 1));
        Util.nonCriticalIoPool().execute(() -> {
            boolean ready = ogg || ClientFfmpeg.find().isPresent();
            minecraft.execute(() -> {
                if (ready) {
                    // converted now, so that Write is quick
                    Uploads.warm(file);
                } else {
                    // say now that FFmpeg is missing, not after pressing Write
                    minecraft.setScreenAndShow(new FfmpegScreen(this));
                }
            });
        });
    }

    private void usePicture(Path file) {
        Util.nonCriticalIoPool().execute(() -> {
            try {
                byte[] png = Pictures.squarePng(file);
                minecraft.execute(() -> {
                    style = DiscData.PICTURE;
                    setArt(png);
                });
            } catch (IOException exception) {
                minecraft.execute(() -> status = text("bad_picture"));
            }
        });
    }

    private void openEditor() {
        try {
            WebEditor.open(name, hex(color), art, style, (png, look) -> {
                style = look;
                setArt(png);
            });
            status = text("editor.open");
        } catch (IOException exception) {
            status = Component.literal(exception.getMessage());
        }
    }

    /** Shapes the previews off the game thread; a 2048 px picture would stutter otherwise. */
    private void setArt(byte[] png) {
        art = png;
        artLayers[0] = artLayers[1] = artLayers[2] = null;
        if (png == null) {
            return;
        }
        Util.nonCriticalIoPool().execute(() -> {
            try {
                DiscArt.Picture[] pictures = DiscArt.previews(png);
                minecraft.execute(() -> {
                    if (art != png) {
                        return;
                    }
                    for (int look = 0; look < pictures.length; look++) {
                        artLayers[look] = DiscArt.register("preview_" + look, pictures[look]);
                        artSizes[look] = pictures[look].size();
                    }
                });
            } catch (IOException exception) {
                minecraft.execute(() -> {
                    art = null;
                    status = text("bad_picture");
                });
            }
        });
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        for (Path path : paths) {
            String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
            String extension = fileName.substring(fileName.lastIndexOf('.') + 1);
            if (AUDIO.contains(extension)) {
                useFile(path);
            } else if (IMAGES.contains(extension)) {
                usePicture(path);
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        if (!Ui.modern()) {
            drawn(g);
            return;
        }
        Ui.panel(g, leftPos, topPos, WIDTH, HEIGHT);
        Ui.well(g, leftPos + 10, topPos + 20, 152, 17);
        Ui.well(g, leftPos + 88, topPos + 92, 74, 17);
        Ui.well(g, leftPos + 171, topPos + 22, 96, 60);
        disc(g, leftPos + 187, topPos + 20, 64, style);
        menu.slots.forEach(slot -> Ui.slot(g, leftPos + slot.x, topPos + slot.y));

        for (int i = 0; i < COLORS.length; i++) {
            int x = leftPos + 10 + i % 5 * 15;
            int y = topPos + 92 + i / 5 * 12;
            Ui.round(g, x, y, 13, 11, 3, COLORS[i] == color ? 0xFFFFFFFF : 0xFF000000);
            Ui.round(g, x + 1, y + 1, 11, 9, 2, 0xFF000000 | COLORS[i]);
        }

        progress(g, leftPos + 84, topPos + 144, 108);
    }

    private void progress(GuiGraphicsExtractor g, int x, int y, int width) {
        if (!Uploads.busy()) {
            return;
        }
        double done = Uploads.progress();
        if (done < 0) {
            // converting: a short piece runs back and forth
            Ui.bar(g, x, y, width, 3, 0);
            Ui.round(g, x + (int) (Util.getMillis() / 8 % (width * 3 / 4)), y, width / 4, 3, 1, Ui.ACCENT);
        } else {
            Ui.bar(g, x, y, width, 3, done);
        }
    }

    private void drawn(GuiGraphicsExtractor g) {
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN, leftPos, topPos, 0, 0, WIDTH, DRAWN_HEIGHT, 512, 256);
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN_PANEL, leftPos + 9, topPos + 71, 0, 0, 88, 88, 88, 88);
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN_FOLDER, leftPos + 180, topPos + 35, 0, 0, 20, 20, 20, 20);
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN_PRINT, leftPos + 237, topPos + 41, 0, 0, 29, 8, 29, 8);
        disc(g, leftPos + 18, topPos + 80, 32, style);
        for (int i = 0; i < SWATCHES.length; i++) {
            int x = leftPos + swatchX(i);
            int y = topPos + swatchY(i);
            if (SWATCHES[i] == color) {
                g.fill(x - 1, y - 1, x + 7, y + 8, 0xFFFFFFFF);
                g.fill(x, y, x + 6, y + 7, 0xFF000000 | color);
            }
        }
        progress(g, leftPos + 232, topPos + 79, 38);
    }

    private static int swatchX(int i) {
        return 57 + i % 3 * 11;
    }

    private static int swatchY(int i) {
        return 94 + i / 3 * 11;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!Ui.modern()) {
            drawnLabels(g);
            return;
        }
        g.text(font, title, 10, 8, Ui.text(), false);
        Component source = songFile != null ? Component.literal(songFile.getFileName().toString())
                : ownSong != null ? Component.literal(ownSong.name()) : text("drop");
        Ui.label(g, font, source.getString(), 10, 60, 152, Ui.faint());
        String line = status.getString();
        Ui.label(g, font, line, Math.max(6, (WIDTH - font.width(line)) / 2), 148, WIDTH - 12, Ui.text());
    }

    /** The drawing has no titles; only the chosen file and messages are written. */
    private void drawnLabels(GuiGraphicsExtractor g) {
        String source = songFile != null ? songFile.getFileName().toString()
                : ownSong != null ? ownSong.name() : text("drop").getString();
        Ui.label(g, font, source, 16, 41, 158, songFile != null || ownSong != null ? 0xFF2A1A10 : 0xFF5E463B);
        String line = status.getString();
        if (!line.isEmpty()) {
            g.text(font, line, Math.max(4 - leftPos, (WIDTH - font.width(line)) / 2), DRAWN_HEIGHT + 4, 0xFFFFFFFF, true);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        writeButton.active = !Uploads.busy() && !menu.hasOutput() && !menu.inputStack().isEmpty();
        if (Ui.modern()) {
            writeButton.setMessage(text(confirmReplace ? "replace" : "write"));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int[] colors = Ui.modern() ? COLORS : SWATCHES;
        for (int i = 0; i < colors.length; i++) {
            int x = leftPos + (Ui.modern() ? 10 + i % 5 * 15 : swatchX(i));
            int y = topPos + (Ui.modern() ? 92 + i / 5 * 12 : swatchY(i));
            if (event.x() >= x && event.x() < x + (Ui.modern() ? 13 : 7) && event.y() >= y
                    && event.y() < y + (Ui.modern() ? 11 : 8)) {
                color = colors[i];
                colorBox.setValue(hex(color));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // The inventory key must not close the screen while typing.
        if (!event.isEscape() && getFocused() instanceof EditBox box && box.canConsumeInput()) {
            box.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        WebEditor.close();
        super.removed();
    }

    private static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb);
    }

    private static Component text(String key) {
        return Component.translatable("screen.musicxcst.writer." + key);
    }
}
