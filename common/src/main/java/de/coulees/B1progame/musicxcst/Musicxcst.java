package de.coulees.B1progame.musicxcst;

import de.coulees.B1progame.musicxcst.server.MusicServer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Musicxcst {
    public static final String MOD_ID = "musicxcst";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final int DISC_SCHEMA_VERSION = 3;
    public static final String DISC_DATA_KEY = "musicxcst_disc";
    public static final MusicServer SERVER = new MusicServer();

    /** One background thread for file work, so writes keep their order. */
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "musicxcst-io");
        thread.setDaemon(true);
        return thread;
    });
    private static Platform platform;

    private Musicxcst() {
    }

    public static void init(Platform loader) {
        platform = loader;
    }

    public static Platform platform() {
        return platform;
    }

    public static ExecutorService io() {
        return IO;
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
