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
 * Wraps the snoring_detector.tflite model.
 *
 * Model metadata:
 *   target_sr        : 22050 Hz
 *   samples_per_clip : 22050  (= 1 second of audio)
 *   feature_shape    : [64, 44, 1]  (mel bins × time frames × channels)
 *   train_mean       : -35.129
 *   train_std        : 16.601
 *
 * Input  → float32[1, 64, 44, 1]  (normalised log-mel spectrogram)
 * Output → float32[1, 2]          (softmax probabilities: [non-snoring, snoring])
 */
public class SnoringInferenceEngine {

    private static final String TAG        = "SnoringEngine";
    private static final String MODEL_FILE = "snoring_detector.tflite";

    // Model meta (from snoring_model_meta.json)
    public static final int   TARGET_SR         = 22050;
    public static final int   SAMPLES_PER_CLIP  = 22050; // 1 second
    public static final int   MEL_BINS          = 64;
    public static final int   TIME_FRAMES       = 44;
    public static final float TRAIN_MEAN        = -35.12924575805664f;
    public static final float TRAIN_STD         = 16.60121726989746f;
    public static final float SNORING_THRESHOLD = 0.50f; // tune if needed

    // FFT / mel-spectrogram parameters
    private static final int   N_FFT      = 2048;
    private static final int   HOP_LENGTH = 512;   // 22050/512 ≈ 43 frames → padded to 44
    private static final float F_MIN      = 50f;
    private static final float F_MAX      = 11025f; // Nyquist at 22050 Hz

    private Interpreter interpreter;

    public SnoringInferenceEngine(Context context) {
        try {
            MappedByteBuffer modelBuffer = loadModelFile(context);
            Interpreter.Options options  = new Interpreter.Options();
            options.setNumThreads(2);
            interpreter = new Interpreter(modelBuffer, options);
            Log.d(TAG, "Model loaded successfully");
        } catch (IOException e) {
            Log.e(TAG, "Failed to load model", e);
        }
    }

    // ── Public API ──────────────────────────────────────────────

    /**
     * Run inference on a 1-second PCM float array (22050 samples).
     * Returns the snoring probability [0, 1].
     */
    public float predict(float[] pcmSamples) {
        if (interpreter == null) return 0f;

        float[][] melSpec = computeLogMelSpectrogram(pcmSamples);
        ByteBuffer inputBuffer = specToByteBuffer(melSpec);

        float[][] output = new float[1][2];
        interpreter.run(inputBuffer, output);

        return output[0][1]; // return snoring probability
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

    // ── Mel Spectrogram ─────────────────────────────────────────

    /**
     * Computes a log-mel spectrogram and normalises with train_mean/train_std.
     * Returns float[MEL_BINS][TIME_FRAMES].
     *
     * Steps:
     *  1. Frame the signal with HOP_LENGTH
     *  2. Apply Hann window per frame
     *  3. FFT magnitude spectrum per frame
     *  4. Apply mel filterbank
     *  5. Log-compress
     *  6. Z-score normalise with training stats
     */
    private float[][] computeLogMelSpectrogram(float[] samples) {
        int numFrames = TIME_FRAMES;
        float[][] stft = new float[N_FFT / 2 + 1][numFrames];

        float[] window = hannWindow(N_FFT);

        for (int t = 0; t < numFrames; t++) {
            int offset = t * HOP_LENGTH;
            float[] frame = new float[N_FFT];

            for (int n = 0; n < N_FFT; n++) {
                int idx = offset + n;
                frame[n] = (idx < samples.length) ? samples[idx] * window[n] : 0f;
            }

            float[] mag = fftMagnitude(frame);
            for (int k = 0; k < mag.length; k++) {
                stft[k][t] = mag[k];
            }
        }

        // Mel filterbank
        float[][] melFilters = buildMelFilterbank(MEL_BINS, N_FFT, TARGET_SR, F_MIN, F_MAX);
        float[][] melSpec    = new float[MEL_BINS][numFrames];

        for (int m = 0; m < MEL_BINS; m++) {
            for (int t = 0; t < numFrames; t++) {
                float sum = 0f;
                for (int k = 0; k < N_FFT / 2 + 1; k++) {
                    sum += melFilters[m][k] * stft[k][t];
                }
                // Log compression (librosa-style: log(max(ref, S)))
                float logVal = (float) Math.log(Math.max(1e-10f, sum));
                // Z-score normalise
                melSpec[m][t] = (logVal - TRAIN_MEAN) / TRAIN_STD;
            }
        }

        return melSpec;
    }

    private ByteBuffer specToByteBuffer(float[][] melSpec) {
        // Shape: [1, 64, 44, 1]
        int size = 1 * MEL_BINS * TIME_FRAMES * 1 * Float.BYTES;
        ByteBuffer buf = ByteBuffer.allocateDirect(size);
        buf.order(ByteOrder.nativeOrder());
        for (int m = 0; m < MEL_BINS; m++) {
            for (int t = 0; t < TIME_FRAMES; t++) {
                buf.putFloat(melSpec[m][t]);
            }
        }
        buf.rewind();
        return buf;
    }

    // ── FFT (Cooley-Tukey radix-2) ──────────────────────────────

    private float[] fftMagnitude(float[] frame) {
        int n = frame.length;
        float[] re = frame.clone();
        float[] im = new float[n];
        fftInPlace(re, im, n);
        float[] mag = new float[n / 2 + 1];
        for (int k = 0; k <= n / 2; k++) {
            mag[k] = (float) Math.sqrt(re[k] * re[k] + im[k] * im[k]);
        }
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
                float tmp = re[i]; re[i] = re[j]; re[j] = tmp;
                tmp = im[i]; im[i] = im[j]; im[j] = tmp;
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
                    float uRe = re[i + k];
                    float uIm = im[i + k];
                    float vRe = re[i + k + len/2] * curRe - im[i + k + len/2] * curIm;
                    float vIm = re[i + k + len/2] * curIm + im[i + k + len/2] * curRe;
                    re[i + k]         = uRe + vRe;
                    im[i + k]         = uIm + vIm;
                    re[i + k + len/2] = uRe - vRe;
                    im[i + k + len/2] = uIm - vIm;
                    float newRe = curRe * wRe - curIm * wIm;
                    curIm = curRe * wIm + curIm * wRe;
                    curRe = newRe;
                }
            }
        }
    }

    // ── Hann Window ─────────────────────────────────────────────

    private float[] hannWindow(int size) {
        float[] w = new float[size];
        for (int i = 0; i < size; i++) {
            w[i] = (float) (0.5 * (1 - Math.cos(2 * Math.PI * i / (size - 1))));
        }
        return w;
    }

    // ── Mel Filterbank ──────────────────────────────────────────

    private float[][] buildMelFilterbank(int nMels, int nFft, int sr, float fMin, float fMax) {
        float melMin = hzToMel(fMin);
        float melMax = hzToMel(fMax);

        float[] melPoints = new float[nMels + 2];
        for (int i = 0; i < nMels + 2; i++) {
            melPoints[i] = melToHz(melMin + i * (melMax - melMin) / (nMels + 1));
        }

        int freqBins = nFft / 2 + 1;
        float[] freqs = new float[freqBins];
        for (int k = 0; k < freqBins; k++) {
            freqs[k] = k * (float) sr / nFft;
        }

        float[][] filters = new float[nMels][freqBins];
        for (int m = 0; m < nMels; m++) {
            float left   = melPoints[m];
            float center = melPoints[m + 1];
            float right  = melPoints[m + 2];
            for (int k = 0; k < freqBins; k++) {
                float f = freqs[k];
                if (f >= left && f <= center) {
                    filters[m][k] = (f - left) / (center - left);
                } else if (f > center && f <= right) {
                    filters[m][k] = (right - f) / (right - center);
                }
            }
        }
        return filters;
    }

    private float hzToMel(float hz) {
        return 2595f * (float) Math.log10(1 + hz / 700f);
    }

    private float melToHz(float mel) {
        return 700f * ((float) Math.pow(10, mel / 2595f) - 1);
    }

    // ── Load model ──────────────────────────────────────────────

    private MappedByteBuffer loadModelFile(Context context) throws IOException {
        try (FileInputStream fis = new FileInputStream(
                context.getAssets().openFd(MODEL_FILE).getFileDescriptor())) {
            FileChannel channel = fis.getChannel();
            long offset = context.getAssets().openFd(MODEL_FILE).getStartOffset();
            long length = context.getAssets().openFd(MODEL_FILE).getDeclaredLength();
            return channel.map(FileChannel.MapMode.READ_ONLY, offset, length);
        }
    }
}
