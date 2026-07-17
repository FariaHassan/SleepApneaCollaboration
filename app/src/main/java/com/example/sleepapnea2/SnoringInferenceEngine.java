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
 * Two-stage snoring detection pipeline:
 *
 * Stage 1 — YAMNet (yamnet.tflite)
 *   Input  : float32[1, 15600]  — 1 second of audio at 16kHz (mono)
 *   Output : float32[1, 1024]   — audio embeddings
 *
 * Stage 2 — Classifier (classifier.tflite)
 *   Input  : float32[1, 1024]   — YAMNet embeddings
 *   Output : float32[1, 1]      — sigmoid probability (snoring likelihood)
 */
public class SnoringInferenceEngine {

    private static final String TAG              = "SnoringEngine";
    private static final String YAMNET_MODEL     = "yamnet.tflite";
    private static final String CLASSIFIER_MODEL = "classifier.tflite";

    // YAMNet expects 16kHz audio — 1 second = 15600 samples
    public static final int   TARGET_SR         = 16000;
    public static final int   SAMPLES_PER_CLIP  = 15600;
    public static final int   EMBEDDING_SIZE    = 1024;
    public static final float SNORING_THRESHOLD = 0.50f;

    private Interpreter yamnetInterpreter;
    private Interpreter classifierInterpreter;

    public SnoringInferenceEngine(Context context) {
        try {
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(2);

            MappedByteBuffer yamnetBuffer     = loadModelFile(context, YAMNET_MODEL);
            MappedByteBuffer classifierBuffer = loadModelFile(context, CLASSIFIER_MODEL);

            yamnetInterpreter     = new Interpreter(yamnetBuffer, options);
            classifierInterpreter = new Interpreter(classifierBuffer, options);

            Log.d(TAG, "✅ Both models loaded successfully");

            // ===== YAMNet Information =====
            Log.d(TAG, "Input Tensor Count: " + yamnetInterpreter.getInputTensorCount());

            for (int i = 0; i < yamnetInterpreter.getInputTensorCount(); i++) {
                Log.d(TAG,
                        "Input " + i +
                                " shape=" + java.util.Arrays.toString(yamnetInterpreter.getInputTensor(i).shape()) +
                                " type=" + yamnetInterpreter.getInputTensor(i).dataType());
            }

            Log.d(TAG, "Output Tensor Count: " + yamnetInterpreter.getOutputTensorCount());

            for (int i = 0; i < yamnetInterpreter.getOutputTensorCount(); i++) {
                Log.d(TAG,
                        "Output " + i +
                                " shape=" + java.util.Arrays.toString(yamnetInterpreter.getOutputTensor(i).shape()));
            }

        } catch (IOException e) {
            Log.e(TAG, "❌ Failed to load model", e);
        }
    }

    // ── Public API ──────────────────────────────────────────────

    /**
     * Run full two-stage inference on 1 second of 16kHz PCM audio.
     * @param pcmSamples float array of exactly 15600 samples (normalised -1 to 1)
     * @return snoring probability [0.0, 1.0]
     */
    public float predict(float[] pcmSamples) {
        if (yamnetInterpreter == null || classifierInterpreter == null) {
            Log.e(TAG, "Interpreters not initialised");
            return 0f;
        }

        // ── Stage 1: YAMNet → embeddings ────────────────────────
        float[] embeddings = runYamnet(pcmSamples);
        if (embeddings == null) return 0f;

        // ── Stage 2: Classifier → snoring probability ────────────
        return runClassifier(embeddings);
    }

    public boolean isSnoring(float[] pcmSamples) {
        return predict(pcmSamples) >= SNORING_THRESHOLD;
    }

    public void close() {
        if (yamnetInterpreter     != null) { yamnetInterpreter.close();     yamnetInterpreter     = null; }
        if (classifierInterpreter != null) { classifierInterpreter.close(); classifierInterpreter = null; }
    }

    // ── Stage 1: YAMNet ─────────────────────────────────────────

    private float[] runYamnet(float[] pcmSamples) {
        // Input buffer: float32[1, 15600]
        ByteBuffer inputBuf = ByteBuffer.allocateDirect(1 * SAMPLES_PER_CLIP * Float.BYTES);
        inputBuf.order(ByteOrder.nativeOrder());

        // Pad or truncate to exactly SAMPLES_PER_CLIP
        for (int i = 0; i < SAMPLES_PER_CLIP; i++) {
            float sample = (i < pcmSamples.length) ? pcmSamples[i] : 0f;
            inputBuf.putFloat(sample);
        }
        inputBuf.rewind();

        // YAMNet output: embeddings float32[1, 1024]
        // YAMNet may output multiple frames — we take the first frame
        // Check actual output tensor shape
        int[] outputShape = yamnetInterpreter.getOutputTensor(0).shape();
        Log.d(TAG, "YAMNet output shape: " + java.util.Arrays.toString(outputShape));

        // Allocate for [frames, 1024] — frames depends on audio length
        // For 1 second at 16kHz with YAMNet's hop, typically 1 frame
        float[][] embeddingOutput = new float[outputShape[0]][EMBEDDING_SIZE];

        try {
            yamnetInterpreter.run(inputBuf, embeddingOutput);
        } catch (Exception e) {
            Log.e(TAG, "YAMNet inference failed: " + e.getMessage());
            return null;
        }

        // Return first frame's embeddings
        return embeddingOutput[0];
    }

    // ── Stage 2: Classifier ──────────────────────────────────────

    private float runClassifier(float[] embeddings) {
        // Input: float32[1, 1024]
        ByteBuffer inputBuf = ByteBuffer.allocateDirect(1 * EMBEDDING_SIZE * Float.BYTES);
        inputBuf.order(ByteOrder.nativeOrder());
        for (float v : embeddings) inputBuf.putFloat(v);
        inputBuf.rewind();

        // Output: float32[1, 1] — sigmoid probability
        float[][] output = new float[1][1];

        try {
            classifierInterpreter.run(inputBuf, output);
        } catch (Exception e) {
            Log.e(TAG, "Classifier inference failed: " + e.getMessage());
            return 0f;
        }

        float prob = output[0][0];
        Log.d(TAG, "Snoring probability: " + prob);
        return prob;
    }

    // ── Model loader ─────────────────────────────────────────────

    private MappedByteBuffer loadModelFile(Context context, String modelName) throws IOException {
        android.content.res.AssetFileDescriptor fd = context.getAssets().openFd(modelName);
        FileInputStream fis = new FileInputStream(fd.getFileDescriptor());
        FileChannel channel = fis.getChannel();
        return channel.map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getDeclaredLength());
    }
}
