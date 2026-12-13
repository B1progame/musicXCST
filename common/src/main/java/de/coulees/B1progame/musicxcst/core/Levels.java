package de.coulees.B1progame.musicxcst.core;

/**
 * How loud eight frequency bands of a song are, in windows of a twentieth of a second, for the equalizer of the
 * player screens. The sound thread adds samples; the game thread reads them when they are heard.
 */
public final class Levels {
    public static final int BANDS = 8;
    public static final int WINDOW_MILLIS = 50;

    private static final double[] HERTZ = {70, 160, 350, 700, 1400, 2800, 5600, 10000};
    private static final int HISTORY = 512;

    private final float[][] values = new float[HISTORY][BANDS];
    private final long[] windows = new long[HISTORY];
    private final double[] coefficient = new double[BANDS];
    private final double[] first = new double[BANDS];
    private final double[] second = new double[BANDS];
    private final int window;
    private int filled;
    private long index;

    /** @param startMillis where in the song the first sample lies */
    public Levels(float sampleRate, long startMillis) {
        this.window = Math.max(1, (int) (sampleRate * WINDOW_MILLIS / 1000));
        this.index = startMillis / WINDOW_MILLIS;
        for (int band = 0; band < BANDS; band++) {
            coefficient[band] = 2 * Math.cos(2 * Math.PI * Math.min(HERTZ[band], sampleRate / 2.2) / sampleRate);
        }
        java.util.Arrays.fill(windows, -1);
    }

    /** One mono sample. */
    public void add(short sample) {
        double value = sample / 32768.0;
        for (int band = 0; band < BANDS; band++) {
            double next = value + coefficient[band] * first[band] - second[band];
            second[band] = first[band];
            first[band] = next;
        }
        if (++filled == window) {
            finishWindow();
        }
    }

    private synchronized void finishWindow() {
        int slot = (int) (index % HISTORY);
        for (int band = 0; band < BANDS; band++) {
            double power = first[band] * first[band] + second[band] * second[band]
                    - coefficient[band] * first[band] * second[band];
            double amplitude = 2 * Math.sqrt(Math.max(0, power)) / window;
            // -54 dB and quieter is an empty bar, -6 dB a full one
            values[slot][band] = (float) Math.max(0, Math.min(1, (20 * Math.log10(amplitude + 1e-9) + 54) / 48));
            first[band] = 0;
            second[band] = 0;
        }
        windows[slot] = index++;
        filled = 0;
    }

    /** The bands at this time of the song, or silence if that window is not (or no longer) known. */
    public synchronized float[] at(long millis) {
        long wanted = millis / WINDOW_MILLIS;
        int slot = (int) (Math.max(0, wanted) % HISTORY);
        return windows[slot] == wanted ? values[slot].clone() : new float[BANDS];
    }
}
