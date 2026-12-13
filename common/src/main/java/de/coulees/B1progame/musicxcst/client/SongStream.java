package de.coulees.B1progame.musicxcst.client;

import de.coulees.B1progame.musicxcst.core.Levels;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.BooleanSupplier;

/** Minecraft's own OGG decoder, mixed down to mono so the sound comes from the jukebox, with looping. */
final class SongStream implements AudioStream {
    interface Source {
        InputStream open() throws IOException;
    }

    private final Source source;
    private final BooleanSupplier looping;
    private final AudioFormat format;
    private JOrbisAudioStream decoder;
    private int channels;
    private final Levels levels;

    SongStream(Source source, BooleanSupplier looping, long skipMillis) throws IOException {
        this.source = source;
        this.looping = looping;
        this.decoder = open();
        this.format = new AudioFormat(decoder.getFormat().getSampleRate(), 16, 1, true, false);
        this.levels = new Levels(format.getSampleRate(), skipMillis);
        long skip = (long) (skipMillis / 1000.0 * format.getSampleRate()) * 2L * channels;
        while (skip > 0) {
            ByteBuffer block = decoder.read((int) Math.min(64 * 1024, skip));
            if (!block.hasRemaining()) {
                break;
            }
            skip -= block.remaining();
        }
    }

    private JOrbisAudioStream open() throws IOException {
        InputStream input = source.open();
        try {
            JOrbisAudioStream stream = new JOrbisAudioStream(input);
            channels = stream.getFormat().getChannels();
            return stream;
        } catch (IOException exception) {
            input.close();
            throw exception;
        }
    }

    @Override
    public AudioFormat getFormat() {
        return format;
    }

    @Override
    public ByteBuffer read(int size) throws IOException {
        ByteBuffer block = decoder.read(size * channels);
        if (!block.hasRemaining() && looping.getAsBoolean()) {
            decoder.close();
            decoder = open();
            block = decoder.read(size * channels);
        }
        ByteBuffer samples = block.order(ByteOrder.nativeOrder());
        if (channels == 1) {
            for (int at = samples.position(); at + 1 < samples.limit(); at += 2) {
                levels.add(samples.getShort(at));
            }
            return block;
        }
        ByteBuffer mono = BufferUtils.createByteBuffer(samples.remaining() / channels);
        while (samples.remaining() >= 2 * channels) {
            int sum = 0;
            for (int channel = 0; channel < channels; channel++) {
                sum += samples.getShort();
            }
            short mixed = (short) (sum / channels);
            levels.add(mixed);
            mono.putShort(mixed);
        }
        return mono.flip();
    }

    Levels levels() {
        return levels;
    }

    @Override
    public void close() throws IOException {
        decoder.close();
    }
}
