package com.example.sleepapnea2;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.util.Log;
import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Optimized snoring detection engine using the quantized end-to-end model.
 *
 * This engine processes full audio files via ByteBuffer and returns
 * a structured SnoringAnalysisResult.
 */
public class SnoringInferenceEngine {

    private static final String TAG = "SnoringEngine";
    private static final String MODEL_FILE = "snoring_model_quant.tflite";
    public static final int TARGET_SR = 16000;
    private Interpreter interpreter;

    public SnoringInferenceEngine(Context context) {
        try {
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(2);
            MappedByteBuffer modelBuf = loadModelFile(context);
            interpreter = new Interpreter(modelBuf, options);
            Log.d(TAG, "✅ " + MODEL_FILE + " loaded successfully");
        } catch (IOException e) {
            Log.e(TAG, "❌ Failed to load model", e);
        }
    }

    /**
     * Processes raw PCM audio data and returns a structured analysis result.
     * Replaces the old per-second sliding window approach[cite: 14, 20].
     */
    public SnoringAnalysisResult processFullAudio(byte[] pcmData) {
        if (interpreter == null) return null;

        // 1. Prepare ByteBuffer for Quantized TFLite model
        ByteBuffer inputBuf = ByteBuffer.allocateDirect(pcmData.length);
        inputBuf.order(ByteOrder.nativeOrder());
        inputBuf.put(pcmData);
        inputBuf.rewind();

        // 2. Define output maps for the multi-output model
        // Output 0: Summary metrics [1, 4]
        // Output 1: Episode list [100, 4]
        Map<Integer, Object> outputs = new HashMap<>();
        outputs.put(0, new float[1][4]);
        outputs.put(1, new float[100][4]);

        interpreter.runForMultipleInputsOutputs(new Object[]{inputBuf}, outputs);

        return parseModelOutput(outputs);
    }

    /**
     * Maps the model's output tensors into the SnoringAnalysisResult DTO.
     */
    private SnoringAnalysisResult parseModelOutput(Map<Integer, Object> outputs) {
        SnoringAnalysisResult result = new SnoringAnalysisResult();
        float[][] summaryData = (float[][]) outputs.get(0);
        float[][] episodeData = (float[][]) outputs.get(1);

        // Map Summary metrics
        result.summary = new SnoringAnalysisResult.Summary();
        result.summary.total_duration_sec = summaryData[0][0];
        result.summary.num_episodes = (int) summaryData[0][1];
        result.summary.snoring_frequency_per_hour = summaryData[0][2];
        result.summary.avg_intensity_db = summaryData[0][3];

        // Map Episodes list
        result.episodes = new ArrayList<>();
        for (float[] epData : episodeData) {
            // Stop if we reach padding (assuming zero-filled padding)
            if (epData[0] == 0 && epData[1] == 0) break;

            SnoringAnalysisResult.Episode ep = new SnoringAnalysisResult.Episode();
            ep.start_sec = epData[0];
            ep.end_sec = epData[1];
            ep.duration_sec = epData[2];
            ep.peak_intensity_db = epData[3];
            result.episodes.add(ep);
        }
        return result;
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