package de.coulees.B1progame.musicxcst.client;

import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The system's "open file" window. It answers later, so the game keeps running. */
public final class FileDialog {
    // SDL reads the filters after the call returns, so they are kept for the life of the game.
    private static final Map<List<String>, SDL_DialogFileFilter.Buffer> FILTERS = new HashMap<>();
    private static final SDL_DialogFileCallback CALLBACK = SDL_DialogFileCallback.create(FileDialog::answered);

    private static volatile Consumer<Path> chosen;

    private FileDialog() {
    }

    /** Must be called on the game thread. */
    public static void open(List<String> extensions, Consumer<Path> picked) {
        chosen = picked;
        SDL_DialogFileFilter.Buffer filters = FILTERS.computeIfAbsent(extensions, key -> {
            SDL_DialogFileFilter.Buffer buffer = SDL_DialogFileFilter.calloc(1);
            buffer.get(0).name(MemoryUtil.memUTF8(String.join(", ", key))).pattern(MemoryUtil.memUTF8(String.join(";", key)));
            return buffer;
        });
        SDLDialog.SDL_ShowOpenFileDialog(CALLBACK, 0L, Minecraft.getInstance().getWindow().handle(), filters, (CharSequence) null, false);
    }

    private static void answered(long userData, long fileList, int filter) {
        long first = fileList == 0L ? 0L : MemoryUtil.memGetAddress(fileList);
        if (first == 0L) {
            return;
        }
        Path path = Path.of(MemoryUtil.memUTF8(first));
        Consumer<Path> target = chosen;
        Minecraft.getInstance().execute(() -> target.accept(path));
    }
}
