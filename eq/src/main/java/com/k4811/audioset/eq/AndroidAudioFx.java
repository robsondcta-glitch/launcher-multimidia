package com.k4811.audioset.eq;

import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Build;

import com.k4811.common.eq.EqModel;

/**
 * Fallback de equalização via Android AudioFX (sessão global 0) para centrais Android padrão e
 * emulador onde não há SettingService da NWD nem DSP ARM AK7604/AK7735.
 */
public final class AndroidAudioFx {

    private static final int LOUDNESS_GAIN_MB = 600; // +6 dB

    private final ArmDsp.Log log;
    private Equalizer eq;
    private LoudnessEnhancer loudness;
    private short minMb = -1200;
    private short maxMb = 1200;
    private int[] bandFreqHz = new int[0];

    public AndroidAudioFx(ArmDsp.Log log) {
        this.log = log;
    }

    public synchronized boolean init() {
        if (eq != null) return true;
        try {
            Equalizer e = new Equalizer(0, 0);
            short count = e.getNumberOfBands();
            if (count <= 0) {
                e.release();
                return false;
            }
            short[] range = e.getBandLevelRange();
            if (range != null && range.length >= 2) {
                minMb = range[0];
                maxMb = range[1];
            }
            int[] freqs = new int[count];
            for (short b = 0; b < count; b++) {
                int mHz = e.getCenterFreq(b);
                freqs[b] = Math.max(20, mHz / 1000);
            }
            e.setEnabled(true);
            eq = e;
            bandFreqHz = freqs;
            if (Build.VERSION.SDK_INT >= 19) {
                try {
                    loudness = new LoudnessEnhancer(0);
                } catch (Throwable ignored) {
                }
            }
            log.log("Android AudioFX active (" + count + " bands, " + minMb + ".." + maxMb + " mB)");
            return true;
        } catch (Throwable t) {
            log.log("Android AudioFX unavailable: " + t.getClass().getSimpleName());
            return false;
        }
    }

    public synchronized boolean available() {
        return eq != null;
    }

    public synchronized void applyBands(int[] bands10, int mcuMax) {
        if (eq == null || bands10 == null || bands10.length < 10 || mcuMax <= 0) return;
        float mid = mcuMax / 2f;
        try {
            eq.setEnabled(true);
            for (short b = 0; b < bandFreqHz.length; b++) {
                float norm = interpolate(bandFreqHz[b], bands10, mid); // -1..+1
                int target = norm >= 0f
                    ? Math.round(norm * maxMb)
                    : Math.round(-norm * minMb);
                short clamped = (short) Math.max(minMb, Math.min(maxMb, target));
                eq.setBandLevel(b, clamped);
            }
        } catch (Throwable t) {
            log.log("Android AudioFX setBandLevel failed: " + t.getMessage());
        }
    }

    public synchronized void applyLoudness(boolean on) {
        if (Build.VERSION.SDK_INT < 19 || loudness == null) return;
        try {
            loudness.setTargetGain(on ? LOUDNESS_GAIN_MB : 0);
            loudness.setEnabled(on);
        } catch (Throwable t) {
            log.log("Android AudioFX loudness failed: " + t.getMessage());
        }
    }

    public synchronized void release() {
        if (loudness != null) {
            try {
                loudness.release();
            } catch (Throwable ignored) {
            }
            loudness = null;
        }
        if (eq != null) {
            try {
                eq.release();
            } catch (Throwable ignored) {
            }
            eq = null;
        }
    }

    /** Log-frequency interpolation from the 10 UI bands (-1..+1 around mid) to a hardware band center. */
    private static float interpolate(int freqHz, int[] bands10, float mid) {
        int[] centers = EqModel.EQ10_CENTERS;
        if (freqHz <= centers[0]) return (bands10[0] - mid) / mid;
        int last = centers.length - 1;
        if (freqHz >= centers[last]) return (bands10[last] - mid) / mid;
        double logF = Math.log(freqHz);
        for (int i = 0; i < last; i++) {
            if (freqHz >= centers[i] && freqHz <= centers[i + 1]) {
                double log0 = Math.log(centers[i]);
                double log1 = Math.log(centers[i + 1]);
                float t = log1 > log0 ? (float) ((logF - log0) / (log1 - log0)) : 0f;
                float v0 = (bands10[i] - mid) / mid;
                float v1 = (bands10[i + 1] - mid) / mid;
                return v0 + (v1 - v0) * t;
            }
        }
        return 0f;
    }
}
