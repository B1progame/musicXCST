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
import net.minecraft.client.gui.components.Tooltip;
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
    private static final List<String> AUDIO = List.of("mp3", "mp4", "wav", "ogg", "flac", "m4a", "aac", "webm", "avi");
    private static final List<String> IMAGES = List.of("png", "jpg", "jpeg", "gif", "bmp");

    // The drawn screen: the player's own textures, and where its boxes are.
    private static final int DRAWN_HEIGHT = 166;
    private static final int DEFAULT_COLOR = 0x3B73D8;
    private static final Identifier DRAWN = gui("cd_writer");
    private static final Identifier DRAWN_PANEL = gui("texture_editor_with_link_placement");
    private static final Identifier DRAWN_FOLDER = gui("explorer_button");
    private static final Identifier DRAWN_PRINT = gui("print_button_with_name");
    // What the player has chosen; kept while the screen is closed so nothing is lost.
    private static String name = "";
    private static Path songFile;
    private static Packets.Song ownSong;
    private static byte[] art;
    /** Taken from the picture: it colours the disc's name and, on A and B, its label. */
    private static int color = DEFAULT_COLOR;
    private static int style = DiscData.VINYL;
    /** The chosen file when it has a picture track, and how long it is; null for a plain song. */
    private static Path filmFile;
    private static long filmLength;

    private final Identifier[] artLayers = new Identifier[3];
    private final int[] artSizes = new int[3];
    private EditBox nameBox;
    private Ui.Button writeButton;
    private Ui.Button clearButton;
    private Ui.Button ownButton;
    private Ui.Button filmSizeButton;
    private Ui.Button filmRateButton;
    private static int largestSize = 5;
    private static int largestRate = 3;
    private long qualityChanged;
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
        // the second field and the folder next to it both choose the song
        spot(13, 37, 165, 16, "choose", button -> FileDialog.open(AUDIO, this::useFile));
        spot(180, 35, 20, 20, "choose", button -> FileDialog.open(AUDIO, this::useFile));
        writeButton = spot(237, 41, 29, 8, "write", button -> write());
        // on the drawn panel: preview, WEB and the import arrow
        spot(36, 93, 33, 33, "look" + style, button -> {
            style = (style + 1) % 3;
            rebuildWidgets();
        });
        spot(31, 143, 44, 14, "editor.tip", button -> openEditor());
        clearButton = spot(71, 89, 8, 8, "clear.tip", button -> setArt(null));
        clearButton.visible = art != null;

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

        filmSizeButton = addRenderableWidget(new Ui.Button(leftPos + 10, topPos + 104, 76, 16, Component.literal(ClientSettings.filmName(largestSize)),
                button -> qualityClick(true)).tip(text("film_size.tip")));
        filmRateButton = addRenderableWidget(new Ui.Button(leftPos + 88, topPos + 104, 74, 16, Component.literal(ClientSettings.filmFps(largestRate) + " fps"),
                button -> qualityClick(false)).tip(text("film_rate.tip")));
        addRenderableWidget(new Ui.Button(leftPos + 10, topPos + 81, 130, 20, text("editor"), button -> openEditor())
                .tip(text("editor.tip")));
        addRenderableWidget(new Ui.Button(leftPos + 144, topPos + 81, 18, 20, Component.literal("x"),
                button -> setArt(null)).tip(text("clear.tip")));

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

    /** A written disc in the writer and no song chosen: the button copies it. */
    private boolean copying() {
        return songFile == null && ownSong == null && DiscData.fromStack(menu.inputStack()) != null;
    }

    private void write() {
        if (de.coulees.B1progame.musicxcst.item.Albums.is(menu.inputStack())) {
            if (art == null) {
                status = text("album_cover");
                return;
            }
            Uploads.write(new Uploads.Disc(menu.pos(), "album", hex(color), null, "", art, false, style), report -> status = report);
            return;
        }
        if (copying()) {
            ClientMusic.send(new Packets.WriteDisc(menu.pos(), "", "#000000", "", "", false, 0, ""));
            return;
        }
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
        minecraft.setScreenAndShow(new SongPickerScreen(this, song -> {
            ownSong = song;
            songFile = null;
            nameBox.setValue(song.name());
        }));
    }

    private void qualityClick(boolean size) {
        if (size) {
            ClientSettings.cycleFilmSize(largestSize);
            filmSizeButton.setMessage(Component.literal(ClientSettings.filmName(largestSize)));
        } else {
            ClientSettings.cycleFilmRate(largestRate);
            filmRateButton.setMessage(Component.literal(ClientSettings.filmFps(largestRate) + " fps"));
        }
        qualityChanged = Util.getMillis();
    }

    private void useFile(Path file) {
        songFile = file;
        ownSong = null;
        filmFile = null;
        Util.nonCriticalIoPool().execute(() -> {
            var ffmpeg = ClientFfmpeg.find();
            try {
                if (ffmpeg.isPresent() && ffmpeg.get().hasVideo(file)) {
                    long length = ffmpeg.get().info(file).durationMillis();
                    int[] own = ffmpeg.get().picture(file);
                    minecraft.execute(() -> {
                        if (file.equals(songFile)) {
                            largestSize = ClientSettings.largestSize(own[0], own[1]);
                            largestRate = ClientSettings.largestRate(own[2]);
                            if (filmSizeButton != null) {
                                filmSizeButton.setMessage(Component.literal(ClientSettings.filmName(largestSize)));
                                filmRateButton.setMessage(Component.literal(ClientSettings.filmFps(largestRate) + " fps"));
                            }
                            filmFile = file;
                            filmLength = length;
                        }
                    });
                }
            } catch (IOException exception) {
                // no picture track as far as we can tell
            }
        });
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
            color = DEFAULT_COLOR;
            return;
        }
        Util.nonCriticalIoPool().execute(() -> {
            try {
                DiscArt.Picture[] pictures = DiscArt.previews(png);
                minecraft.execute(() -> {
                    if (art != png) {
                        return;
                    }
                    color = mainColor(pictures[DiscData.PICTURE].pixels());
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

    /** The colour that stands out most in the picture, bright enough to read as a disc's name. */
    private static int mainColor(int[] pixels) {
        long[][] buckets = new long[512][4];
        for (int pixel : pixels) {
            if (pixel >>> 24 < 128) {
                continue;
            }
            int r = pixel >> 16 & 255;
            int g = pixel >> 8 & 255;
            int b = pixel & 255;
            int weight = 8 + Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            long[] bucket = buckets[r >> 5 << 6 | g >> 5 << 3 | b >> 5];
            bucket[0] += weight;
            bucket[1] += (long) r * weight;
            bucket[2] += (long) g * weight;
            bucket[3] += (long) b * weight;
        }
        long[] best = buckets[0];
        for (long[] bucket : buckets) {
            best = bucket[0] > best[0] ? bucket : best;
        }
        if (best[0] == 0) {
            return DEFAULT_COLOR;
        }
        int r = (int) (best[1] / best[0]);
        int g = (int) (best[2] / best[0]);
        int b = (int) (best[3] / best[0]);
        int light = Math.max(r, Math.max(g, b));
        if (light < 140) {
            int lift = 140 - light;
            r += lift;
            g += lift;
            b += lift;
        }
        return r << 16 | g << 8 | b;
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
        Ui.well(g, leftPos + 171, topPos + 22, 96, 60);
        disc(g, leftPos + 187, topPos + 20, 64, style);
        menu.slots.forEach(slot -> Ui.slot(g, leftPos + slot.x, topPos + slot.y));

        progress(g, leftPos + 84, topPos + 144, 108);
    }

    private void progress(GuiGraphicsExtractor g, int x, int y, int width) {
        if (!Uploads.busy()) {
            return;
        }
        double done = Uploads.progress();
        if (done < 0) {
            // converting: a short piece runs back and forth
            if (Uploads.convertLine() != null) {
                Ui.bar(g, x, y, width, 3, Math.max(0.02, Uploads.convertFraction()));
            } else {
                Ui.bar(g, x, y, width, 3, 0);
                Ui.round(g, x + (int) (Util.getMillis() / 8 % (width * 3 / 4)), y, width / 4, 3, 1, Ui.ACCENT);
            }
        } else {
            Ui.bar(g, x, y, width, 3, done);
        }
    }

    private void drawn(GuiGraphicsExtractor g) {
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN, leftPos, topPos, 0, 0, WIDTH, DRAWN_HEIGHT, 512, 256);
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN_PANEL, leftPos + 9, topPos + 71, 0, 0, 88, 90, 88, 90);
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN_FOLDER, leftPos + 180, topPos + 35, 0, 0, 20, 20, 20, 20);
        g.blit(RenderPipelines.GUI_TEXTURED, DRAWN_PRINT, leftPos + 237, topPos + 41, 0, 0, 29, 8, 29, 8);
        disc(g, leftPos + 36, topPos + 93, 32, style);
        if (art != null) {
            // a small cross beside the preview takes the picture off again
            for (int i = 0; i < 4; i++) {
                g.fill(leftPos + 73 + i, topPos + 91 + i, leftPos + 74 + i, topPos + 92 + i, 0xFFFFFFFF);
                g.fill(leftPos + 76 - i, topPos + 91 + i, leftPos + 77 - i, topPos + 92 + i, 0xFFFFFFFF);
            }
        }
        progress(g, leftPos + 232, topPos + 79, 38);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!Ui.modern()) {
            drawnLabels(g);
            return;
        }
        g.text(font, title, 10, 8, Ui.text(), false);
        Component source = songFile != null ? Component.literal(songFile.getFileName().toString())
                : ownSong != null ? Component.literal(ownSong.name()) : text(copying() ? "copy.hint" : "drop");
        Ui.label(g, font, source.getString(), 10, 60, 152, Ui.faint());
        String line = Uploads.busy() && Uploads.progress() < 0 && Uploads.convertLine() != null ? Uploads.convertLine().getString() : status.getString();
        if (line.isEmpty() && !Uploads.busy() && filmFile != null && filmFile.equals(songFile) && filmLength > 0) {
            double[] guess = Uploads.estimate(filmLength, ClientSettings.filmDimensions(largestSize), ClientSettings.filmFps(largestRate));
            line = text("estimate", Uploads.left(guess[0]).getString(), Math.max(1, Math.round(guess[1] / 1048576.0)), Uploads.left(guess[2]).getString()).getString();
        }
        int cut = line.length() > 2 && font.width(line) > WIDTH - 12 ? line.lastIndexOf(", ", line.length() / 2 + 8) : -1;
        if (cut < 0 && font.width(line) > WIDTH - 12) {
            cut = line.indexOf(", ");
        }
        if (cut > 0) {
            String one = line.substring(0, cut + 1);
            String two = line.substring(cut + 2);
            Ui.label(g, font, one, Math.max(6, (WIDTH - font.width(one)) / 2), 143, WIDTH - 12, Ui.text());
            Ui.label(g, font, two, Math.max(6, (WIDTH - font.width(two)) / 2), 151, WIDTH - 12, Ui.text());
        } else {
            Ui.label(g, font, line, Math.max(6, (WIDTH - font.width(line)) / 2), 148, WIDTH - 12, Ui.text());
        }
    }

    /** The drawing has no titles; only the chosen file and messages are written. */
    private void drawnLabels(GuiGraphicsExtractor g) {
        String source = songFile != null ? songFile.getFileName().toString()
                : ownSong != null ? ownSong.name() : text(copying() ? "copy.hint_drawn" : "drop").getString();
        Ui.label(g, font, source, 16, 41, 158, songFile != null || ownSong != null ? 0xFF2A1A10 : 0xFF5E463B);
        String line = Uploads.busy() && Uploads.progress() < 0 && Uploads.convertLine() != null ? Uploads.convertLine().getString() : status.getString();
        if (!line.isEmpty()) {
            g.text(font, line, Math.max(4 - leftPos, (WIDTH - font.width(line)) / 2), DRAWN_HEIGHT + 4, 0xFFFFFFFF, true);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        writeButton.active = !Uploads.busy() && !menu.hasOutput() && !menu.inputStack().isEmpty();
        if (!Ui.modern()) {
            clearButton.visible = art != null;
            writeButton.setTooltip(Tooltip.create(text(copying() ? "copy" : "write")));
        }
        if (Ui.modern()) {
            boolean film = filmFile != null && filmFile.equals(songFile);
            filmSizeButton.visible = film;
            filmRateButton.visible = film;
            if (film && qualityChanged > 0 && Util.getMillis() - qualityChanged > 1200 && !Uploads.busy()) {
                // a moment after the last click the film is converted again at the new quality
                qualityChanged = 0;
                Uploads.warm(songFile);
            }
            writeButton.setMessage(text(confirmReplace ? "replace" : copying() ? "copy" : "write"));
        }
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

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.musicxcst.writer." + key, args);
    }

    private static Component textOnly(String key) {
        return Component.translatable("screen.musicxcst.writer." + key);
    }
}
