package com.linguax.app;

import java.util.Random;

/** Standalone JVM tests; does not depend on Android or a microphone. */
public final class AudioSignalAnalyzerTest {
    public static void main(String[] args) {
        AudioSignalAnalyzer pulse = new AudioSignalAnalyzer();
        short[] data = new short[AudioSignalAnalyzer.FRAME_SAMPLES];
        pulse.add(data,data.length);
        check(pulse.quietPercent() == 100 && pulse.medianPitchHz() == 0, "silence is not voiced");
        for (int i = 0; i < data.length; i++) data[i] = (short)(8000 * Math.sin(i * 2 * Math.PI * 180 / 16000));
        for (int i = 0; i < 25; i++) pulse.add(data,data.length);
        check(Math.abs(pulse.medianPitchHz() - 180) < 5, "synthetic pitch");
        check(pulse.durationSeconds() > 1 && pulse.durationSeconds() < 1.1, "PCM duration");
        check(pulse.levelDbfs() < -12 && pulse.levelDbfs() > -18, "signal RMS");
        check(pulse.clippedPercent() == 0, "no clipping");
        AudioSignalAnalyzer loud = new AudioSignalAnalyzer();
        java.util.Arrays.fill(data, Short.MIN_VALUE);
        loud.add(data,data.length);
        check(loud.clippedPercent() == 100, "detect clipped values");
        check(loud.medianPitchHz() == 0, "constant signal has no pitch");
        AudioSignalAnalyzer noise = new AudioSignalAnalyzer();
        Random random = new Random(1402);
        for (int i = 0; i < 25; i++) {
            for (int j = 0; j < data.length; j++) data[j]=(short)(random.nextInt(16001)-8000);
            noise.add(data,data.length);
        }
        check(noise.medianPitchHz() == 0, "broadband noise is not voiced");
        java.util.Arrays.fill(data,(short)0);
        for (int i = 0; i < 10; i++) noise.add(data,data.length);
        check(Math.abs(noise.longestQuietSeconds()-0.4) < 0.001, "contiguous quiet duration");
        check(noise.quietContrastDb()>20, "low-level contrast");
        boolean rejected=false;
        try { noise.add(data,data.length+1); } catch(IllegalArgumentException e) { rejected=true; }
        check(rejected,"invalid frame");
        System.out.println("AudioSignalAnalyzer: 11 deterministic checks passed");
    }
    private static void check(boolean value,String message) {
        if (!value) throw new AssertionError(message);
    }
}

