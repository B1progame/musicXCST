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
