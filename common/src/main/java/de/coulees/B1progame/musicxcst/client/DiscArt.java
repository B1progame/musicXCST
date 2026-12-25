package de.coulees.B1progame.musicxcst.client;

import com.mojang.blaze3d.platform.NativeImage;
import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.core.DiscShape;
import de.coulees.B1progame.musicxcst.data.DiscData;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;

/** The textures of disc art. Big pictures are prepared off the game thread so nothing stutters. */
public final class DiscArt {
    /** The largest texture drawn on the item; art up to 2048 px is averaged down to this. */
    private static final int ITEM_MAX = 1024;

    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static final Set<String> LOADING = new HashSet<>();

    /** A square picture, ready to be drawn. */
    public record Picture(int size, int[] pixels) {
    }

    private DiscArt() {
    }

    /** The art layer of this disc, or null if it has none (or it is still being loaded). */
    public static Identifier texture(ItemStack stack) {
        DiscData disc = DiscData.fromStack(stack);
        if (disc == null || disc.invalid()) {
            return null;
        }
        if (!disc.artHash().isEmpty()) {
            return fromFile(disc.artHash(), disc.style());
        }
        var own = DiscData.tag(stack);
        return own == null ? null : fromOldPixels(own, disc.style());
    }

    /** The full circle of art, for the players on screen. Null while loading. */
    public static Identifier circle(String hash) {
        if (hash.isEmpty()) {
            return null;
        }
        String key = hash + "_circle";
        Identifier known = TEXTURES.get(key);
        if (known == null) {
            load(key, hash, image -> round(decode(image, 256)));
        }
        return known;
    }

    /** The art as a square picture (a preview of the film on a screen). Null while loading. */
    public static Identifier square(String hash) {
        if (hash.isEmpty()) {
            return null;
        }
        String key = hash + "_square";
        Identifier known = TEXTURES.get(key);
        if (known == null) {
            load(key, hash, image -> decode(image, 256));
        }
        return known;
    }

    private static Identifier fromFile(String hash, int style) {
        String key = hash + "_" + style;
        Identifier known = TEXTURES.get(key);
        if (known == null) {
            load(key, hash, image -> layer(image, style));
        }
        return known;
    }

    private static void load(String key, String hash, Function<NativeImage, Picture> make) {
        if (LOADING.contains(key)) {
            return;
        }
        if (!Downloads.has(Packets.ART, hash)) {
            Downloads.request(Packets.ART, hash, -1);
            return;
        }
        LOADING.add(key);
        var file = Downloads.path(Packets.ART, hash);
        Util.nonCriticalIoPool().execute(() -> {
            try (InputStream input = Files.newInputStream(file); NativeImage image = NativeImage.read(input)) {
                if (image.getWidth() != image.getHeight()) {
                    return;
                }
                Picture picture = make.apply(image);
                Minecraft.getInstance().execute(() -> {
                    register(key, picture);
                    LOADING.remove(key);
                });
            } catch (IOException | IllegalArgumentException exception) {
                // stays in LOADING, so a broken file is not read again every frame
                Musicxcst.LOGGER.warn("Unreadable disc art {}: {}", hash, exception.getMessage());
            }
        });
    }

    /** The art shaped for each of the three looks. Call from a background thread. */
    public static Picture[] previews(byte[] png) throws IOException {
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(png))) {
            return new Picture[] {layer(image, DiscData.RETRO), layer(image, DiscData.VINYL),
                    layer(image, DiscData.PICTURE, 256)};
        }
    }

    private static Picture layer(NativeImage image, int style) {
        return layer(image, style, ITEM_MAX);
    }

    private static Picture layer(NativeImage image, int style, int max) {
        Picture scaled = decode(image, style == DiscData.RETRO ? 16 : style == DiscData.VINYL ? 64 : max);
        IntBinaryOperator art = sample(scaled.pixels, scaled.size);
        return new Picture(scaled.size, style == DiscData.PICTURE
                ? DiscShape.picture(scaled.size, art)
                : DiscShape.label(scaled.size, art));
    }

    /** The image at no more than {@code max} pixels. */
    private static Picture decode(NativeImage image, int max) {
        int width = image.getWidth();
        int size = Math.min(max, width);
        return new Picture(size, DiscShape.shrink(image::getPixel, width, size));
    }

    private static IntBinaryOperator sample(int[] pixels, int size) {
        return (x, y) -> pixels[y * size + x];
    }

    private static Picture round(Picture square) {
        double middle = square.size / 2.0;
        for (int y = 0; y < square.size; y++) {
            for (int x = 0; x < square.size; x++) {
                double distance = Math.hypot(x + 0.5 - middle, y + 0.5 - middle) / middle;
                if (distance > 1 || distance < 0.07) {
                    square.pixels[y * square.size + x] = 0;
                }
            }
        }
        return square;
    }

    /** Discs written before 1.0 stored their art as ARGB values in the item. */
    private static Identifier fromOldPixels(CompoundTag tag, int style) {
        if (tag == null) {
            return null;
        }
        int[] pixels = tag.getIntArray("designPixels").orElse(null);
        int width = tag.getIntOr("designWidth", 16);
        if (pixels == null || width < 16 || width > 128 || pixels.length != width * width
                || !(tag.getBooleanOr("designCustomEditor", false) || tag.getBooleanOr("designImported", false))) {
            // untouched blank and theme designs use the new vinyl look
            return null;
        }
        String key = "old" + Integer.toHexString(Arrays.hashCode(pixels)) + "_" + style;
        Identifier known = TEXTURES.get(key);
        if (known != null) {
            return known;
        }
        // The old drawing was already the disc seen at an angle: cover the old disc area with it.
        int size = Math.max(64, width);
        IntBinaryOperator art = (x, y) -> {
            int oldX = (int) ((1 + 14.0 * x / size) * width / 16);
            int oldY = (int) ((3 + 10.0 * y / size) * width / 16);
            return pixels[Math.min(width - 1, oldY) * width + Math.min(width - 1, oldX)];
        };
        return register(key, new Picture(size,
                style == DiscData.PICTURE ? DiscShape.picture(size, art) : DiscShape.label(size, art)));
    }

    /** Puts a picture on the graphics card under a name; call on the game thread. */
    public static Identifier register(String key, Picture picture) {
        NativeImage image = new NativeImage(picture.size, picture.size, true);
        for (int y = 0; y < picture.size; y++) {
            for (int x = 0; x < picture.size; x++) {
                image.setPixel(x, y, picture.pixels[y * picture.size + x]);
            }
        }
        Identifier id = Musicxcst.id("disc_art/" + key);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
        TEXTURES.put(key, id);
        return id;
    }
}
