package de.coulees.B1progame.musicxcst.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import de.coulees.B1progame.musicxcst.client.ClientMusic;
import de.coulees.B1progame.musicxcst.client.DiscArt;
import de.coulees.B1progame.musicxcst.data.AlbumBook;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.item.AlbumItem;
import de.coulees.B1progame.musicxcst.item.Albums;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.util.Mth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The album as a book: it unfolds out of its cover, its pages turn, and every disc sits in a sleeve it slides
 * out of. The first page is the cover, the others hold six sleeves each.
 */
public final class AlbumScreen extends Screen {
    private static final int PAGE = 132;
    private static final int TALL = 172;
    private static final int SLEEVES = 6;
    private static final long OPEN_MS = 800;
    private static final long TURN_MS = 520;
    /** Paper, its edge, ink, faint ink, accent: parchment, white, night and rose. */
    private static final int[][] THEMES = {
            {0xFFEFE3C6, 0xFFD9C89F, 0xFF3B2A1C, 0xFF8C765A, 0xFFC62F3A},
            {0xFFF7F6F2, 0xFFDEDCD4, 0xFF1F2430, 0xFF767B8A, 0xFF2C6DCC},
            {0xFF1E1F2B, 0xFF12131C, 0xFFE8E6F5, 0xFF8E8BAA, 0xFF5FE3FF},
            {0xFFF6DFE1, 0xFFE5BCC2, 0xFF4A2030, 0xFF9A6676, 0xFFB3285C}};
    private int paperColor = THEMES[0][0];
    /** The fingerprint of the picture behind the page being drawn, or empty. */
    private String background = "";
    private int edgeColor = THEMES[0][1];
    private int ink = THEMES[0][2];
    private int faint = THEMES[0][3];
    private int accent = THEMES[0][4];
    private com.google.gson.JsonObject written = new com.google.gson.JsonObject();
    private String writtenFrom;

    /** One big disc a page instead of six sleeves; kept while the game runs. */
    private static boolean single = true;

    private final InteractionHand hand;
    private final long opened = Util.getMillis();
    private int spread;
    private int from;
    private long turned;
    private final float[] slide = new float[64];
    /** How much larger than its own pixels the book is drawn, to fill the screen. */
    private float zoom = 1;
    /** A burst of notes: when and where. */
    private long burst;
    private int burstX;
    private int burstY;

    public AlbumScreen(InteractionHand hand) {
        super(Component.translatable("screen.musicxcst.album"));
        this.hand = hand;
    }

    public static void open(InteractionHand hand) {
        Minecraft.getInstance().setScreenAndShow(new AlbumScreen(hand));
        play(SoundEvents.BOOK_PAGE_TURN);
    }

    private static void play(net.minecraft.sounds.SoundEvent sound) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private ItemStack album() {
        return minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getItemInHand(hand);
    }

    private static int capacity(ItemStack album) {
        return ((AlbumItem) album.getItem()).slots();
    }

    /** Song pages: the cover and one double page a disc. All discs: the cover and six sleeves a page. */
    private static int spreads(ItemStack album) {
        if (single) {
            int count = Albums.count(album);
            return 1 + count + (count < capacity(album) ? 1 : 0);
        }
        int pages = 1 + (capacity(album) + SLEEVES - 1) / SLEEVES;
        return (pages + 1) / 2;
    }

    /** Switches between the two views and stays on the disc that was in front. */
    private void view() {
        int first = single ? Math.max(0, spread - 1) : Math.max(0, (spread * 2 - 1) * SLEEVES);
        boolean cover = spread == 0;
        single = !single;
        ItemStack album = album();
        spread = cover ? 0 : Math.min(spreads(album) - 1, single ? first + 1 : (first / SLEEVES + 2) / 2);
        from = spread;
        turned = 0;
        play(SoundEvents.BOOK_PAGE_TURN);
    }

    private Component viewName() {
        return Component.translatable(single ? "screen.musicxcst.album.six" : "screen.musicxcst.album.one");
    }

    private boolean onCustomise(double x, double y) {
        int wide = font.width(Component.translatable("screen.musicxcst.album.customise")) + 12;
        return x >= left() && x < left() + wide && y >= top() - 22 && y < top() - 8;
    }

    private boolean onView(double x, double y) {
        int wide = font.width(viewName()) + 12;
        return x >= left() + 2 * PAGE - wide && x < left() + 2 * PAGE && y >= top() - 22 && y < top() - 8;
    }

    private int left() {
        return width / 2 - PAGE;
    }

    private int top() {
        return Math.max(8, (height - TALL - 30) / 2);
    }

    private static int color(ItemStack album) {
        String id = BuiltInRegistries.ITEM.getKey(album.getItem()).getPath();
        return id.endsWith("copper") ? 0xFF9C5434 : id.endsWith("iron") ? 0xFFAEB6C4 : id.endsWith("gold") ? 0xFFB98A1E
                : id.endsWith("diamond") ? 0xFF2F9C9C : 0xFF4A3A46;
    }

    private void turn(int step) {
        ItemStack album = album();
        if (!Albums.is(album)) {
            return;
        }
        int next = Math.max(0, Math.min(spreads(album) - 1, spread + step));
        if (next != spread) {
            from = spread;
            spread = next;
            turned = Util.getMillis();
            play(SoundEvents.BOOK_PAGE_TURN);
        }
    }

    private void send(int action, int index) {
        ClientMusic.send(new Packets.AlbumAction(hand == InteractionHand.OFF_HAND, action, index));
    }

    /** The inventory places that hold a disc the album would take. */
    private List<Integer> loose() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < 36 && out.size() < 9; i++) {
            if (Albums.accepts(minecraft.player.getInventory().getItem(i))) {
                out.add(i);
            }
        }
        return out;
    }

    /** The disc index under the mouse on the open spread, or -1. */
    private int sleeveAt(ItemStack album, double x, double y) {
        if (single) {
            // the song's left page
            boolean on = spread > 0 && x >= left() + 16 && x < left() + 116 && y >= top() + 16 && y < top() + 150;
            return on ? spread - 1 : -1;
        }
        for (int side = 0; side < 2; side++) {
            int page = spread * 2 + side;
            if (page == 0) {
                continue;
            }
            for (int i = 0; i < SLEEVES; i++) {
                int index = (page - 1) * SLEEVES + i;
                int sx = left() + side * PAGE + 9 + i % 2 * 62;
                int sy = top() + 10 + i / 2 * 50;
                if (index < capacity(album) && x >= sx && x < sx + 56 && y >= sy && y < sy + 48) {
                    return index;
                }
            }
        }
        return -1;
    }

    private boolean turning() {
        return Util.getMillis() - turned < TURN_MS || Util.getMillis() - opened < OPEN_MS;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        ItemStack album = album();
        if (!Albums.is(album) || turning()) {
            return true;
        }
        measure();
        double x = bookX(event.x());
        double y = bookY(event.y());
        int bottom = top() + TALL;
        if (onView(x, y)) {
            view();
            return true;
        }
        if (onCustomise(x, y)) {
            minecraft.setScreenAndShow(new AlbumCustomiseScreen(this, hand));
            return true;
        }
        if (y >= bottom - 18 && y < bottom && x >= left() && x < left() + 24) {
            turn(-1);
            return true;
        }
        if (y >= bottom - 18 && y < bottom && x >= left() + 2 * PAGE - 24 && x < left() + 2 * PAGE) {
            turn(1);
            return true;
        }
        int tab = tabAt(album, x, y);
        if (tab >= 0) {
            turn(tab - spread);
            return true;
        }
        int index = sleeveAt(album, x, y);
        if (index >= 0 && index < Albums.count(album)) {
            if (event.button() != InputConstants.MOUSE_BUTTON_RIGHT) {
                burst = Util.getMillis();
                burstX = (int) x;
                burstY = (int) y;
            }
            send(event.button() == InputConstants.MOUSE_BUTTON_RIGHT ? Packets.AlbumAction.TAKE : Packets.AlbumAction.SELECT, index);
            play(SoundEvents.BOOK_PUT);
            return true;
        }
        List<Integer> loose = loose();
        int start = width / 2 - loose.size() * 11;
        if (y >= bottom + 8 && y < bottom + 28 && x >= start && x < start + loose.size() * 22) {
            send(Packets.AlbumAction.PUT, loose.get((int) (x - start) / 22));
            play(SoundEvents.BOOK_PUT);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        turn(scrollY < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RIGHT || event.key() == InputConstants.KEY_LEFT) {
            turn(event.key() == InputConstants.KEY_RIGHT ? 1 : -1);
            return true;
        }
        if (minecraft.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private void measure() {
        float fit = Math.min((width - 24F) / (2 * PAGE + 48), (height - 6F) / (TALL + 68));
        float pixel = (float) minecraft.getWindow().getGuiScale();
        // whole screen pixels for every book pixel step, so that the writing stays sharp
        zoom = Math.max(0.6F, Math.min(2.5F, (float) Math.floor(fit * pixel) / pixel));
    }

    private float pivot() {
        return top() + (TALL + 23) / 2F;
    }

    private double bookX(double x) {
        return (x - width / 2.0) / zoom + width / 2.0;
    }

    private double bookY(double y) {
        return (y - height / 2.0) / zoom + pivot();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int screenX, int screenY, float partialTick) {
        super.extractRenderState(g, screenX, screenY, partialTick);
        ItemStack album = album();
        if (!Albums.is(album)) {
            onClose();
            return;
        }
        String raw = Albums.book(album);
        if (!raw.equals(writtenFrom)) {
            writtenFrom = raw;
            written = AlbumBook.read(raw);
            int[] theme = THEMES[AlbumBook.theme(written)];
            paperColor = theme[0];
            edgeColor = theme[1];
            ink = theme[2];
            faint = theme[3];
            accent = theme[4];
        }
        measure();
        room(g, color(album));
        g.pose().pushMatrix();
        g.pose().translate(width / 2F, height / 2F);
        g.pose().scale(zoom, zoom);
        g.pose().translate(-width / 2F, -pivot());
        book(g, album, (int) Math.floor(bookX(screenX)), (int) Math.floor(bookY(screenY)));
        g.pose().popMatrix();
    }

    /** The dark room around the book: a pool of lamp light, and dust and notes rising through it. */
    private void room(GuiGraphicsExtractor g, int cover) {
        g.fillGradient(0, 0, width, height, 0x99100C18, 0xEE07050B);
        int glow = cover & 0x00FFFFFF;
        for (int i = 16; i > 0; i--) {
            int wide = (int) ((PAGE + 16) * zoom) + i * 6;
            int tall = (int) (TALL * zoom / 2) + i * 4;
            Ui.round(g, width / 2 - wide, height / 2 - tall, wide * 2, tall * 2, 30 + i * 2, 0x03000000 | glow);
        }
        long time = Util.getMillis();
        for (int i = 0; i < 44; i++) {
            int x = (i * 137 + 23) % Math.max(1, width) + (int) Math.round(Math.sin(time / 1300.0 + i) * 7);
            int y = height - (int) ((time / (28 + i % 7 * 9) + i * 71) % (height + 24)) + 12;
            int alpha = 40 + (int) (60 * (1 + Math.sin(time / 700.0 + i * 2)));
            if (i % 11 == 0) {
                g.text(font, "\u266A", x, y, alpha << 24 | 0xF4D588, false);
            } else {
                g.fill(x, y, x + 1 + i % 2, y + 1 + i % 2, alpha << 24 | 0xF4D588);
            }
        }
    }

    private void book(GuiGraphicsExtractor g, ItemStack album, int mouseX, int mouseY) {
        int spine = width / 2;
        int top = top();
        int cover = color(album);
        long age = Util.getMillis() - opened;
        if (age < OPEN_MS) {
            opening(g, album, spine, top, cover, age);
            return;
        }
        boards(g, left(), top, PAGE * 2, cover);
        int pages = spreads(album);
        stack(g, left(), top, -1, pages < 2 ? 0 : spread / (float) (pages - 1));
        stack(g, left() + 2 * PAGE, top, 1, pages < 2 ? 0 : 1 - spread / (float) (pages - 1));
        tabs(g, album, mouseX, mouseY);
        float t = (Util.getMillis() - turned) / (float) TURN_MS;
        if (t < 1) {
            turningPages(g, album, spine, top, ease(t));
        } else {
            page(g, album, spread * 2, 0, mouseX, mouseY);
            page(g, album, spread * 2 + 1, 1, mouseX, mouseY);
            spine(g, spine, top);
        }
        ribbon(g, spine, top);
        int bottom = top + TALL;
        if (spread > 0) {
            corner(g, left(), bottom, 1, mouseX, mouseY);
        }
        if (spread < pages - 1) {
            corner(g, left() + 2 * PAGE, bottom, -1, mouseX, mouseY);
        }
        strip(g, album, mouseX, mouseY, bottom);
        chip(g, left() + 2 * PAGE - font.width(viewName()) - 12, top - 22, viewName(), onView(mouseX, mouseY));
        chip(g, left(), top - 22, Component.translatable("screen.musicxcst.album.customise"), onCustomise(mouseX, mouseY));
        notes(g, spine, top + TALL / 2, age - OPEN_MS, 60);
        notes(g, burstX, burstY, Util.getMillis() - burst, 34);
    }

    private void chip(GuiGraphicsExtractor g, int x, int y, Component label, boolean over) {
        int wide = font.width(label) + 12;
        Ui.round(g, x, y - (over ? 1 : 0), wide, 14, 6, over ? 0xFFF4D588 : 0x66F4D588);
        Ui.round(g, x + 1, y + 1 - (over ? 1 : 0), wide - 2, 12, 5, 0xF0181320);
        g.text(font, label, x + 6, y + 3 - (over ? 1 : 0), over ? 0xFFF4D588 : 0xFFF3EDE2, false);
    }

    /** A ring of notes flying outwards. */
    private void notes(GuiGraphicsExtractor g, int x, int y, long age, int far) {
        if (age < 0 || age > 700) {
            return;
        }
        float t = age / 700F;
        float out = 1 - (1 - t) * (1 - t);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            int nx = x + (int) (Math.cos(a) * far * out);
            int ny = y + (int) (Math.sin(a) * far * out + 14 * t * t);
            g.text(font, i % 2 == 0 ? "\u266A" : "\u2726", nx - 3, ny - 4, (int) (255 * (1 - t)) << 24 | 0x04000000 | 0xF4D588, false);
        }
    }

    /** The edges of the leaves that lie on one side: thicker the more there are. */
    private void stack(GuiGraphicsExtractor g, int x, int y, int side, float share) {
        int leaves = 1 + Math.round(share * 4);
        for (int i = 0; i < leaves; i++) {
            int at = side < 0 ? x - i - 1 : x + i;
            g.fill(at, y + 1 + i / 2, at + 1, y + TALL - 1 - i / 2, i % 2 == 0 ? edgeColor : paperColor);
        }
    }

    private void ribbon(GuiGraphicsExtractor g, int spine, int top) {
        float sway = (float) Math.sin(Util.getMillis() / 900.0) * 0.05F;
        g.pose().pushMatrix();
        g.pose().translate(spine, top - 7);
        g.pose().rotate(sway);
        g.fill(-4, 0, 4, 34, 0xFFC22F3E);
        g.fill(-4, 0, -2, 34, 0xFF8E1F2B);
        g.fill(2, 0, 4, 34, 0xFF8E1F2B);
        g.fill(-4, 34, -2, 39, 0xFF8E1F2B);
        g.fill(-2, 34, -1, 36, 0xFFC22F3E);
        g.fill(2, 34, 4, 39, 0xFF8E1F2B);
        g.fill(1, 34, 2, 36, 0xFFC22F3E);
        g.pose().popMatrix();
    }

    /** A dog-eared corner to turn the page with; it lifts under the mouse. */
    private void corner(GuiGraphicsExtractor g, int x, int bottom, int way, int mouseX, int mouseY) {
        boolean over = mouseY >= bottom - 18 && mouseY < bottom && (way > 0 ? mouseX >= x && mouseX < x + 24 : mouseX < x && mouseX >= x - 24);
        int size = over ? 18 : 11;
        for (int i = 0; i < size; i++) {
            int reach = size - i;
            int y = bottom - 1 - i;
            g.fill(way > 0 ? x : x - reach, y, way > 0 ? x + reach : x, y + 1, edgeColor);
            g.fill(way > 0 ? x + reach - 1 : x - reach, y, way > 0 ? x + reach : x - reach + 1, y + 1, 0x88000000);
        }
    }

    // ---- the index tabs on the right edge

    private int tabTall(ItemStack album) {
        return Math.max(3, Math.min(17, (TALL - 16) / spreads(album)));
    }

    private int tabAt(ItemStack album, double x, double y) {
        int from = left() + 2 * PAGE + 7;
        if (x < from || x >= from + 16 || y < top() + 8) {
            return -1;
        }
        int tab = (int) ((y - top() - 8) / tabTall(album));
        return tab < spreads(album) ? tab : -1;
    }

    private void tabs(GuiGraphicsExtractor g, ItemStack album, int mouseX, int mouseY) {
        List<ItemStack> discs = Albums.discs(album);
        int tall = tabTall(album);
        int x = left() + 2 * PAGE + 5;
        int over = tabAt(album, mouseX, mouseY);
        String name = "";
        for (int i = 0; i < spreads(album); i++) {
            int tint = 0xFFE8D9A8;
            DiscData data = single && i > 0 && i - 1 < discs.size() ? DiscData.fromStack(discs.get(i - 1)) : null;
            if (data != null && data.hexColor().matches("#?[0-9a-fA-F]{6}")) {
                tint = 0xFF000000 | Integer.parseInt(data.hexColor().replace("#", ""), 16);
            }
            int out = i == spread ? 13 : i == over ? 11 : 8;
            int y = top() + 8 + i * tall;
            Ui.round(g, x, y, out, tall - 1, Math.min(2, tall / 3), tint);
            g.fill(x, y, x + 3, y + tall - 1, 0x66000000);
            if (i == over) {
                name = data != null ? data.displayName() : single && i == 0 ? title(album) : String.valueOf(i + 1);
            }
        }
        if (!name.isEmpty()) {
            int wide = font.width(name) + 8;
            Ui.round(g, x - wide - 2, mouseY - 6, wide, 13, 3, 0xF0181320);
            g.text(font, name, x - wide + 2, mouseY - 3, 0xFFF3EDE2, false);
        }
    }

    /** The closed book comes up, a shine runs over its cover, then the cover swings over to the left. */
    private void opening(GuiGraphicsExtractor g, ItemStack album, int spine, int top, int cover, long age) {
        float rise = ease(age / 300F);
        float swing = ease((age - 360) / (float) (OPEN_MS - 360));
        int drop = Math.round((1 - rise) * 90);
        // the closed book sits in the middle and moves right while its spine comes to the middle
        int x = spine - Math.round(PAGE / 2F * (1 - swing));
        boards(g, x, top + drop, PAGE, cover);
        if (swing <= 0) {
            closed(g, album, x, top + drop, cover);
            int shine = x + (int) ((age - 120) / 240F * (PAGE + 60)) - 30;
            for (int row = 0; row < TALL; row += 2) {
                int from = Math.max(x, shine - row / 4);
                int to = Math.min(x + PAGE, shine - row / 4 + 14);
                if (to > from && age > 120) {
                    g.fill(from, top + drop + row, to, top + drop + row + 2, 0x30FFFFFF);
                }
            }
            return;
        }
        paper(g, x, top + drop);
        if (swing < 0.5F) {
            squeeze(g, x, 1 - swing * 2, () -> closed(g, album, x, top + drop, cover));
        } else {
            squeeze(g, x, swing * 2 - 1, () -> {
                boards(g, x - PAGE, top, PAGE, cover);
                page(g, album, spread * 2, 0, -1, -1);
            });
        }
    }

    /** The leaf in the air, drawn in upright strips that each have their own angle, so that the paper bends. */
    private void turningPages(GuiGraphicsExtractor g, ItemStack album, int spine, int top, float t) {
        boolean forward = spread > from;
        int leftPage = (forward ? from : spread) * 2;
        int rightPage = (forward ? spread : from) * 2 + 1;
        page(g, album, leftPage, 0, -1, -1);
        page(g, album, rightPage, 1, -1, -1);
        spine(g, spine, top);
        // the leaf goes from the right to the left going forward, and back again going back
        double turn = Math.PI * (forward ? t : 1 - t);
        int front = (forward ? from : spread) * 2 + 1;
        int back = (forward ? spread : from) * 2;
        int strips = 14;
        float each = PAGE / (float) strips;
        double reach = 0;
        double height = 0;
        g.fill(spine, top, spine + (int) (PAGE * Math.max(0, Math.cos(turn))) + 6, top + TALL, (int) (70 * Math.sin(turn)) << 24);
        g.fill(spine - (int) (PAGE * Math.max(0, -Math.cos(turn))) - 6, top, spine, top + TALL, (int) (70 * Math.sin(turn)) << 24);
        for (int i = 0; i < strips; i++) {
            double angle = Mth.clamp(turn + Math.sin(turn) * 0.9 * ((i + 0.5) / strips - 0.4) * (forward ? 1 : -1), 0, Math.PI);
            double nextReach = reach + Math.cos(angle) * each;
            double nextHeight = height + Math.sin(angle) * each;
            float a = (float) (spine + reach * (1 + height * 0.0008));
            float b = (float) (spine + nextReach * (1 + nextHeight * 0.0008));
            float lift = (float) (-(height + nextHeight) / 2 * 0.08);
            // cut on whole pixels of the page, so that two strips never leave a seam
            int d0 = i * PAGE / strips;
            int d1 = (i + 1) * PAGE / strips;
            boolean face = nextReach >= reach;
            int shade = (int) (110 * Math.sin(angle) * (face ? 1 : 0.8)) << 24;
            if (face) {
                leafStrip(g, album, front, 1, spine + d0, spine + d1, a, b, lift, top, shade);
            } else {
                leafStrip(g, album, back, 0, spine - d1, spine - d0, b, a, lift, top, shade);
            }
            reach = nextReach;
            height = nextHeight;
        }
    }

    private void leafStrip(GuiGraphicsExtractor g, ItemStack album, int page, int side, float from, float to, float left, float right,
                           float lift, int top, int shade) {
        if (right - left < 0.2F) {
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(left, lift);
        // a little wider than it is, so that no gap shows between two strips
        g.pose().scale((right - left) / (to - from), 1);
        g.pose().translate(-from, 0);
        // one more on the far side: the next strip is drawn over it
        g.enableScissor((int) from, top, (int) to + 1, top + TALL);
        page(g, album, page, side, -1, -1);
        g.fill((int) from, top, (int) to + 1, top + TALL, shade);
        g.disableScissor();
        g.pose().popMatrix();
    }

    /** Draws something narrowed towards the spine, which is how a leaf looks while it turns. */
    private static void squeeze(GuiGraphicsExtractor g, int spine, float width, Runnable draw) {
        if (width <= 0.02F) {
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(spine, 0);
        g.pose().scale(width, 1);
        g.pose().translate(-spine, 0);
        draw.run();
        g.pose().popMatrix();
    }

    private static void boards(GuiGraphicsExtractor g, int x, int y, int width, int cover) {
        Ui.round(g, x - 4, y - 2, width + 14, TALL + 14, 7, 0x40000000);
        Ui.round(g, x - 8, y - 8, width + 16, TALL + 16, 7, 0xFF140E0B);
        int dark = 0xFF000000 | (cover >> 1 & 0x7F7F7F);
        Ui.shade(g, x - 7, y - 7, width + 14, TALL + 14, 6, cover, dark);
        g.fill(x - 4, y - 7, x + width + 4, y - 6, 0x55FFFFFF);
        // stitches in the leather
        for (int at = x - 2; at < x + width; at += 6) {
            g.fill(at, y - 4, at + 3, y - 3, 0x99F4D588);
            g.fill(at, y + TALL + 3, at + 3, y + TALL + 4, 0x99F4D588);
        }
        for (int i = 0; i < 4; i++) {
            int cx = i % 2 == 0 ? x - 7 : x + width + 7;
            int cy = i < 2 ? y - 7 : y + TALL + 7;
            for (int row = 0; row < 13; row++) {
                int reach = 13 - row;
                int ry = i < 2 ? cy + row : cy - row - 1;
                g.fill(i % 2 == 0 ? cx : cx - reach, ry, i % 2 == 0 ? cx + reach : cx, ry + 1, row < 2 ? 0xFFFFF0C0 : 0xFFD4A53A);
            }
            g.fill(i % 2 == 0 ? cx + 3 : cx - 5, i < 2 ? cy + 3 : cy - 5, i % 2 == 0 ? cx + 5 : cx - 3, i < 2 ? cy + 5 : cy - 3, 0xFF8A6615);
        }
    }

    private void paper(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + PAGE, y + TALL, paperColor);
        g.fill(x, y + TALL - 3, x + PAGE, y + TALL, edgeColor);
        g.fill(x + PAGE - 3, y, x + PAGE, y + TALL, edgeColor);
    }

    private static void spine(GuiGraphicsExtractor g, int spine, int top) {
        for (int i = 0; i < 6; i++) {
            int shade = (60 - i * 10) << 24;
            g.fill(spine - i - 1, top, spine - i, top + TALL, shade);
            g.fill(spine + i, top, spine + i + 1, top + TALL, shade);
        }
    }

    /** The front of the closed book. */
    private void closed(GuiGraphicsExtractor g, ItemStack album, int x, int y, int cover) {
        Ui.round(g, x, y, PAGE, TALL, 4, cover);
        g.fill(x + 8, y, x + 10, y + TALL, 0x55000000);
        g.outline(x + 16, y + 10, PAGE - 26, TALL - 20, 0xFFE8D9A8);
        picture(g, album, x + 33, y + 34, 70);
        centred(g, title(album), x + PAGE / 2 + 2, y + 120, 100, 0xFFFFF3D0);
    }

    private void picture(GuiGraphicsExtractor g, ItemStack album, int x, int y, int size) {
        Identifier art = DiscArt.square(Albums.art(album));
        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFFE8D9A8);
        if (art != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, art, x, y, 0, 0, size, size, size, size);
        } else {
            g.fill(x, y, x + size, y + size, 0xFF2A2030);
            record(g, album, x + size / 2, y + size / 2, 3, 0);
        }
    }

    private static void record(GuiGraphicsExtractor g, ItemStack disc, int cx, int cy, float scale, float angle) {
        DiscData data = DiscData.fromStack(disc);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().rotate(angle);
        if (data == null) {
            // not a record: the album's own picture
            g.pose().scale(scale, scale);
            g.item(disc, -8, -8);
        } else {
            // drawn flat, so that it is round whatever a resource pack or another mod does to the item
            int r = Math.round(8 * scale);
            round(g, r, 0xFF141318);
            round(g, r * 9 / 10, 0xFF26242E);
            round(g, r * 4 / 5, 0xFF17161D);
            Identifier art = DiscArt.circle(data.artHash());
            if (art != null) {
                int size = r * 3 / 2;
                g.blit(RenderPipelines.GUI_TEXTURED, art, -size / 2, -size / 2, 0, 0, size, size, size, size);
            } else {
                int label = data.hexColor().matches("#?[0-9a-fA-F]{6}")
                        ? 0xFF000000 | Integer.parseInt(data.hexColor().replace("#", ""), 16) : 0xFFC9962F;
                round(g, r / 2, label);
                // a mark on the label, so that turning can be seen
                g.fill(-1, -r / 2 + 2, 1, -r / 4, 0x66FFFFFF);
            }
            round(g, Math.max(1, r / 10), 0xFFE8E2D4);
        }
        g.pose().popMatrix();
    }

    private static void round(GuiGraphicsExtractor g, int r, int color) {
        for (int y = -r; y < r; y++) {
            int half = (int) Math.round(Math.sqrt(Math.max(0, r * r - (y + 0.5) * (y + 0.5))));
            g.fill(-half, y, half, y + 1, color);
        }
    }

    private void centred(GuiGraphicsExtractor g, String text, int cx, int y, int max, int color) {
        String shown = font.width(text) <= max ? text : font.plainSubstrByWidth(text, max - 6) + "..";
        g.text(font, shown, cx - font.width(shown) / 2, y, color, false);
    }

    /** One page, on its own paper if the writer chose one for it. */
    private void page(GuiGraphicsExtractor g, ItemStack album, int page, int side, int mouseX, int mouseY) {
        List<ItemStack> discs = Albums.discs(album);
        String colour = "";
        String print = "";
        background = "";
        if (single && page == 1) {
            background = AlbumBook.text(written, "introPicture");
            colour = AlbumBook.text(written, "introColor");
            print = AlbumBook.text(written, "introPattern");
        } else if (single && page > 1 && page / 2 - 1 < discs.size()) {
            DiscData data = DiscData.fromStack(discs.get(page / 2 - 1));
            if (data != null) {
                var note = AlbumBook.note(written, data.musicId());
                colour = AlbumBook.text(note, "color");
                print = AlbumBook.text(note, "pattern");
                background = AlbumBook.text(note, "picture");
            }
        }
        int[] before = {paperColor, edgeColor, ink, faint, accent};
        if (colour.length() == 7) {
            int rgb = Integer.parseInt(colour.substring(1), 16);
            boolean dark = (rgb >> 16) * 0.3 + (rgb >> 8 & 255) * 0.59 + (rgb & 255) * 0.11 < 128;
            paperColor = 0xFF000000 | rgb;
            edgeColor = shade(rgb, dark ? 0.65F : 0.86F);
            ink = dark ? 0xFFF0EDF7 : 0xFF241B14;
            faint = dark ? 0xFFB9B5C8 : 0xFF6B5B4C;
            accent = dark ? 0xFFFFE3A3 : 0xFF7A1F2B;
        }
        sheet(g, album, discs, page, side, print, mouseX, mouseY);
        paperColor = before[0];
        edgeColor = before[1];
        ink = before[2];
        faint = before[3];
        accent = before[4];
    }

    private static int shade(int rgb, float by) {
        return 0xFF000000 | (int) ((rgb >> 16) * by) << 16 | (int) ((rgb >> 8 & 255) * by) << 8 | (int) ((rgb & 255) * by);
    }

    /** The print on a page, faint enough to write over. */
    private void print(GuiGraphicsExtractor g, int x, int y, String kind) {
        int color = ink & 0x00FFFFFF | 0x2A000000;
        if (kind.equals("lines")) {
            for (int line = y + 42; line < y + TALL - 18; line += 10) {
                g.fill(x + 8, line, x + PAGE - 8, line + 1, color);
            }
        } else if (kind.equals("dots")) {
            for (int dy = 8; dy < TALL - 6; dy += 10) {
                for (int dx = 8; dx < PAGE - 6; dx += 10) {
                    g.fill(x + dx, y + dy, x + dx + 1, y + dy + 1, color | 0x50000000);
                }
            }
        } else if (kind.equals("stars")) {
            for (int i = 0; i < 26; i++) {
                int sx = x + 6 + i * 47 % (PAGE - 14);
                int sy = y + 6 + i * 71 % (TALL - 14);
                g.fill(sx - 2, sy, sx + 3, sy + 1, color);
                g.fill(sx, sy - 2, sx + 1, sy + 3, color);
            }
        } else if (kind.equals("waves")) {
            for (int row = y + 14; row < y + TALL - 8; row += 16) {
                for (int dx = 6; dx < PAGE - 6; dx += 2) {
                    int lift = (int) Math.round(2 * Math.sin(dx / 6.0));
                    g.fill(x + dx, row + lift, x + dx + 2, row + lift + 1, color);
                }
            }
        }
    }

    private void sheet(GuiGraphicsExtractor g, ItemStack album, List<ItemStack> discs, int page, int side, String print,
                       int mouseX, int mouseY) {
        int x = left() + side * PAGE;
        int y = top();
        paper(g, x, y);
        Identifier scene = background.length() == 64 ? DiscArt.square(background) : null;
        if (scene != null) {
            // stored square, stretched back to the shape of the page; a veil of paper keeps the writing readable
            g.blit(RenderPipelines.GUI_TEXTURED, scene, x, y, 0, 0, PAGE, TALL, PAGE, TALL);
            g.fill(x, y, x + PAGE, y + TALL, paperColor & 0x00FFFFFF | (side == 0 ? 0x30000000 : 0x8C000000));
        }
        print(g, x, y, print);
        if (page == 0) {
            picture(g, album, x + 30, y + 16, 72);
            centred(g, title(album), x + PAGE / 2, y + 96, PAGE - 16, ink);
            centred(g, Component.translatable("item.musicxcst.album.count", discs.size(), capacity(album)).getString(),
                    x + PAGE / 2, y + 108, PAGE - 16, faint);
            int line = y + 126;
            for (Component help : new Component[] {Component.translatable("screen.musicxcst.album.play"),
                    Component.translatable("screen.musicxcst.album.take"), Component.translatable("screen.musicxcst.album.put")}) {
                centred(g, help.getString(), x + PAGE / 2, line, PAGE - 12, faint);
                line += 11;
            }
            return;
        }
        if (single) {
            int index = (page - 1) / 2;
            if (page == 1) {
                // the right page of the cover: the foreword
                String intro = AlbumBook.text(written, "intro");
                paragraph(g, intro.isBlank() ? Component.translatable("screen.musicxcst.album.empty_intro").getString() : intro,
                        x + 10, y + 14, PAGE - 20, TALL - 36, intro.isBlank() ? faint : ink);
                return;
            }
            index = page / 2 - 1;
            if (side == 0) {
                one(g, album, discs, index, x, y, mouseX, mouseY);
            } else {
                story(g, album, discs, index, x, y);
            }
            return;
        }
        if (page > (capacity(album) + SLEEVES - 1) / SLEEVES) {
            return;
        }
        int playing = Albums.playing(album);
        for (int i = 0; i < SLEEVES; i++) {
            int index = (page - 1) * SLEEVES + i;
            if (index >= capacity(album)) {
                break;
            }
            int sx = x + 9 + i % 2 * 62;
            int sy = y + 10 + i / 2 * 50;
            if (index >= discs.size()) {
                g.outline(sx + 8, sy, 38, 36, edgeColor);
                centred(g, String.valueOf(index + 1), sx + 27, sy + 14, 30, edgeColor);
                continue;
            }
            boolean over = mouseX >= sx && mouseX < sx + 56 && mouseY >= sy && mouseY < sy + 48;
            slide[index] += ((over ? 1 : 0) - slide[index]) * 0.25F;
            float out = slide[index];
            // the record, further out of its sleeve and turning while the mouse rests on it
            record(g, discs.get(index), sx + 27 + Math.round(out * 12), sy + 18, 2,
                    out > 0.05F ? (Util.getMillis() % 2400) / 2400F * (float) (Math.PI * 2) * out : 0);
            g.fill(sx + 6, sy + 1, sx + 27, sy + 36, color(album));
            g.fill(sx + 6, sy + 1, sx + 8, sy + 36, 0x55000000);
            g.outline(sx + 6, sy + 1, 21, 35, 0xFF1C1410);
            if (index == playing) {
                g.fill(sx + 12, sy - 4, sx + 18, sy + 9, 0xFFC62F3A);
                g.fill(sx + 14, sy + 7, sx + 16, sy + 9, color(album));
            }
            DiscData data = DiscData.fromStack(discs.get(index));
            centred(g, data == null ? "?" : data.displayName(), sx + 28, sy + 39, 58, index == playing ? accent : ink);
        }
    }

    private String title(ItemStack album) {
        String own = AlbumBook.text(written, "title");
        return own.isBlank() ? album.getHoverName().getString() : own;
    }

    /** Wrapped text in a box; smaller if it would not fit, and cut where even that is not enough. */
    private void paragraph(GuiGraphicsExtractor g, String text, int x, int y, int width, int height, int color) {
        float scale = font.split(Component.literal(text), width).size() * 10 > height ? 0.75F : 1F;
        var lines = font.split(Component.literal(text), Math.round(width / scale));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        for (int i = 0; i < lines.size() && i * 10 < height / scale - 8; i++) {
            g.text(font, lines.get(i), 0, i * 10, color, false);
        }
        g.pose().popMatrix();
    }

    /** The right page of a song: its heading and what was written about it. */
    private void story(GuiGraphicsExtractor g, ItemStack album, List<ItemStack> discs, int index, int x, int y) {
        centred(g, String.valueOf(index * 2 + 3), x + PAGE / 2, y + TALL - 14, 40, faint);
        DiscData data = index < discs.size() ? DiscData.fromStack(discs.get(index)) : null;
        if (data == null) {
            paragraph(g, Component.translatable("screen.musicxcst.album.empty_page").getString(), x + 10, y + 14, PAGE - 20, 80, faint);
            return;
        }
        var note = AlbumBook.note(written, data.musicId());
        String heading = AlbumBook.text(note, "heading");
        String body = AlbumBook.text(note, "text");
        centred(g, heading.isBlank() ? data.displayName() : heading, x + PAGE / 2, y + 12, PAGE - 16, accent);
        g.fill(x + 24, y + 25, x + PAGE - 24, y + 26, edgeColor);
        paragraph(g, body.isBlank() ? Component.translatable("screen.musicxcst.album.empty_text").getString() : body,
                x + 10, y + 32, PAGE - 20, TALL - 52, body.isBlank() ? faint : ink);
    }

    /** How far the record has come out since its page arrived, 0 to 1. */
    private float arrived(int mouseX) {
        if (mouseX < 0) {
            return 0;
        }
        long at = turned == 0 ? opened + OPEN_MS : turned + TURN_MS;
        return ease((Util.getMillis() - at) / 550F);
    }

    /** One disc with a page to itself. */
    private void one(GuiGraphicsExtractor g, ItemStack album, List<ItemStack> discs, int index, int x, int y, int mouseX, int mouseY) {
        centred(g, index < discs.size() ? (index + 1) + " / " + discs.size() : "+", x + PAGE / 2, y + TALL - 14, 60, faint);
        if (index >= discs.size()) {
            g.outline(x + 26, y + 30, 80, 80, edgeColor);
            centred(g, String.valueOf(index + 1), x + PAGE / 2, y + 66, 40, edgeColor);
            return;
        }
        boolean over = mouseX >= x + 16 && mouseX < x + 116 && mouseY >= y + 20 && mouseY < y + 150;
        slide[index] += ((over ? 1 : 0) - slide[index]) * 0.2F;
        boolean playing = index == Albums.playing(album);
        long time = Util.getMillis();
        float out = arrived(mouseX) * (0.6F + 0.4F * slide[index]);
        float angle = (playing || slide[index] > 0.05F) ? (time % 2400) / 2400F * (float) (Math.PI * 2) : 0;
        DiscData data = DiscData.fromStack(discs.get(index));
        int jacket = data != null && data.hexColor().matches("#?[0-9a-fA-F]{6}")
                ? 0xFF000000 | Integer.parseInt(data.hexColor().replace("#", ""), 16) : color(album);
        // the record behind, its sleeve in front
        record(g, discs.get(index), x + 52 + Math.round(out * 44), y + 62, 4.3F, angle);
        g.fill(x + 17, y + 27, x + 91, y + 103, 0x44000000);
        Ui.shade(g, x + 14, y + 24, 74, 76, 3, jacket, 0xFF000000 | (jacket >> 1 & 0x7F7F7F));
        g.outline(x + 19, y + 29, 64, 66, 0x77FFFFFF);
        Identifier art = data == null ? null : DiscArt.square(data.artHash());
        if (art != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, art, x + 23, y + 34, 0, 0, 56, 56, 56, 56);
        } else {
            g.text(font, "\u266B", x + 47, y + 58, 0xCCFFFFFF, true);
        }
        if (playing) {
            g.fill(x + PAGE - 24, y, x + PAGE - 16, y + 24, 0xFFC62F3A);
            g.fill(x + PAGE - 22, y + 20, x + PAGE - 18, y + 24, paperColor);
            for (int i = 0; i < 13; i++) {
                int tall = 2 + (int) (7 * Math.abs(Math.sin(time / (130.0 + i * 17 % 60) + i * 1.7)));
                g.fill(x + 40 + i * 4, y + 116 - tall, x + 43 + i * 4, y + 116, accent);
            }
            for (int i = 0; i < 3; i++) {
                float rise = (time + i * 500) % 1500 / 1500F;
                g.text(font, "\u266A", x + 96 + i * 8 + (int) (4 * Math.sin(rise * 7)), y + 40 - (int) (rise * 26),
                        (int) (230 * (1 - rise) + 8) << 24 | accent & 0x00FFFFFF, false);
            }
        }
        centred(g, data == null ? "?" : data.displayName(), x + PAGE / 2, y + 122, PAGE - 16, playing ? accent : ink);
        if (data != null) {
            centred(g, data.ownerName(), x + PAGE / 2, y + 136, PAGE - 16, faint);
        }
    }

    /** The discs still in the inventory, under the book. */
    private void strip(GuiGraphicsExtractor g, ItemStack album, int mouseX, int mouseY, int bottom) {
        List<Integer> loose = loose();
        int start = width / 2 - loose.size() * 11;
        for (int i = 0; i < loose.size(); i++) {
            int x = start + i * 22;
            boolean over = mouseX >= x && mouseX < x + 22 && mouseY >= bottom + 8 && mouseY < bottom + 28;
            Ui.round(g, x + 1, bottom + 9 - (over ? 2 : 0), 20, 20, 3, over ? 0xCC000000 : 0x99000000);
            ItemStack disc = minecraft.player.getInventory().getItem(loose.get(i));
            g.item(disc, x + 3, bottom + 11 - (over ? 2 : 0));
            if (over) {
                DiscData data = DiscData.fromStack(disc);
                if (data != null) {
                    centred(g, data.displayName(), width / 2, bottom + 31, 220, 0xFFFFFFFF);
                }
            }
        }
    }
}
