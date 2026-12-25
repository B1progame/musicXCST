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
import java.util.function.LongSupplier;

/** Minecraft's own OGG decoder, mixed down to mono so the sound comes from the jukebox, with looping. */
final class SongStream implements AudioStream, LiveAudio {
    interface Source {
        InputStream open() throws IOException;
    }

    private final Source source;
    private final BooleanSupplier looping;
    private final AudioFormat format;
    private JOrbisAudioStream decoder;
    private int channels;
    private final Levels levels;
    private final int mode;
    private double low;
    private double low2;
    private double highIn;
    private double highOut;

    private final LongSupplier tone;
    /** What the device is set to, read once for each block of sound. */
    private long setting;
    /** Filter coefficients, worked out once instead of for every one of the 48000 samples a second. */
    private double modeStep;
    private double modeHold;
    private double bassStep;
    private double trebleStep;
    private double sweepStep;
    private int sweepFor = -1;
    /** 0 in the open to 1 behind thick walls or under water. */
    java.util.function.DoubleSupplier muffle = () -> 0;
    private double dullStep = 1;
    private double dull;
    private double dull2;
    private double dullNow;
    private double bassLow;
    private double trebleLow;
    private double sweep;
    private double sweep2;
    private float[] echoLine;
    private int echoAt;
    /** The last seconds as they went by, for the beat repeat. */
    private float[] tape;
    private int tapeAt;
    private int repeating;
    private int repeatAt;

    private double step(double hertz) {
        return 1 - Math.exp(-2 * Math.PI * hertz / format.getSampleRate());
    }

    /** Takes the high notes away, the more the thicker what is in between. */
    private short through(short sample) {
        dull += dullStep * (sample - dull);
        dull2 += dullStep * (dull - dull2);
        return dullNow < 0.01 ? sample : (short) Math.round(dull2);
    }

    /** The sound of a soundbar (more bass) or of a speaker next to one (less bass), then the device's bass, treble and filter. */
    private short shape(short sample) {
        if (mode == 0 && setting == 0) {
            if (tape == null) {
                tape = new float[(int) format.getSampleRate() * 2];
            }
            tape[tapeAt] = sample;
            tapeAt = (tapeAt + 1) % tape.length;
            repeating = 0;
            return sample;
        }
        double rate = format.getSampleRate();
        double x = sample;
        double result = x;
        if (mode == 1) {
            low += modeStep * (x - low);
            result = (x + 0.9 * low) * 0.78;
        } else if (mode == 3) {
            low += modeStep * (x - low);
            low2 += modeStep * (low - low2);
            result = low2 * 1.7;
        } else if (mode == 2) {
            highOut = modeHold * (highOut + x - highIn);
            highIn = x;
            result = highOut;
        }
        if (mode == 3) {
            // the subwoofer's own strength: up to four times as strong, rounded off instead of clipped
            double own = setting == 0 ? 0 : ((setting & 127) - 50) / 50.0;
            if (own > 0) {
                result = 32767 * Math.tanh(result * (1 + 3 * own) / 32767);
            } else {
                result *= 1 + own * 0.95;
            }
        }
        if (mode == 0) {
            if (tape == null) {
                tape = new float[(int) rate * 2];
            }
            int repeat = (int) (setting >>> 29 & 3);
            if (repeat == 0) {
                tape[tapeAt] = (float) result;
                tapeAt = (tapeAt + 1) % tape.length;
                repeating = 0;
            } else {
                int length = (int) rate / 4 << repeat - 1;
                if (repeating != repeat) {
                    repeating = repeat;
                    repeatAt = 0;
                }
                result = tape[(tapeAt - length + repeatAt + tape.length) % tape.length];
                repeatAt = (repeatAt + 1) % length;
            }
        }
        if (setting != 0) {
            double bass = mode == 3 ? 0 : ((setting & 127) - 50) / 50.0;
            double treble = ((setting >> 7 & 127) - 50) / 50.0;
            double filter = (setting >> 14 & 127) / 100.0;
            double input = result;
            bassLow += bassStep * (input - bassLow);
            trebleLow += trebleStep * (input - trebleLow);
            result = input + Math.max(-0.95, bass * 1.3) * bassLow + Math.max(-0.95, treble * 1.3) * (input - trebleLow);
            int echo = (int) (setting >>> 21 & 127);
            if (echo > 0) {
                if (echoLine == null) {
                    echoLine = new float[Math.max(1, (int) (rate * 0.32))];
                }
                double delayed = echoLine[echoAt];
                echoLine[echoAt] = (float) (result + delayed * 0.5);
                echoAt = (echoAt + 1) % echoLine.length;
                result += delayed * echo / 100.0 * 0.85;
            }
            if (filter > 0) {
                if (sweepFor != (int) (setting >> 14 & 127)) {
                    sweepFor = (int) (setting >> 14 & 127);
                    sweepStep = step(150 + 15000 * (1 - filter) * (1 - filter));
                }
                sweep += sweepStep * (result - sweep);
                sweep2 += sweepStep * (sweep - sweep2);
                result = sweep2;
            }
            if (setting >>> 32 != 0) {
                result = effects(result, rate);
            }
        }
        return (short) Math.max(-32768, Math.min(32767, Math.round(result)));
    }

    private float[] jet;
    private int jetAt;
    private double held;
    private int holdLeft;
    private double wobble;
    private double wobbleStep;
    private double chop = 1;
    /** Counts samples, the clock of the rhythmic effects. */
    private long ticked;

    private double effects(double x, double rate) {
        double flanger = (setting >>> 32 & 127) / 100.0;
        double crush = (setting >>> 39 & 127) / 100.0;
        double gate = (setting >>> 46 & 127) / 100.0;
        double wobbling = (setting >>> 53 & 127) / 100.0;
        double seconds = ++ticked / rate;
        if (flanger > 0) {
            if (jet == null) {
                jet = new float[(int) (rate / 100) + 2];
            }
            double back = rate * (0.001 + 0.0035 * (1 + Math.sin(2 * Math.PI * 0.25 * seconds)));
            int whole = (int) back;
            double part = back - whole;
            double late = jet[(jetAt - whole + jet.length) % jet.length] * (1 - part)
                    + jet[(jetAt - whole - 1 + jet.length) % jet.length] * part;
            jet[jetAt] = (float) (x + late * 0.6 * flanger);
            jetAt = (jetAt + 1) % jet.length;
            x = (x + late * flanger) / (1 + 0.45 * flanger);
        }
        if (crush > 0) {
            if (holdLeft-- <= 0) {
                holdLeft = (int) (crush * 14);
                int grain = 1 << (int) (crush * 10);
                held = Math.round(x / grain) * (double) grain;
            }
            x = held;
        }
        if (wobbling > 0) {
            if ((ticked & 63) == 0 || wobbleStep == 0) {
                wobbleStep = step(250 + 2600 * (0.5 + 0.5 * Math.sin(2 * Math.PI * 2 * seconds)) * (0.5 + 0.5 * Math.sin(2 * Math.PI * 2 * seconds)));
            }
            wobble += wobbleStep * (x - wobble);
            x += (wobble * 1.4 - x) * wobbling;
        }
        if (gate > 0) {
            // eight chops in two seconds, with soft edges so that it does not click
            double open = seconds * 4 % 1 < 0.5 ? 1 : 1 - gate;
            chop += 0.02 * (open - chop);
            x *= chop;
        }
        return x;
    }

    /** {@code position} is where the song should be now; it is asked again while skipping, which takes a moment. */
    SongStream(Source source, BooleanSupplier looping, LongSupplier position, int mode, LongSupplier tone) throws IOException {
        this.source = source;
        this.tone = tone;
        this.mode = mode;
        this.looping = looping;
        this.decoder = open();
        this.format = new AudioFormat(decoder.getFormat().getSampleRate(), 16, 1, true, false);
        double bytesPerMilli = format.getSampleRate() / 1000.0 * 2 * channels;
        long skipped = 0;
        long left;
        // far into a song or film: jump close to the moment, decode only the last bit
        long wanted = (long) (position.getAsLong() * (format.getSampleRate() / 1000.0));
        if (wanted > format.getSampleRate() * 10) {
            var cut = de.coulees.B1progame.musicxcst.core.OggSeek.near(source::open, wanted - (long) format.getSampleRate() / 2);
            if (cut != null) {
                decoder.close();
                decoder = new JOrbisAudioStream(cut.stream());
                skipped = cut.sample() * 2 * channels;
            }
        }
        while ((left = (long) (position.getAsLong() * bytesPerMilli) - skipped) >= 2L * channels) {
            ByteBuffer block = decoder.read((int) Math.min(64 * 1024, left - left % (2L * channels)));
            if (!block.hasRemaining()) {
                break;
            }
            skipped += block.remaining();
        }
        this.levels = new Levels(format.getSampleRate(), (long) (skipped / bytesPerMilli));
        this.modeStep = step(mode == 3 ? 130 : 140);
        this.modeHold = 1 - step(170);
        this.bassStep = step(150);
        this.trebleStep = step(3500);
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
        setting = tone.getAsLong();
        dullNow = muffle.getAsDouble();
        dullStep = dullNow < 0.01 ? 1 : step(300 + 15000 * Math.pow(1 - dullNow, 2.5));
        if (channels == 1) {
            for (int at = samples.position(); at + 1 < samples.limit(); at += 2) {
                levels.add(samples.getShort(at));
                samples.putShort(at, through(shape(samples.getShort(at))));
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
            mono.putShort(through(shape(mixed)));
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
