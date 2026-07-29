package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;
import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Single-model snoring detection engine.
 *
 * Model: snore_model.tflite
 * Input : float32[1, 40, 32, 1]  — log-mel spectrogram
 *         40 mel bins × 32 time frames × 1 channel
 * Output: float32[1, 1]          — sigmoid snoring probability
 *
 * Audio config (from model_config.json):
 *   sample_rate  : 16000 Hz
 *   chunk_sec    : 1.0 s  → 16000 samples per clip
 *   n_fft        : 1024
 *   hop_length   : 512
 *   n_mels       : 40
 *   band         : 50–4000 Hz
 *   normalize    : per-clip z-score (mean=0, std=1)
 *   threshold    : 0.5975
 */
public class SnoringInferenceEngine {

    private static final String TAG        = "SnoringEngine";
    private static final String MODEL_FILE = "snore_model.tflite";

    // ── Audio config ─────────────────────────────────────────────
    public static final int   TARGET_SR        = 16000;
    public static final int   SAMPLES_PER_CLIP = 16000; // 1 second

    // Restored to the trained threshold value specified in model_config.json
    public static final float SNORING_THRESHOLD = 0.59f;

    // ── Mel spectrogram config ────────────────────────────────────
    private static final int   N_MELS      = 40;
    private static final int   N_FFT       = 1024;
    private static final int   HOP_LENGTH  = 512;
    private static final int   TIME_FRAMES = 32; // input_shape[1]
    private static final float F_MIN       = 50f;
    private static final float F_MAX       = 4000f;

    private Interpreter interpreter;

    public SnoringInferenceEngine(Context context) {
        try {
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(2);
            MappedByteBuffer modelBuf = loadModelFile(context);
            interpreter = new Interpreter(modelBuf, options);
            Log.d(TAG, "✅ snore_model.tflite loaded");
            Log.d(TAG, "Input  shape: " + java.util.Arrays.toString(
                    interpreter.getInputTensor(0).shape()));
            Log.d(TAG, "Output shape: " + java.util.Arrays.toString(
                    interpreter.getOutputTensor(0).shape()));
        } catch (IOException e) {
            Log.e(TAG, "❌ Failed to load model", e);
        }
    }

    // ── Public API ───────────────────────────────────────────────

    /**
     * Run inference on 1 second of 16 kHz mono PCM (16000 samples).
     * @return snoring probability [0, 1]
     */
    public float predict(float[] pcmSamples) {
        if (interpreter == null) return 0f;

        // 1. Compute log-mel spectrogram [N_MELS × TIME_FRAMES]
        float[][] melSpec = computeLogMelSpec(pcmSamples);

        // 2. Per-clip z-score normalisation
        normalise(melSpec);

        // 3. Pack into ByteBuffer [1, 40, 32, 1]
        ByteBuffer inputBuf = packToBuffer(melSpec);

        // 4. Run model
        float[][] output = new float[1][1];
        try {
            interpreter.run(inputBuf, output);
        } catch (Exception e) {
            Log.e(TAG, "Inference failed: " + e.getMessage());
            return 0f;
        }

        float prob = output[0][0];
        Log.d(TAG, "Snoring probability: " + prob);
        return prob;
    }

    public boolean isSnoring(float[] pcmSamples) {
        return predict(pcmSamples) >= SNORING_THRESHOLD;
    }

    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
    }

    // ── Log-mel spectrogram ──────────────────────────────────────

    private float[][] computeLogMelSpec(float[] samples) {
        // Mel filterbank
        float[][] melFilters = buildMelFilterbank(
                N_MELS, N_FFT, TARGET_SR, F_MIN, F_MAX);

        float[] hannWin = hannWindow(N_FFT);
        float[][] melSpec = new float[N_MELS][TIME_FRAMES];

        for (int t = 0; t < TIME_FRAMES; t++) {
            int offset = t * HOP_LENGTH;

            // Frame with zero-padding
            float[] frame = new float[N_FFT];
            for (int n = 0; n < N_FFT; n++) {
                int idx = offset + n;
                frame[n] = (idx < samples.length)
                        ? samples[idx] * hannWin[n] : 0f;
            }

            // FFT magnitude
            float[] mag = fftMagnitude(frame);

            // Apply mel filterbank + log
            for (int m = 0; m < N_MELS; m++) {
                float energy = 0f;
                for (int k = 0; k < N_FFT / 2 + 1; k++) {
                    energy += melFilters[m][k] * mag[k];
                }
                // Log-mel (same as librosa power_to_db with ref=1.0)
                melSpec[m][t] = (float) Math.log(Math.max(energy, 1e-9f));
            }
        }
        return melSpec;
    }

    // ── Per-clip z-score normalisation ───────────────────────────

    private void normalise(float[][] spec) {
        // Compute mean
        float sum = 0f;
        int total = N_MELS * TIME_FRAMES;
        for (float[] row : spec)
            for (float v : row) sum += v;
        float mean = sum / total;

        // Compute std
        float varSum = 0f;
        for (float[] row : spec)
            for (float v : row) varSum += (v - mean) * (v - mean);
        float std = (float) Math.sqrt(varSum / total);
        if (std < 1e-8f) std = 1e-8f;

        // Normalise in-place
        for (int m = 0; m < N_MELS; m++)
            for (int t = 0; t < TIME_FRAMES; t++)
                spec[m][t] = (spec[m][t] - mean) / std;
    }

    // ── Pack mel spec into ByteBuffer [1, 40, 32, 1] ─────────────

    private ByteBuffer packToBuffer(float[][] melSpec) {
        int size = 1 * N_MELS * TIME_FRAMES * 1 * Float.BYTES;
        ByteBuffer buf = ByteBuffer.allocateDirect(size);
        buf.order(ByteOrder.nativeOrder());
        for (int m = 0; m < N_MELS; m++)
            for (int t = 0; t < TIME_FRAMES; t++)
                buf.putFloat(melSpec[m][t]);
        buf.rewind();
        return buf;
    }

    // ── Mel filterbank ───────────────────────────────────────────

    private float[][] buildMelFilterbank(
            int nMels, int nFft, int sr, float fMin, float fMax) {

        float melMin = hzToMel(fMin);
        float melMax = hzToMel(fMax);

        // nMels+2 equally spaced mel points
        float[] melPts = new float[nMels + 2];
        for (int i = 0; i < nMels + 2; i++)
            melPts[i] = melToHz(melMin + i * (melMax - melMin) / (nMels + 1));

        int freqBins = nFft / 2 + 1;
        float[] freqs = new float[freqBins];
        for (int k = 0; k < freqBins; k++)
            freqs[k] = k * (float) sr / nFft;

        float[][] filters = new float[nMels][freqBins];
        for (int m = 0; m < nMels; m++) {
            float left   = melPts[m];
            float center = melPts[m + 1];
            float right  = melPts[m + 2];
            for (int k = 0; k < freqBins; k++) {
                float f = freqs[k];
                if      (f >= left   && f <= center)
                    filters[m][k] = (f - left)   / (center - left);
                else if (f >  center && f <= right)
                    filters[m][k] = (right - f)  / (right - center);
            }
        }
        return filters;
    }

    private float hzToMel(float hz) {
        return 2595f * (float) Math.log10(1f + hz / 700f);
    }

    private float melToHz(float mel) {
        return 700f * ((float) Math.pow(10f, mel / 2595f) - 1f);
    }

    // ── Hann window ──────────────────────────────────────────────

    private float[] hannWindow(int size) {
        float[] w = new float[size];
        for (int i = 0; i < size; i++)
            w[i] = (float)(0.5 * (1 - Math.cos(2 * Math.PI * i / (size - 1))));
        return w;
    }

    // ── FFT magnitude ────────────────────────────────────────────

    private float[] fftMagnitude(float[] frame) {
        int n = frame.length;
        float[] re = frame.clone();
        float[] im = new float[n];
        fftInPlace(re, im, n);
        float[] mag = new float[n / 2 + 1];
        for (int k = 0; k <= n / 2; k++)
            mag[k] = (float) Math.sqrt(re[k]*re[k] + im[k]*im[k]);
        return mag;
    }

    private void fftInPlace(float[] re, float[] im, int n) {
        // Bit-reversal
        int j = 0;
        for (int i = 1; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                float t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        // Butterfly
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            float wRe = (float) Math.cos(ang);
            float wIm = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float curRe = 1f, curIm = 0f;
                for (int k = 0; k < len / 2; k++) {
                    float uRe = re[i+k], uIm = im[i+k];
                    float vRe = re[i+k+len/2]*curRe - im[i+k+len/2]*curIm;
                    float vIm = re[i+k+len/2]*curIm + im[i+k+len/2]*curRe;
                    re[i+k]       = uRe+vRe; im[i+k]       = uIm+vIm;
                    re[i+k+len/2] = uRe-vRe; im[i+k+len/2] = uIm-vIm;
                    float nr = curRe*wRe - curIm*wIm;
                    curIm = curRe*wIm + curIm*wRe;
                    curRe = nr;
                }
            }
        }
    }

    // ── Model loader ─────────────────────────────────────────────

    private MappedByteBuffer loadModelFile(Context context) throws IOException {
        android.content.res.AssetFileDescriptor fd =
                context.getAssets().openFd(MODEL_FILE);
        FileInputStream fis = new FileInputStream(fd.getFileDescriptor());
        FileChannel channel = fis.getChannel();
        return channel.map(FileChannel.MapMode.READ_ONLY,
                fd.getStartOffset(), fd.getDeclaredLength());
    }
}