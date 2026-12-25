package de.coulees.B1progame.musicxcst.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Set;

/**
 * What a player wrote into an album: its title, a foreword, the look of the paper and a heading and a text for
 * each song. It is kept as JSON on the item; {@link #clean} is the only way in, so everything stays short.
 */
public final class AlbumBook {
    public static final int TITLE = 32;
    public static final int INTRO = 400;
    public static final int HEADING = 48;
    public static final int TEXT = 400;
    public static final int THEMES = 4;
    /** The whole book has to fit into one packet to the server. */
    public static final int MAX_BYTES = 30_000;

    private AlbumBook() {
    }

    public static JsonObject read(String json) {
        try {
            JsonElement parsed = JsonParser.parseString(json == null || json.isBlank() ? "{}" : json);
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException broken) {
            return new JsonObject();
        }
    }

    public static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    public static int theme(JsonObject book) {
        try {
            return book.has("theme") ? Math.floorMod(book.get("theme").getAsInt(), THEMES) : 0;
        } catch (RuntimeException broken) {
            return 0;
        }
    }

    /** The heading and text of one song; empty if nothing was written. */
    public static JsonObject note(JsonObject book, String musicId) {
        JsonElement notes = book.get("notes");
        if (notes == null || !notes.isJsonObject()) {
            return new JsonObject();
        }
        JsonElement note = notes.getAsJsonObject().get(musicId);
        return note != null && note.isJsonObject() ? note.getAsJsonObject() : new JsonObject();
    }

    private static String cut(String value, int max) {
        String plain = value.replace("\u00a7", "").replace("\r", "");
        return plain.length() <= max ? plain : plain.substring(0, max);
    }

    private static final Set<String> PATTERNS = Set.of("lines", "dots", "stars", "waves");

    private static String colour(String value) {
        return value.matches("#[0-9a-fA-F]{6}") ? value : "";
    }

    private static String pattern(String value) {
        return PATTERNS.contains(value) ? value : "";
    }

    /** A picture is named by the fingerprint of its file, the same as disc art. */
    private static String picture(String value) {
        return value.matches("[0-9a-f]{64}") ? value : "";
    }

    /** Every page picture a cleaned book names. */
    public static Set<String> pictures(String json) {
        JsonObject book = read(json);
        Set<String> found = new java.util.LinkedHashSet<>();
        found.add(picture(text(book, "introPicture")));
        JsonElement notes = book.get("notes");
        if (notes != null && notes.isJsonObject()) {
            for (var entry : notes.getAsJsonObject().entrySet()) {
                found.add(picture(text(note(book, entry.getKey()), "picture")));
            }
        }
        found.remove("");
        return found;
    }

    /** Only the known fields, cut to length, and only notes for songs that are in the album. */
    public static String clean(String json, Set<String> songs) {
        JsonObject in = read(json);
        JsonObject out = new JsonObject();
        out.addProperty("title", cut(text(in, "title"), TITLE).replace('\n', ' '));
        out.addProperty("intro", cut(text(in, "intro"), INTRO));
        out.addProperty("theme", theme(in));
        out.addProperty("introColor", colour(text(in, "introColor")));
        out.addProperty("introPattern", pattern(text(in, "introPattern")));
        out.addProperty("introPicture", picture(text(in, "introPicture")));
        JsonObject notes = new JsonObject();
        for (String song : songs) {
            JsonObject from = note(in, song);
            String heading = cut(text(from, "heading"), HEADING).replace('\n', ' ');
            String body = cut(text(from, "text"), TEXT);
            String paint = colour(text(from, "color"));
            String print = pattern(text(from, "pattern"));
            String image = picture(text(from, "picture"));
            if (!heading.isBlank() || !body.isBlank() || !paint.isEmpty() || !print.isEmpty() || !image.isEmpty()) {
                JsonObject note = new JsonObject();
                note.addProperty("heading", heading);
                note.addProperty("text", body);
                note.addProperty("color", paint);
                note.addProperty("pattern", print);
                note.addProperty("picture", image);
                notes.add(song, note);
            }
        }
        out.add("notes", notes);
        return out.toString();
    }
}
