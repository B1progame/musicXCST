package de.coulees.B1progame.musicxcst.client.screen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.AlbumWebEditor;
import de.coulees.B1progame.musicxcst.client.ClientMusic;
import de.coulees.B1progame.musicxcst.data.AlbumBook;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.item.Albums;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;

/** The look of the paper, and the way to the writing editor in the browser. */
public final class AlbumCustomiseScreen extends Screen {
    private static final int WIDTH = 236;
    private static final int HEIGHT = 128;

    private final Screen book;
    private final InteractionHand hand;
    private Component status = Component.empty();

    public AlbumCustomiseScreen(Screen book, InteractionHand hand) {
        super(Component.translatable("screen.musicxcst.album.customise"));
        this.book = book;
        this.hand = hand;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private ItemStack album() {
        return minecraft.player.getItemInHand(hand);
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        for (int i = 0; i < AlbumBook.THEMES; i++) {
            int theme = i;
            int half = (WIDTH - 24) / 2;
            addRenderableWidget(new Ui.Button(left + 10 + i % 2 * (half + 4), top + 23 + i / 2 * 18, half, 15,
                    Component.translatable("screen.musicxcst.album.theme" + i), button -> paper(theme)));
        }
        addRenderableWidget(new Ui.Button(left + 10, top + 58, WIDTH - 20, 18,
                Component.translatable("screen.musicxcst.album.editor"), button -> write()).primary());
        addRenderableWidget(new Ui.Button(left + 10, top + HEIGHT - 24, WIDTH - 20, 16, CommonComponents.GUI_BACK, button -> onClose()));
    }

    private void send(String json) {
        ClientMusic.send(new Packets.AlbumWrite(hand == InteractionHand.OFF_HAND, json));
    }

    private void paper(int theme) {
        if (Albums.is(album())) {
            JsonObject written = AlbumBook.read(Albums.book(album()));
            written.addProperty("theme", theme);
            send(written.toString());
        }
    }

    /** Everything the editor shows: what is written so far and the songs in the album. */
    public static String data(ItemStack album) {
        JsonObject data = AlbumBook.read(Albums.book(album));
        data.addProperty("album", album.getHoverName().getString());
        String kind = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(album.getItem()).getPath();
        data.addProperty("tier", kind.substring(kind.lastIndexOf('_') + 1));
        JsonArray songs = new JsonArray();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ItemStack stack : Albums.discs(album)) {
            DiscData disc = DiscData.fromStack(stack);
            if (disc != null && seen.add(disc.musicId())) {
                JsonObject song = new JsonObject();
                song.addProperty("id", disc.musicId());
                song.addProperty("name", disc.displayName());
                song.addProperty("owner", disc.ownerName());
                song.addProperty("color", disc.hexColor());
                songs.add(song);
            }
        }
        data.add("songs", songs);
        return data.toString();
    }

    private void write() {
        if (!Albums.is(album())) {
            return;
        }
        try {
            // the browser stays open beside the game: every save goes straight into the album
            AlbumWebEditor.open(data(album()), json -> {
                if (net.minecraft.client.Minecraft.getInstance().player != null) {
                    send(json);
                }
            });
            status = Component.translatable("screen.musicxcst.album.editor_open");
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Cannot start the album editor: {}", exception.getMessage());
            status = Component.translatable("screen.musicxcst.album.editor_failed");
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(book);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        Ui.panel(g, left, top, WIDTH, HEIGHT);
        g.text(font, title, left + 12, top + 10, Ui.text(), false);
        g.text(font, status, left + 12, top + 84, Ui.faint(), false);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        // the paper itself on each choice, the one in use with a gold ring
        int half = (WIDTH - 24) / 2;
        int[] papers = {0xFFEFE3C6, 0xFFF7F6F2, 0xFF1E1F2B, 0xFFF6DFE1};
        int chosen = Albums.is(album()) ? AlbumBook.theme(AlbumBook.read(Albums.book(album()))) : 0;
        for (int i = 0; i < AlbumBook.THEMES; i++) {
            int x = left + 14 + i % 2 * (half + 4);
            int y = top + 26 + i / 2 * 18;
            Ui.round(g, x - 1, y - 1, 11, 11, 3, i == chosen ? 0xFFFFD98F : 0xFF120C09);
            Ui.round(g, x, y, 9, 9, 2, papers[i]);
        }
    }
}
