package com.linguax.app;

/** Local signal measurements from 16 kHz PCM. Not a linguistic pronunciation score. */
final class AudioSignalAnalyzer {
    static final int SAMPLE_RATE = 16000;
    static final int FRAME_SAMPLES = 640; // 40 ms; permits analysis of low fundamental frequencies.
    private static final int MIN_LAG = 9; // At 4 kHz: 444 Hz.
    private static final int MAX_LAG = 58; // At 4 kHz: 69 Hz.
    private final double[] wave = new double[FRAME_SAMPLES / 4];
    private final double[] correlation = new double[MAX_LAG + 2];
    private final int[] pitchBins = new int[500];
    private long samples, clipped, quietSamples, currentQuiet, longestQuiet;
    private int voicedFrames;
    private double energy, peak, quietEnergy, activeEnergy;

    void add(short[] data, int length) {
        if (data == null || length <= 0 || length > data.length || length > FRAME_SAMPLES) {
            throw new IllegalArgumentException("Invalid PCM frame");
        }
        double frameEnergy = 0;
        for (int i = 0; i < length; i++) {
            double value = Math.abs(data[i] / 32768.0);
            frameEnergy += value * value;
            peak = Math.max(peak, value);
            if (value >= 0.995) clipped++;
        }
        samples += length;
        energy += frameEnergy;
        if (frameEnergy / length < 0.015 * 0.015) {
            quietSamples += length;
            quietEnergy += frameEnergy;
            currentQuiet += length;
            longestQuiet = Math.max(longestQuiet, currentQuiet);
        } else {
            activeEnergy += frameEnergy;
            currentQuiet = 0;
            if (length == FRAME_SAMPLES) estimatePitch(data);
        }
    }

    private void estimatePitch(short[] data) {
        double mean = 0;
        for (int i = 0; i < wave.length; i++) {
            int j = 4 * i;
            wave[i] = (data[j] + data[j + 1] + data[j + 2] + data[j + 3]) / 4.0;
            mean += wave[i];
        }
        mean /= wave.length;
        for (int i = 0; i < wave.length; i++) wave[i] -= mean;
        for (int lag = MIN_LAG - 1; lag <= MAX_LAG + 1; lag++) {
            double a = 0, b = 0, dot = 0;
            // Compare equal-length windows so shorter candidate periods get no sample-count advantage.
            for (int i = 0, n = wave.length - MAX_LAG - 1; i < n; i++) {
                double x = wave[i], y = wave[i + lag];
                a += x * x;
                b += y * y;
                dot += x * y;
            }
            correlation[lag] = a > 0 && b > 0 ? dot / Math.sqrt(a * b) : 0;
        }
        for (int lag = MIN_LAG; lag <= MAX_LAG; lag++) {
            double left = correlation[lag - 1], center = correlation[lag], right = correlation[lag + 1];
            if (center < 0.76 || center <= left || center < right) continue;
            double denominator = left - 2 * center + right;
            double refinement = Math.abs(denominator) < 1e-8 ? 0 : 0.5 * (left - right) / denominator;
            int pitch = (int)Math.round(4000 / (lag + Math.max(-0.5, Math.min(0.5, refinement))));
            pitchBins[pitch]++;
            voicedFrames++;
            break;
        }
    }

    int medianPitchHz() {
        if (voicedFrames < 5) return 0;
        int target = (voicedFrames + 1) / 2;
        for (int i = 0; i < pitchBins.length; i++) {
            target -= pitchBins[i];
            if (target <= 0) return i;
        }
        return 0;
    }

    double durationSeconds() { return samples / (double)SAMPLE_RATE; }
    double levelDbfs() { return 10 * Math.log10(Math.max(1e-10, energy / Math.max(1L, samples))); }
    double peakPercent() { return 100 * peak; }
    double quietPercent() { return 100.0 * quietSamples / Math.max(1L, samples); }
    double longestQuietSeconds() { return longestQuiet / (double)SAMPLE_RATE; }
    double clippedPercent() { return 100.0 * clipped / Math.max(1L, samples); }
    double quietContrastDb() {
        long active = samples - quietSamples;
        if (active < SAMPLE_RATE / 5 || quietSamples < SAMPLE_RATE / 5) return Double.NaN;
        return 10 * Math.log10((activeEnergy / active) / Math.max(1e-8, quietEnergy / quietSamples));
    }
}

