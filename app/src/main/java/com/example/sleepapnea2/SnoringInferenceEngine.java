package com.example.sleepapnea2;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.util.Log;
import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Runs the trained CNN classifier on ONE 1-second window's spectrogram.
 *
 * The exported model (snoring_model_quant.tflite) is a single-output binary
 * classifier: input is a spectrogram [1, NUM_FRAMES, NUM_FREQ_BINS, 1],
 * output is one sigmoid probability [1, 1] -- "is this window snoring?".
 * It does NOT take raw PCM and does NOT emit a multi-episode summary itself;
 * that aggregation happens in AudioProcessor, which calls predict() once per
 * 1-second window across the whole recording (mirroring the notebook's
 * analyze_snoring_audio()).
 */
public class SnoringInferenceEngine {

    private static final String TAG = "SnoringEngine";
    private static final String MODEL_FILE = "snoring_model_quant.tflite";

    public static final int TARGET_SR = 16000;
    public static final int WINDOW_SAMPLES = 16000;                 // 1 second @ 16kHz
    public static final int STFT_FRAME_LENGTH = 320;
    public static final int STFT_FRAME_STEP = 32;
    public static final int STFT_FFT_LENGTH = 512;                  // next pow2 >= frame length
    public static final int NUM_FRAMES =
            1 + (WINDOW_SAMPLES - STFT_FRAME_LENGTH) / STFT_FRAME_STEP; // 491
    public static final int NUM_FREQ_BINS = STFT_FFT_LENGTH / 2 + 1;    // 257

    private Interpreter interpreter;

    public SnoringInferenceEngine(Context context) {
        try {
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(2);
            MappedByteBuffer modelBuf = loadModelFile(context);
            interpreter = new Interpreter(modelBuf, options);
            Log.d(TAG, "Loaded " + MODEL_FILE);
        } catch (IOException e) {
            Log.e(TAG, "Failed to load model", e);
        }
    }

    public boolean isReady() {
        return interpreter != null;
    }

    /**
     * Runs the model on one window's spectrogram.
     * @param spectrogram shape [NUM_FRAMES][NUM_FREQ_BINS][1]
     * @return probability in [0, 1] that this window contains snoring
     */
    public float predict(float[][][] spectrogram) {
        if (interpreter == null) {
            throw new IllegalStateException("Interpreter not loaded");
        }
        float[][][][] input = new float[][][][]{ spectrogram };
        float[][] output = new float[1][1];
        interpreter.run(input, output);
        return output[0][0];
    }

    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
    }

    private MappedByteBuffer loadModelFile(Context context) throws IOException {
        AssetFileDescriptor fd = context.getAssets().openFd(MODEL_FILE);
        FileInputStream fis = new FileInputStream(fd.getFileDescriptor());
        FileChannel channel = fis.getChannel();
        return channel.map(FileChannel.MapMode.READ_ONLY,
                fd.getStartOffset(), fd.getDeclaredLength());
    }
}
