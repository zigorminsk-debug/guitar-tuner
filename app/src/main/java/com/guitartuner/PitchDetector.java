package com.guitartuner;

/** Per-recording pitch tracker. It filters noise, not specific sound sources. */
final class PitchDetector {
    private final int rate;
    private double noiseFloor = 10;
    private double candidate;
    private int stableFrames;

    PitchDetector(int rate) { this.rate = rate; }

    double process(short[] data) {
        double mean = 0;
        for (short sample : data) mean += sample;
        mean /= data.length;
        double energy = 0;
        for (short sample : data) { double x = sample - mean; energy += x * x; }
        double rms = Math.sqrt(energy / data.length);
        // A capped adaptive gate prevents loud noise from permanently muting quiet notes.
        double gate = Math.max(25, Math.min(160, noiseFloor * 1.8));
        if (rms < gate) { learnNoise(rms); resetPitch(); return 0; }

        // YIN's normalized difference rejects aperiodic noise and transients.
        int maxLag = Math.min(rate / 58, data.length / 2 - 1), minLag = rate / 450;
        double[] difference = new double[maxLag + 1];
        double sum = 0;
        int window = data.length - maxLag;
        for (int lag = 1; lag <= maxLag; lag++) {
            double value = 0;
            for (int i = 0; i < window; i++) {
                double delta = data[i] - data[i + lag]; value += delta * delta;
            }
            sum += value;
            difference[lag] = sum == 0 ? 1 : value * lag / sum;
        }
        int best = -1;
        for (int lag = minLag; lag < maxLag; lag++) {
            if (difference[lag] < 0.18) {
                while (lag + 1 <= maxLag && difference[lag + 1] < difference[lag]) lag++;
                best = lag; break;
            }
        }
        if (best < 0) { learnNoise(rms); resetPitch(); return 0; }
        double refined = best;
        if (best > 1 && best < maxLag) {
            double a = difference[best - 1], b = difference[best], c = difference[best + 1];
            double denominator = a - 2 * b + c;
            if (Math.abs(denominator) > 1e-9) refined += .5 * (a - c) / denominator;
        }
        double hz = rate / refined;
        if (candidate > 0 && Math.abs(1200 * Math.log(hz / candidate) / Math.log(2)) < 55) {
            candidate = candidate * .4 + hz * .6;
            stableFrames++;
        } else { candidate = hz; stableFrames = 1; }
        // Two consecutive consistent frames are required; this is not speaker identification.
        return stableFrames >= 2 ? candidate : 0;
    }
    private void learnNoise(double rms) {
        double observed = Math.min(rms, 150);
        noiseFloor = noiseFloor * .92 + observed * .08;
    }
    private void resetPitch() { candidate = 0; stableFrames = 0; }
}
