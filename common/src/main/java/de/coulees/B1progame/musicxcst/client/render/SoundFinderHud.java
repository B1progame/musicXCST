package de.coulees.B1progame.musicxcst.client.render;

import de.coulees.B1progame.musicxcst.client.Playback;
import de.coulees.B1progame.musicxcst.init.Content;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * While the sound finder is in a hand, a ring around the crosshair shows where every playing device is: up is
 * ahead. The bars move with the music, grow with how loud it is here, and the little line shows which way the
 * speakers point.
 */
public final class SoundFinderHud {
    private static final int RING = 58;
    private static final int[] COLORS = {0xFF5FE3FF, 0xFFFF6AD5, 0xFF7CFF9B, 0xFFFFC857, 0xFFB08CFF, 0xFFFF7A6B};

    private SoundFinderHud() {
    }

    private static boolean overlaps(List<int[]> written, int left, int top, int wide) {
        for (int[] other : written) {
            if (left < other[0] + other[2] + 3 && other[0] < left + wide + 3 && Math.abs(top - other[1]) < 10) {
                return true;
            }
        }
        return false;
    }

    public static void extract(GuiGraphicsExtractor g) {
        Minecraft minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.gui.screen() != null || minecraft.gui.hud.isHidden()
                || !player.getMainHandItem().is(Content.SOUND_FINDER) && !player.getOffhandItem().is(Content.SOUND_FINDER)) {
            return;
        }
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        for (int i = 0; i < 72; i++) {
            double a = i * Math.PI / 36;
            int x = cx + (int) Math.round(Math.sin(a) * RING);
            int y = cy - (int) Math.round(Math.cos(a) * RING);
            g.fill(x, y, x + 1, y + 1, 0x66FFFFFF);
        }
        Vec3 eye = player.getEyePosition();
        List<Playback.Heard> sources = Playback.heard(eye);
        // the written distances must not lie on top of each other when two boxes are in the same direction
        List<int[]> written = new java.util.ArrayList<>();
        for (int n = 0; n < sources.size() && n < 8; n++) {
            Playback.Heard source = sources.get(n);
            double dx = source.seen().x - eye.x;
            double dz = source.seen().z - eye.z;
            float bearing = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float angle = (float) Math.toRadians(Mth.wrapDegrees(bearing - player.getYRot()));
            int color = COLORS[n % COLORS.length];
            // behind a wall the rays are thin and dim; round a corner they point at the opening and show a bend mark
            float strength = Mth.clamp(0.35F + 0.65F * source.open(), 0.35F, 1F);
            int shown = ((int) (255 * strength) << 24) | color & 0x00FFFFFF;
            float pulse = 1F + 0.12F * (float) Math.sin(net.minecraft.util.Util.getMillis() / 180.0 + n);
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate(angle);
            for (int i = 0; i < 7; i++) {
                g.pose().pushMatrix();
                g.pose().rotate((i - 3) * 0.075F);
                float band = source.bands().length > i ? source.bands()[i] : 0;
                int length = 3 + Math.round(20 * pulse * band * Math.min(1, 0.3F + source.loud()));
                int half = source.open() < 0.5F ? 1 : 2;
                g.fill(-half, -RING - 2 - length, half, -RING - 2, shown);
                g.pose().popMatrix();
            }
            g.pose().popMatrix();
            int x = cx + (int) Math.round(Math.sin(angle) * (RING - 10));
            int y = cy - (int) Math.round(Math.cos(angle) * (RING - 10));
            if (!Float.isNaN(source.front())) {
                g.pose().pushMatrix();
                g.pose().translate(x, y);
                g.pose().rotate((float) Math.toRadians(Mth.wrapDegrees(source.front() - player.getYRot())));
                g.fill(-1, -8, 1, 0, color);
                g.fill(-3, -6, 3, -5, color);
                g.pose().popMatrix();
            }
            g.fill(x - 2, y - 2, x + 2, y + 2, shown);
            if (source.bent()) {
                // a small bend: the sound comes round a corner
                g.fill(x + 4, y - 1, x + 8, y, color);
                g.fill(x + 7, y - 1, x + 8, y + 3, color);
            }
            double height = source.at().y - eye.y;
            String text = Math.round(Math.sqrt(dx * dx + height * height + dz * dz)) + "m "
                    + Math.round(source.loud() * 100) + "%" + (height > 3 ? " \u2191" : height < -3 ? " \u2193" : "") + (source.bent() ? " ~" : source.open() < 0.5F ? " wall" : "");
            int tx = cx + (int) Math.round(Math.sin(angle) * (RING + 44));
            int ty = cy - (int) Math.round(Math.cos(angle) * (RING + 34));
            int wide = minecraft.font.width(text);
            int left = tx - wide / 2;
            int top = ty - 4;
            int step = Math.cos(angle) >= 0 ? -10 : 10;
            for (int tries = 0; tries < 8 && overlaps(written, left, top, wide); tries++) {
                top += step;
            }
            written.add(new int[] {left, top, wide});
            g.text(minecraft.font, text, left, top, color, true);
        }
        if (sources.isEmpty()) {
            String none = net.minecraft.network.chat.Component.translatable("hud.musicxcst.sound_finder.quiet").getString();
            g.text(minecraft.font, none, cx - minecraft.font.width(none) / 2, cy + RING + 8, 0xFFFFFFFF, true);
        }
    }
}
