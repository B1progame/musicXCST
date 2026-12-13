package de.coulees.B1progame.musicxcst.client.screen;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.client.DiscArt;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/** The moving parts of the jukebox screen and the now playing card. Everything is timed per frame. */
public final class Player {
    private static final Identifier RECORD = Musicxcst.id("textures/gui/record.png");
    private static final Identifier GLOSS = Musicxcst.id("textures/gui/record_gloss.png");
    private static final Identifier LABEL = Musicxcst.id("textures/gui/record_label.png");

    private final float[] shown = new float[8];
    private long lastFrame;
    private double angle;

    /** Seconds since the previous frame, at most a tenth so that a pause does not make things jump. */
    public float frame() {
        long now = System.nanoTime();
        float passed = lastFrame == 0 ? 0 : Math.min(0.1F, (now - lastFrame) / 1_000_000_000F);
        lastFrame = now;
        return passed;
    }

    /** A record seen from above; it turns while {@code playing}. */
    public void record(GuiGraphicsExtractor g, int centerX, int centerY, int radius, String artHash,
                       boolean playing, float passed) {
        if (playing) {
            angle = (angle + passed * Math.PI * 2 / 1.8) % (Math.PI * 2);
        }
        Identifier art = DiscArt.circle(artHash);
        g.pose().pushMatrix();
        g.pose().translate(centerX, centerY);
        g.pose().rotate((float) angle);
        int size = radius * 2;
        g.blit(RenderPipelines.GUI_TEXTURED, RECORD, -radius, -radius, 0, 0, size, size, 128, 128, 128, 128);
        if (art == null) {
            g.blit(RenderPipelines.GUI_TEXTURED, LABEL, -radius, -radius, 0, 0, size, size, 128, 128, 128, 128, 0xFF000000 | Ui.ACCENT);
        } else {
            int inner = radius * 4 / 5;
            g.blit(RenderPipelines.GUI_TEXTURED, art, -inner, -inner, 0, 0, inner * 2, inner * 2, 256, 256, 256, 256);
        }
        g.pose().popMatrix();
        // not rotated: the light does not turn with the record
        g.blit(RenderPipelines.GUI_TEXTURED, GLOSS, centerX - radius, centerY - radius, 0, 0, size, size, 128, 128, 128, 128);
    }

    /** Equalizer bars that rise at once and fall gently. */
    public void equalizer(GuiGraphicsExtractor g, int x, int y, int width, int height, float[] bands, float passed) {
        int step = width / shown.length;
        for (int i = 0; i < shown.length; i++) {
            float target = bands == null ? 0 : bands[i];
            shown[i] = Math.max(target, shown[i] - passed * 2.2F);
            int tall = Math.max(1, Math.round(shown[i] * height));
            Ui.round(g, x + i * step, y + height - tall, Math.max(1, step - (step > 3 ? 2 : 1)), tall, step > 6 ? 2 : 0,
                    Ui.modern() ? Ui.ACCENT : 0xFF59B84A);
        }
    }

    public static String time(long millis) {
        long seconds = millis / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
