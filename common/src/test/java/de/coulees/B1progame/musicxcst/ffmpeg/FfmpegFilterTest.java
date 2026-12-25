package de.coulees.B1progame.musicxcst.ffmpeg;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FfmpegFilterTest {
    @Test
    void loudSongIsOnlyTurnedDownWithoutLimiter() {
        assertEquals("volume=3.00dB", Ffmpeg.filter("I: -19.0 LUFS\nPeak: -12.0 dBFS"));
    }

    @Test
    void quietSongThatCouldClipKeepsTheLimiter() {
        assertEquals("volume=7.50dB,alimiter=limit=0.84:level=false", Ffmpeg.filter("I: -23.5 LUFS\nPeak: -7.2 dBFS"));
    }

    @Test
    void unknownPeakKeepsTheLimiter() {
        assertEquals("volume=3.00dB,alimiter=limit=0.84:level=false", Ffmpeg.filter("I: -19.0 LUFS"));
    }
}
