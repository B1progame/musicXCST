package de.coulees.B1progame.musicxcst.client;

import de.coulees.B1progame.musicxcst.Musicxcst;
import de.coulees.B1progame.musicxcst.ffmpeg.Ffmpeg;
import de.coulees.B1progame.musicxcst.ffmpeg.FfmpegInstall;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** The player's own FFmpeg: finding it and downloading it. Only this computer needs one, never the server. */
public final class ClientFfmpeg {
    private static volatile Thread installer;
    private static volatile double progress;
    private static volatile Component status = Component.empty();

    private ClientFfmpeg() {
    }

    private static Path config() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config");
    }

    private static Path folder() {
        return config().resolve(Musicxcst.MOD_ID).resolve("ffmpeg");
    }

    /** Blocking: call from a background thread. */
    public static Optional<Ffmpeg> find() {
        return Ffmpeg.find(ClientSettings.ffmpegPath(), folder());
    }

    public static boolean canDownload() {
        return FfmpegInstall.assetName(System.getProperty("os.name", ""), System.getProperty("os.arch", "")).isPresent();
    }

    public static boolean installing() {
        return installer != null;
    }

    public static double progress() {
        return progress;
    }

    public static Component status() {
        return status;
    }

    public static synchronized void install() {
        if (installer != null) {
            return;
        }
        progress = 0;
        status = Component.translatable("screen.musicxcst.ffmpeg.downloading");
        Path target = folder();
        Thread thread = new Thread(() -> {
            try {
                FfmpegInstall.install(target, value -> progress = value);
                status = Component.translatable("screen.musicxcst.ffmpeg.ready");
            } catch (InterruptedException exception) {
                status = Component.translatable("screen.musicxcst.ffmpeg.cancelled");
            } catch (IOException exception) {
                Musicxcst.LOGGER.warn("FFmpeg download failed", exception);
                status = Component.translatable("screen.musicxcst.ffmpeg.failed", exception.getMessage());
            } finally {
                installer = null;
            }
        }, "musicxcst-ffmpeg-download");
        thread.setDaemon(true);
        installer = thread;
        thread.start();
    }

    public static void cancel() {
        Thread thread = installer;
        if (thread != null) {
            thread.interrupt();
        }
    }
}
