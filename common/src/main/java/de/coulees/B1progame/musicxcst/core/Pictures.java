package de.coulees.B1progame.musicxcst.core;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Turns any picture file into disc art: cut to a square and at most 2048 pixels, as PNG. */
public final class Pictures {
    private Pictures() {
    }

    public static byte[] squarePng(Path file) throws IOException {
        if (Files.size(file) > 40L * 1024 * 1024) {
            throw new IOException("The picture is too large.");
        }
        BufferedImage source = ImageIO.read(file.toFile());
        if (source == null) {
            throw new IOException("Unsupported picture format.");
        }
        int side = Math.min(source.getWidth(), source.getHeight());
        int size = Math.max(ArtStore.MIN_SIZE, Math.min(ArtStore.MAX_SIZE, side));
        BufferedImage square = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = square.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int left = (source.getWidth() - side) / 2;
        int top = (source.getHeight() - side) / 2;
        graphics.drawImage(source, 0, 0, size, size, left, top, left + side, top + side, null);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(square, "png", output);
        return output.toByteArray();
    }
}
