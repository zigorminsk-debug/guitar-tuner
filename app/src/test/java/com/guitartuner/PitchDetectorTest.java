package com.guitartuner;

import org.junit.Test;
import java.util.Random;
import static org.junit.Assert.*;

public class PitchDetectorTest {
    private static final int RATE = 44100, N = 4096;
    private short[] sine(double hz, double amplitude, int frame) {
        short[] samples = new short[N];
        for (int i = 0; i < N; i++) samples[i] = (short)(amplitude * Math.sin(2 * Math.PI * hz * (frame * N + i) / RATE));
        return samples;
    }
    @Test public void quietGuitarPitchRequiresTwoConsistentFrames() {
        PitchDetector detector = new PitchDetector(RATE);
        assertEquals(0, detector.process(sine(82.41, 80, 0)), 0);
        assertEquals(82.41, detector.process(sine(82.41, 80, 1)), .5);
    }
    @Test public void silenceAndWhiteNoiseAreRejected() {
        PitchDetector detector = new PitchDetector(RATE);
        assertEquals(0, detector.process(new short[N]), 0);
        Random random = new Random(1234);
        for (int frame = 0; frame < 8; frame++) {
            short[] noise = new short[N];
            for (int i = 0; i < N; i++) noise[i] = (short)(random.nextGaussian() * 200);
            assertEquals(0, detector.process(noise), 0);
        }
    }
    @Test public void changingPitchMustStabilizeAgain() {
        PitchDetector detector = new PitchDetector(RATE);
        detector.process(sine(110, 1000, 0));
        assertEquals(110, detector.process(sine(110, 1000, 1)), .5);
        assertEquals(0, detector.process(sine(196, 1000, 2)), 0);
        assertEquals(196, detector.process(sine(196, 1000, 3)), .5);
    }
}
