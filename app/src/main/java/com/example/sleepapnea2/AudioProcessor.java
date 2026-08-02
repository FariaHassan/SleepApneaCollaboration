package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/**
 * Processes a WAV file recorded during sleep using the structured inference engine.
 */
public class AudioProcessor {

    private static final String TAG = "AudioProcessor";

    private final Context context;
    private final SnoringInferenceEngine engine;

    public AudioProcessor(Context context) {
        this.context = context;
        this.engine = new SnoringInferenceEngine(context);
    }

    /**
     * Analyse a WAV file recorded from sleep.
     *
     * @param wavFilePath      absolute path to the WAV file
     * @param recordingStartMs epoch ms when recording started
     * @param sessionId        unique id for this recording session
     * @param date             "yyyy-MM-dd" date string
     * @return list of detected SnoringEpisode objects
     */

    public SnoringAnalysisResult processFile(
            String wavFilePath,
            long recordingStartMs,
            String sessionId,
            String date) throws IOException {

        try {
            // 1. Read the full WAV file
            float[] pcm = readWavAsPcmFloat(wavFilePath);
            if (pcm.length == 0) {
                Log.e(TAG, "Loaded PCM is empty or file missing.");
                return null; // Return null if file is empty
            }

            // 2. Convert to byte array for the quantized TFLite engine
            byte[] pcmBytes = floatToBytes(pcm);

            // 3. Run Inference
            SnoringAnalysisResult result = engine.processFullAudio(pcmBytes);

            // Return early if no episodes detected
            if (result == null || result.episodes == null || result.episodes.isEmpty()) {
                return result;
            }

            // 4. Extract clips based on results returned by the model
            String clipsDir = context.getExternalFilesDir("snoring_clips") + "/" + date;
            new File(clipsDir).mkdirs();

            int episodeNum = 1;
            for (SnoringAnalysisResult.Episode ep : result.episodes) {
                // Save specific clip
                int startSample = (int)(ep.start_sec * SnoringInferenceEngine.TARGET_SR);
                int endSample = Math.min((int)(ep.end_sec * SnoringInferenceEngine.TARGET_SR), pcm.length);
                float[] clip = Arrays.copyOfRange(pcm, startSample, endSample);

                String clipPath = clipsDir + "/episode_" + episodeNum + ".wav";
                saveAsWav(clip, clipPath, SnoringInferenceEngine.TARGET_SR);

                // Attach the generated file path to the episode object
                ep.audio_file_path = clipPath;
                episodeNum++;
            }

            Log.d(TAG, "Detected " + result.episodes.size() + " distinct snoring episodes.");
            return result; // Correctly return the result object

        } finally {
            engine.close();
        }
    }

    /**
     * Helper to convert float array to byte array for quantized model input.
     */
    private byte[] floatToBytes(float[] samples) {
        ByteBuffer buf = ByteBuffer.allocate(samples.length * 2); // Assuming 16-bit PCM
        buf.order(ByteOrder.LITTLE_ENDIAN);
        for (float s : samples) {
            buf.putShort((short)(s * 32767));
        }
        return buf.array();
    }

    // ── WAV I/O (Maintained for utility) ─────────────────────────

    public float[] readWavAsPcmFloat(String path) throws IOException {
        File file = new File(path);
        if (!file.exists()) return new float[0];

        FileInputStream fis = new FileInputStream(file);
        DataInputStream dis = new DataInputStream(new BufferedInputStream(fis));

        // Skip RIFF header
        dis.skipBytes(12);

        int sampleRate = SnoringInferenceEngine.TARGET_SR;
        int bitsPerSample = 16;
        int numChannels = 1;
        byte[] rawData = null;

        while (dis.available() > 0) {
            byte[] chunkId = new byte[4];
            if (dis.read(chunkId) < 4) break;
            int chunkSize = Integer.reverseBytes(dis.readInt());
            int paddedSize = (chunkSize % 2 != 0) ? chunkSize + 1 : chunkSize;
            String id = new String(chunkId);

            if (id.equals("fmt ")) {
                dis.skipBytes(2); // format
                numChannels = Short.reverseBytes(dis.readShort()) & 0xFFFF;
                sampleRate = Integer.reverseBytes(dis.readInt());
                dis.skipBytes(6);
                bitsPerSample = Short.reverseBytes(dis.readShort()) & 0xFFFF;
                if (chunkSize > 16) dis.skipBytes(chunkSize - 16);
            } else if (id.equals("data")) {
                rawData = new byte[chunkSize];
                dis.readFully(rawData);
                break;
            } else {
                dis.skipBytes(paddedSize);
            }
        }
        dis.close();

        if (rawData == null) return new float[0];

        int numSamples = rawData.length / (bitsPerSample / 8);
        float[] samples = new float[numSamples];
        ByteBuffer buf = ByteBuffer.wrap(rawData).order(ByteOrder.LITTLE_ENDIAN);

        for (int i = 0; i < numSamples; i++) {
            samples[i] = buf.getShort() / 32768f;
        }

        if (numChannels == 2) {
            float[] mono = new float[numSamples / 2];
            for (int i = 0; i < mono.length; i++) mono[i] = (samples[i*2] + samples[i*2+1]) / 2f;
            samples = mono;
        }

        return samples;
    }

    public static void saveAsWav(float[] samples, String path, int sampleRate) throws IOException {
        int dataSize = samples.length * 2;
        FileOutputStream fos = new FileOutputStream(path);
        DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(fos));
        dos.writeBytes("RIFF");
        writeIntLE(dos, 36 + dataSize);
        dos.writeBytes("WAVEfmt ");
        writeIntLE(dos, 16);
        writeShortLE(dos, (short) 1);
        writeShortLE(dos, (short) 1);
        writeIntLE(dos, sampleRate);
        writeIntLE(dos, sampleRate * 2);
        writeShortLE(dos, (short) 2);
        writeShortLE(dos, (short) 16);
        dos.writeBytes("data");
        writeIntLE(dos, dataSize);
        for (float s : samples) {
            short val = (short) Math.max(-32768, Math.min(32767, (int)(s * 32767)));
            writeShortLE(dos, val);
        }
        dos.close();
    }

    private static void writeIntLE(DataOutputStream d, int v) throws IOException {
        d.write(v & 0xFF); d.write((v >> 8) & 0xFF); d.write((v >> 16) & 0xFF); d.write((v >> 24) & 0xFF);
    }
    private static void writeShortLE(DataOutputStream d, short v) throws IOException {
        d.write(v & 0xFF); d.write((v >> 8) & 0xFF);
    }
}