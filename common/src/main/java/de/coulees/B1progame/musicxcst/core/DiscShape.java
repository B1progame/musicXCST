package de.coulees.B1progame.musicxcst.core;

import java.util.function.IntBinaryOperator;

/**
 * Lays square art onto the disc item, which is seen at an angle: either over the whole record or only on the
 * centre label. The shapes match the item textures (32 pixel grid). Colours are ARGB.
 */
public final class DiscShape {
    private static final double CENTER_X = 16.0;
    private static final double CENTER_Y = 15.0;
    private static final double RADIUS_X = 13.0;
    private static final double RADIUS_Y = 9.0;
    private static final double LABEL_X = 5.6;
    private static final double LABEL_Y = 3.9;
    private static final double HOLE = 0.14;
    private static final int EDGE = 0xFF1B1B20;

    private DiscShape() {
    }

    /**
     * The whole record made of the art. Erased (transparent) parts stay see-through: nothing is drawn behind
     * them, and the edge of the disc follows the shape that is left.
     *
     * @param size the size of the result and of the art
     * @param art  colour of the art at (x, y)
     * @return the pixels of the result, row by row
     */
    public static int[] picture(int size, IntBinaryOperator art) {
        int[] pixels = lay(size, art, RADIUS_X, RADIUS_Y);
        int depth = Math.max(1, (int) Math.round(size * 1.5 / 32));
        for (int y = size - 1; y >= 0; y--) {
            for (int x = 0; x < size; x++) {
                if (pixels[y * size + x] != 0) {
                    continue;
                }
                for (int up = 1; up <= depth && y >= up; up++) {
                    int above = pixels[(y - up) * size + x];
                    if (above != 0 && above != EDGE) {
                        pixels[y * size + x] = EDGE;
                        break;
                    }
                }
            }
        }
        return pixels;
    }

    /** The art on the centre label of a vinyl record. */
    public static int[] label(int size, IntBinaryOperator art) {
        return lay(size, art, LABEL_X, LABEL_Y);
    }

    private static int[] lay(int size, IntBinaryOperator art, double radiusX, double radiusY) {
        int[] pixels = new int[size * size];
        double unit = 32.0 / size;
        for (int y = 0; y < size; y++) {
            double dy = ((y + 0.5) * unit - CENTER_Y) / radiusY;
            double holeY = ((y + 0.5) * unit - CENTER_Y) / RADIUS_Y;
            for (int x = 0; x < size; x++) {
                double dx = ((x + 0.5) * unit - CENTER_X) / radiusX;
                double holeX = ((x + 0.5) * unit - CENTER_X) / RADIUS_X;
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance > 1.0 || holeX * holeX + holeY * holeY < HOLE * HOLE) {
                    continue;
                }
                int color = art.applyAsInt(
                        Math.min(size - 1, (int) ((dx + 1) / 2 * size)),
                        Math.min(size - 1, (int) ((dy + 1) / 2 * size)));
                if (color >>> 24 < 128) {
                    continue;
                }
                // a little shine, top left and bottom right
                double angle = Math.atan2(dy, dx);
                double light = distance > 0.45 && (Math.abs(angle + 2.35) < 0.24 || Math.abs(angle - 0.8) < 0.24) ? 1.18 : 1.0;
                pixels[y * size + x] = 0xFF000000 | shade(color >> 16, light) << 16
                        | shade(color >> 8, light) << 8 | shade(color, light);
            }
        }
        return pixels;
    }

    /**
     * Averages a square picture down to {@code target} pixels. Colours are weighted by their opacity, so erased
     * parts do not darken their neighbours.
     */
    public static int[] shrink(IntBinaryOperator source, int size, int target) {
        int[] pixels = new int[target * target];
        for (int y = 0; y < target; y++) {
            int top = y * size / target;
            int bottom = Math.max(top + 1, (y + 1) * size / target);
            for (int x = 0; x < target; x++) {
                int left = x * size / target;
                int right = Math.max(left + 1, (x + 1) * size / target);
                long alpha = 0;
                long red = 0;
                long green = 0;
                long blue = 0;
                for (int sy = top; sy < bottom; sy++) {
                    for (int sx = left; sx < right; sx++) {
                        int color = source.applyAsInt(sx, sy);
                        int a = color >>> 24;
                        alpha += a;
                        red += (long) a * (color >> 16 & 0xFF);
                        green += (long) a * (color >> 8 & 0xFF);
                        blue += (long) a * (color & 0xFF);
                    }
                }
                if (alpha > 0) {
                    int count = (bottom - top) * (right - left);
                    pixels[y * target + x] = (int) (alpha / count) << 24 | (int) (red / alpha) << 16
                            | (int) (green / alpha) << 8 | (int) (blue / alpha);
                }
            }
        }
        return pixels;
    }

    private static int shade(int channel, double light) {
        return Math.min(255, (int) ((channel & 0xFF) * light));
    }
}
