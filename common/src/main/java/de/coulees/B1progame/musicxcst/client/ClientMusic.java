package de.coulees.B1progame.musicxcst.client;

import de.coulees.B1progame.musicxcst.client.render.NowPlayingToast;
import de.coulees.B1progame.musicxcst.client.screen.CdWriterScreen;
import de.coulees.B1progame.musicxcst.client.screen.JukeboxScreen;
import de.coulees.B1progame.musicxcst.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** The client side of the mod: every message from the server arrives here. */
public final class ClientMusic {
    private static List<Packets.Song> songs = List.of();

    private ClientMusic() {
    }

    public static void send(CustomPacketPayload payload) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            connection.send(new ServerboundCustomPayloadPacket(payload));
        }
    }

    public static void message(Component text) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendSystemMessage(text);
        }
    }

    public static List<Packets.Song> songs() {
        return songs;
    }

    public static void receive(CustomPacketPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        switch (payload) {
            case Packets.Play play -> Playback.play(play);
            case Packets.Stop stop -> Playback.stop(stop.pos(), stop.entity());
            case Packets.Move move -> Playback.move(move);
            case Packets.JukeboxState state -> {
                if (!(minecraft.gui.screen() instanceof JukeboxScreen open && open.editing(state.pos()))) {
                    Playback.update(state.pos(), state.looping(), state.volume());
                }
                if (state.open()) {
                    minecraft.setScreenAndShow(new JukeboxScreen(state.pos(), state.looping(), state.volume()));
                }
            }
            case Packets.SoundVolume sound -> Playback.volume(sound.pos(), sound.entity(), sound.volume(), sound.tone());
            case Packets.FileChunk chunk -> Downloads.chunk(chunk);
            case Packets.FileAck ack -> {
                if (!Uploads.ack(ack)) {
                    Downloads.refused(ack);
                }
            }
            case Packets.Warm warm -> warm.hashes().forEach(hash -> {
                if (hash.startsWith("v:")) {
                    Downloads.request(Packets.VIDEO, hash.substring(2), -1);
                } else {
                    Downloads.request(Packets.AUDIO, hash, -1);
                }
            });
            case Packets.Songs list -> {
                songs = List.copyOf(list.songs());
                if (minecraft.gui.screen() instanceof CdWriterScreen screen) {
                    screen.songsChanged();
                }
            }
            case Packets.WriteResult result -> {
                if (minecraft.gui.screen() instanceof CdWriterScreen screen) {
                    screen.result(result);
                } else {
                    message(Component.translatable(result.message()));
                }
            }
            default -> {
            }
        }
    }

    public static void tick() {
        Playback.tick();
        Uploads.tick();
        NowPlayingToast.tick();
    }

    public static void disconnected() {
        Playback.clear();
        Downloads.clear();
        Uploads.clear();
        songs = List.of();
    }
}
