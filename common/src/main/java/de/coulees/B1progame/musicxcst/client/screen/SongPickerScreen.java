package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.client.ClientMusic;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Your uploaded songs as a list with a search field: click one to put it on the disc. */
public final class SongPickerScreen extends Screen {
    private static final int WIDTH = 220;
    private static final int HEIGHT = 190;
    private static final int ROWS = 8;

    private final Screen parent;
    private final Consumer<Packets.Song> pick;
    private EditBox search;
    private String query = "";
    private int scroll;

    public SongPickerScreen(Screen parent, Consumer<Packets.Song> pick) {
        super(Component.translatable("screen.musicxcst.songs.title"));
        this.parent = parent;
        this.pick = pick;
    }

    private List<Packets.Song> matches() {
        String needle = query.toLowerCase(Locale.ROOT).trim();
        return ClientMusic.songs().stream().filter(song -> needle.isEmpty() || song.name().toLowerCase(Locale.ROOT).contains(needle)).toList();
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        search = new EditBox(font, left + 14, top + 27, WIDTH - 28, 12, Component.translatable("screen.musicxcst.songs.search"));
        search.setBordered(false);
        search.setHint(Component.translatable("screen.musicxcst.songs.search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            scroll = 0;
            rebuildRows();
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        addRenderableWidget(new Ui.Button(left + 10, top + HEIGHT - 26, WIDTH - 20, 16, CommonComponents.GUI_BACK, button -> onClose()));
        rebuildRows();
    }

    private final java.util.List<net.minecraft.client.gui.components.AbstractWidget> rows = new java.util.ArrayList<>();

    private void rebuildRows() {
        rows.forEach(this::removeWidget);
        rows.clear();
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        List<Packets.Song> list = matches();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - ROWS)));
        for (int i = 0; i < ROWS && scroll + i < list.size(); i++) {
            Packets.Song song = list.get(scroll + i);
            String name = font.plainSubstrByWidth(song.name(), WIDTH - 52);
            // every song gets its own label colour, the same each time
            int label = 0xFF000000 | java.awt.Color.HSBtoRGB((song.hash().hashCode() & 0xFFFF) / 65535F, 0.6F, 0.95F);
            rows.add(addRenderableWidget(new Ui.Button(left + 10, top + 46 + i * 15, WIDTH - 20, 14, Component.literal(name), button -> {
                pick.accept(song);
                onClose();
            }).record(label)));
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY != 0) {
            scroll += scrollY < 0 ? 1 : -1;
            rebuildRows();
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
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
        String total = String.valueOf(matches().size());
        graphics.text(font, total, left + WIDTH - 12 - font.width(total), top + 10, Ui.faint(), false);
        Ui.well(graphics, left + 10, top + 24, WIDTH - 20, 16);
        int count = matches().size();
        if (count == 0) {
            graphics.text(font, Component.translatable("screen.musicxcst.songs.none"), left + 14, top + 52, Ui.faint(), false);
        }
    }
}
