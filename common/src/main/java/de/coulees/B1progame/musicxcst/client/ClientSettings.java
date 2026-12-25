package de.coulees.B1progame.musicxcst.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.coulees.B1progame.musicxcst.Musicxcst;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** This player's own choices, in config/musicxcst-client.json. Other keys in the file are kept. */
public final class ClientSettings {
    public enum NowPlaying { CARD, COMPACT, OFF }

    private static JsonObject values;

    private ClientSettings() {
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("musicxcst-client.json");
    }

    private static synchronized JsonObject values() {
        if (values == null) {
            values = new JsonObject();
            if (Files.isRegularFile(file())) {
                try {
                    values = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
                } catch (IOException | RuntimeException exception) {
                    Musicxcst.LOGGER.warn("Ignoring {}: {}", file(), exception.getMessage());
                }
            }
        }
        return values;
    }

    private static synchronized String get(String key, String fallback) {
        return values().has(key) && values().get(key).isJsonPrimitive() ? values().get(key).getAsString() : fallback;
    }

    private static synchronized void set(String key, String value) {
        values().addProperty(key, value);
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(values()));
        } catch (IOException exception) {
            Musicxcst.LOGGER.warn("Could not save {}: {}", file(), exception.getMessage());
        }
    }

    public static String ffmpegPath() {
        return get("ffmpegPath", "");
    }

    /** The rounded "modern" style, or else the hand drawn one, which is the default. */
    public static boolean modern() {
        return "modern".equals(get("uiStyle", "original"));
    }

    public static void toggleStyle() {
        set("uiStyle", modern() ? "original" : "modern");
    }

    /** Minecraft's own popup at the top right, or the mod's card that stays in the corner while a song plays. */
    public enum PopupStyle { TOAST, CARD }

    public static PopupStyle popupStyle() {
        return "card".equals(get("popupStyle", "toast")) ? PopupStyle.CARD : PopupStyle.TOAST;
    }

    public static void togglePopupStyle() {
        set("popupStyle", popupStyle() == PopupStyle.CARD ? "toast" : "card");
    }

    /** Whether the now playing popup shows the song's progress bar. */
    public static boolean popupBar() {
        return !"off".equals(get("popupBar", "on"));
    }

    public static void togglePopupBar() {
        set("popupBar", popupBar() ? "off" : "on");
    }

    /** Little music notes rising from a speaker or jukebox while it plays. */
    public static boolean noteEffects() {
        return !"off".equals(get("noteEffects", "on"));
    }

    public static void toggleNoteEffects() {
        set("noteEffects", noteEffects() ? "off" : "on");
    }

    /** The screen trembles a little near a loud subwoofer. */
    public static boolean bassShake() {
        return !"off".equals(get("bassShake", "on"));
    }

    public static void toggleBassShake() {
        set("bassShake", bassShake() ? "off" : "on");
    }

    private static final int[][] FILM_SIZES = {{640, 360}, {854, 480}, {1280, 720}, {1920, 1080}, {2560, 1440}, {3840, 2160}};
    private static final int[] FILM_FPS = {15, 24, 30, 60};

    /** 0 to 4: 360p, 480p, 720p, 1080p, 1440p. Used when a film is uploaded and for the picture size on TVs. */
    public static int filmSize() {
        try {
            return Math.max(0, Math.min(FILM_SIZES.length - 1, Integer.parseInt(get("filmRes", "1"))));
        } catch (NumberFormatException exception) {
            return 1;
        }
    }

    /** The largest setting a film of this size can use: the last one it reaches in height or in width. */
    public static int largestSize(int width, int height) {
        int best = 0;
        for (int i = 0; i < FILM_SIZES.length; i++) {
            if (width <= 0 || height <= 0 || FILM_SIZES[i][1] <= height + 8 || FILM_SIZES[i][0] <= width + 8) {
                best = i;
            }
        }
        return best;
    }

    public static int largestRate(int fps) {
        int best = 0;
        for (int i = 0; i < FILM_FPS.length; i++) {
            if (fps <= 0 || FILM_FPS[i] <= fps) {
                best = i;
            }
        }
        return best;
    }

    public static int[] filmDimensions(int largest) {
        return FILM_SIZES[Math.min(filmSize(), largest)];
    }

    public static String filmName(int largest) {
        int height = filmDimensions(largest)[1];
        return height == 2160 ? "4K" : height + "p";
    }

    public static int filmFps(int largest) {
        return FILM_FPS[Math.min(filmRate(), largest)];
    }

    /** The next setting, going round again after the largest one this film can use. */
    public static void cycleFilmSize(int largest) {
        int shown = Math.min(filmSize(), largest);
        set("filmRes", String.valueOf(shown >= largest ? 0 : shown + 1));
    }

    public static void cycleFilmRate(int largest) {
        int shown = Math.min(filmRate(), largest);
        set("filmFps", String.valueOf(shown >= largest ? 0 : shown + 1));
    }

    public static void cycleFilmSize() {
        set("filmRes", String.valueOf((filmSize() + 1) % FILM_SIZES.length));
    }

    public static int[] filmDimensions() {
        return FILM_SIZES[filmSize()];
    }

    /** "360p", "1080p" or "4K". */
    public static String filmName() {
        int height = filmDimensions()[1];
        return height == 2160 ? "4K" : height + "p";
    }

    /** 0 to 3: pictures per second (15, 24, 30 or 60). */
    public static int filmRate() {
        try {
            return Math.max(0, Math.min(FILM_FPS.length - 1, Integer.parseInt(get("filmFps", "0"))));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    public static void cycleFilmRate() {
        set("filmFps", String.valueOf((filmRate() + 1) % FILM_FPS.length));
    }

    public static int filmFps() {
        return FILM_FPS[filmRate()];
    }

    public static NowPlaying nowPlaying() {
        try {
            return NowPlaying.valueOf(get("nowPlaying", "CARD"));
        } catch (IllegalArgumentException exception) {
            return NowPlaying.CARD;
        }
    }

    public static void cycleNowPlaying() {
        set("nowPlaying", NowPlaying.values()[(nowPlaying().ordinal() + 1) % NowPlaying.values().length].name());
    }
}
