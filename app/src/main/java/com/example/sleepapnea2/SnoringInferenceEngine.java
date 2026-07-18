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
import java.util.HashMap;
import java.util.Map;

/**
 * Two-stage snoring detection pipeline:
 *
 * Stage 1 — YAMNet (yamnet.tflite)
 *   Input  : float32[15600]     — 1 second of audio at 16kHz (flat 1D)
 *   Output 0: float32[1, 521]   — class scores   (ignored)
 *   Output 1: float32[1, 1024]  — embeddings     ✅ used
 *   Output 2: float32[1, 64]    — log-mel spec   (ignored)
 *
 * Stage 2 — Classifier (classifier.tflite)
 *   Input  : float32[1, 1024]   — YAMNet embeddings
 *   Output : float32[1, 1]      — sigmoid snoring probability
 */
public class SnoringInferenceEngine {

    private static final String TAG              = "SnoringEngine";
    private static final String YAMNET_MODEL     = "yamnet.tflite";
    private static final String CLASSIFIER_MODEL = "classifier.tflite";

    public static final int   TARGET_SR         = 16000;
    public static final int   SAMPLES_PER_CLIP  = 15600; // 16000 * 0.975s
    public static final int   EMBEDDING_SIZE    = 1024;
    public static final float SNORING_THRESHOLD = 0.50f;

    private Interpreter yamnetInterpreter;
    private Interpreter classifierInterpreter;

    public SnoringInferenceEngine(Context context) {
        try {
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(2);

            yamnetInterpreter     = new Interpreter(loadModelFile(context, YAMNET_MODEL),     options);
            classifierInterpreter = new Interpreter(loadModelFile(context, CLASSIFIER_MODEL), options);

            Log.d(TAG, "✅ Both models loaded successfully");

            // Log tensor details for debugging
            Log.d(TAG, "YAMNet input count:  " + yamnetInterpreter.getInputTensorCount());
            Log.d(TAG, "YAMNet output count: " + yamnetInterpreter.getOutputTensorCount());
            for (int i = 0; i < yamnetInterpreter.getOutputTensorCount(); i++) {
                Log.d(TAG, "YAMNet output " + i + " shape="
                        + java.util.Arrays.toString(yamnetInterpreter.getOutputTensor(i).shape()));
            }

        } catch (IOException e) {
            Log.e(TAG, "❌ Failed to load model", e);
        }
    }

    // ── Public API ──────────────────────────────────────────────

    public float predict(float[] pcmSamples) {
        if (yamnetInterpreter == null || classifierInterpreter == null) {
            Log.e(TAG, "Interpreters not initialised");
            return 0f;
        }

        float[] embeddings = runYamnet(pcmSamples);
        if (embeddings == null) return 0f;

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
        try {
            yamnetInterpreter.resizeInput(0, new int[]{pcmSamples.length});
            yamnetInterpreter.allocateTensors();

            ByteBuffer inputBuf = ByteBuffer.allocateDirect(pcmSamples.length * Float.BYTES);
            inputBuf.order(ByteOrder.nativeOrder());
            for (float s : pcmSamples) inputBuf.putFloat(s);
            inputBuf.rewind();

            // Get actual output shapes after resize
            int numFrames = yamnetInterpreter.getOutputTensor(1).shape()[0];
            Log.d(TAG, "YAMNet num frames: " + numFrames);

            float[][] scores     = new float[numFrames][521];
            float[][] embeddings = new float[numFrames][EMBEDDING_SIZE];
            float[][] logMel     = new float[numFrames][64];

            Map<Integer, Object> outputs = new HashMap<>();
            outputs.put(0, scores);
            outputs.put(1, embeddings);
            outputs.put(2, logMel);

            yamnetInterpreter.runForMultipleInputsOutputs(new Object[]{inputBuf}, outputs);

            // Average all frame embeddings into one vector
            float[] avgEmbedding = new float[EMBEDDING_SIZE];
            for (int frame = 0; frame < numFrames; frame++) {
                for (int i = 0; i < EMBEDDING_SIZE; i++) {
                    avgEmbedding[i] += embeddings[frame][i];
                }
            }
            for (int i = 0; i < EMBEDDING_SIZE; i++) {
                avgEmbedding[i] /= numFrames;
            }

            Log.d(TAG, "YAMNet ✅ frames=" + numFrames
                    + " avg_embedding[0]=" + avgEmbedding[0]
                    + " avg_embedding[1]=" + avgEmbedding[1]);

            return avgEmbedding;

        } catch (Exception e) {
            Log.e(TAG, "YAMNet inference failed: " + e.getMessage());
            return null;
        }
    }

    // ── Stage 2: Classifier ──────────────────────────────────────

    private float runClassifier(float[] embeddings) {
        try {
            // Resize classifier input to [1, 1024] dynamically
            classifierInterpreter.resizeInput(0, new int[]{1, EMBEDDING_SIZE});
            classifierInterpreter.allocateTensors();

            // Input: float32[1, 1024]
            ByteBuffer inputBuf = ByteBuffer.allocateDirect(1 * EMBEDDING_SIZE * Float.BYTES);
            inputBuf.order(ByteOrder.nativeOrder());
            for (float v : embeddings) inputBuf.putFloat(v);
            inputBuf.rewind();

            // Output: float32[1, 1] sigmoid probability
            float[][] output = new float[1][1];
            classifierInterpreter.run(inputBuf, output);

            float prob = output[0][0];
            Log.d(TAG, "Snoring probability: " + prob);
            return prob;

        } catch (Exception e) {
            Log.e(TAG, "Classifier inference failed: " + e.getMessage());
            return 0f;
        }
    }
    // ── Model loader ─────────────────────────────────────────────

    private MappedByteBuffer loadModelFile(Context context, String modelName) throws IOException {
        android.content.res.AssetFileDescriptor fd = context.getAssets().openFd(modelName);
        FileInputStream fis     = new FileInputStream(fd.getFileDescriptor());
        FileChannel     channel = fis.getChannel();
        return channel.map(FileChannel.MapMode.READ_ONLY,
                fd.getStartOffset(), fd.getDeclaredLength());
    }
}

// snoring detect hoy