package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/**
 * Processes a WAV file recorded during sleep and splits detected audio into
 * individual, distinct snoring episodes.
 */
public class AudioProcessor {

    private static final String TAG = "AudioProcessor";

    // ── Calibrated Segmentation & Noise Filters ─────────────────
    private static final long  MIN_GAP_MS           = 1000;   // 1.0s silence = split into new episode
    private static final long  MAX_EPISODE_MS       = 8000;   // 8s max duration per episode clip
    private static final long  MIN_EPISODE_MS       = 500;    // Discard noise bursts < 0.5s
    private static final float MIN_AMP_THRESHOLD    = 0.01f;  // Lowered to capture soft nightstand snoring
    private static final int   MIN_SNORING_WINDOWS   = 1;      // Allow short 1-window snore bursts
    private static final int   HOP_SAMPLES          = SnoringInferenceEngine.SAMPLES_PER_CLIP / 2; // 0.5s hop

    private final Context              context;
    private final SnoringInferenceEngine engine;

    public AudioProcessor(Context context) {
        this.context = context;
        this.engine  = new SnoringInferenceEngine(context);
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
    public List<SnoringEpisode> processFile(
            String wavFilePath,
            long   recordingStartMs,
            String sessionId,
            String date) throws IOException {

        List<SnoringEpisode> episodes = new ArrayList<>();

        try {
            float[] pcm = readWavAsPcmFloat(wavFilePath);
            Log.d(TAG, "Loaded PCM: " + pcm.length + " samples");

            if (pcm.length == 0) {
                Log.e(TAG, "Loaded PCM is empty. Check WAV file path.");
                return episodes;
            }

            int totalSamples = pcm.length;
            int clipSize     = SnoringInferenceEngine.SAMPLES_PER_CLIP;

            // ── Step 1: Slide window, collect snoring intervals ─────
            List<long[]> snoringWindows = new ArrayList<>(); // [startMs, endMs, peakAmp, avgAmp, confidence*1000]
            int snoringCount = 0;

            for (int offset = 0; offset + clipSize <= totalSamples; offset += HOP_SAMPLES) {
                float[] clip = Arrays.copyOfRange(pcm, offset, offset + clipSize);

                float maxAmp = peakAmplitude(clip);
                if (maxAmp < MIN_AMP_THRESHOLD) {
                    continue; // Skip complete silence
                }

                float confidence = engine.predict(clip);

                if (confidence >= SnoringInferenceEngine.SNORING_THRESHOLD) {
                    snoringCount++;

                    long windowStartMs = recordingStartMs + (long)(offset / (float) SnoringInferenceEngine.TARGET_SR * 1000);
                    long windowEndMs   = windowStartMs + 1000;
                    float avg          = avgAmplitude(clip);

                    snoringWindows.add(new long[]{
                            windowStartMs,
                            windowEndMs,
                            (long)(maxAmp * 1_000_000),
                            (long)(avg * 1_000_000),
                            (long)(confidence * 1_000_000)
                    });
                }
            }

            Log.d(TAG, "TOTAL SNORING WINDOWS DETECTED: " + snoringCount);
            if (snoringWindows.isEmpty()) return episodes;

            // ── Step 2: Split and merge windows into distinct episodes ─────
            List<long[]> merged = mergeWindows(snoringWindows);

            // ── Step 3: Export audio clips and build SnoringEpisode objects ─
            String clipsDir = context.getExternalFilesDir("snoring_clips") + "/" + date;
            new File(clipsDir).mkdirs();

            int episodeNum = 1;
            for (long[] ep : merged) {
                long startMs     = ep[0];
                long endMs       = ep[1];
                long durMs       = endMs - startMs;
                long windowCount = ep[5];

                // Filter out spurious short noise spikes
                if (durMs < MIN_EPISODE_MS || windowCount < MIN_SNORING_WINDOWS) {
                    Log.d(TAG, "Discarded noise burst (Duration: " + durMs + "ms, Windows: " + windowCount + ")");
                    continue;
                }

                float peak       = ep[2] / 1_000_000f;
                float avg        = ep[3] / 1_000_000f;
                float confidence = ep[4] / 1_000_000f;

                int startSample = (int)((startMs - recordingStartMs) / 1000f * SnoringInferenceEngine.TARGET_SR);
                int endSample   = Math.min((int)((endMs - recordingStartMs) / 1000f * SnoringInferenceEngine.TARGET_SR), pcm.length);

                float[] clip = Arrays.copyOfRange(pcm, startSample, endSample);

                String clipPath = clipsDir + "/episode_" + episodeNum + ".wav";
                saveAsWav(clip, clipPath, SnoringInferenceEngine.TARGET_SR);

                SnoringEpisode episode = new SnoringEpisode();
                episode.date          = date;
                episode.sessionId     = sessionId;
                episode.startTimeMs   = startMs;
                episode.endTimeMs     = endMs;
                episode.durationSec   = durMs / 1000f;
                episode.confidence    = confidence;
                episode.intensity     = SnoringEpisode.intensityFromConfidence(confidence);
                episode.peakAmplitude = peak;
                episode.avgAmplitude  = avg;
                episode.audioFilePath = clipPath;

                episodes.add(episode);
                episodeNum++;
            }

            Log.d(TAG, "Detected " + episodes.size() + " distinct snoring episodes");
            return episodes;

        } finally {
            engine.close();
        }
    }

    // ── Window merging & segmentation ──────────────────────────

    private List<long[]> mergeWindows(List<long[]> windows) {
        List<long[]> merged = new ArrayList<>();
        if (windows.isEmpty()) return merged;

        long[] w0 = windows.get(0);
        // Element format: [startMs, endMs, peakAmp, totalAvgAmpSum, maxConfidence, windowCount]
        long[] current = new long[]{w0[0], w0[1], w0[2], w0[3], w0[4], 1};

        for (int i = 1; i < windows.size(); i++) {
            long[] w = windows.get(i);
            long silenceGap  = w[0] - current[1];
            long newDuration = w[1] - current[0];

            // Merge IF silence gap is small AND episode duration stays under MAX_EPISODE_MS
            if (silenceGap <= MIN_GAP_MS && newDuration <= MAX_EPISODE_MS) {
                current[1] = w[1];                         // extend end time
                current[2] = Math.max(current[2], w[2]);   // peak amplitude
                current[3] += w[3];                        // sum average amplitudes
                current[4] = Math.max(current[4], w[4]);   // highest confidence
                current[5] += 1;                           // window count
            } else {
                // Compute true average amplitude before finishing episode
                current[3] = current[3] / current[5];
                merged.add(current);
                current = new long[]{w[0], w[1], w[2], w[3], w[4], 1};
            }
        }
        current[3] = current[3] / current[5];
        merged.add(current);
        return merged;
    }

    // ── Amplitude helpers ────────────────────────────────────────

    private float peakAmplitude(float[] samples) {
        float max = 0f;
        for (float s : samples) max = Math.max(max, Math.abs(s));
        return max;
    }

    private float avgAmplitude(float[] samples) {
        float sum = 0f;
        for (float s : samples) sum += Math.abs(s);
        return sum / samples.length;
    }

    // ── WAV I/O ─────────────────────────────────────────────────

    public float[] readWavAsPcmFloat(String path) throws IOException {
        File file = new File(path);
        if (!file.exists()) {
            Log.e(TAG, "File does not exist: " + path);
            return new float[0];
        }

        FileInputStream fis = new FileInputStream(file);
        DataInputStream dis = new DataInputStream(new BufferedInputStream(fis));

        byte[] riff = new byte[4]; dis.readFully(riff);
        readInt(dis);
        byte[] wave = new byte[4]; dis.readFully(wave);

        int sampleRate = SnoringInferenceEngine.TARGET_SR;
        int numChannels = 1;
        int bitsPerSample = 16;
        byte[] rawData = null;

        while (dis.available() > 0) {
            byte[] chunkId = new byte[4];
            if (dis.read(chunkId) < 4) break;
            int chunkSize = Integer.reverseBytes(readInt(dis));
            int paddedSize = (chunkSize % 2 != 0) ? chunkSize + 1 : chunkSize;
            String id = new String(chunkId);

            if (id.equals("fmt ")) {
                int subChunkSize = chunkSize;
                int audioFormat  = Short.reverseBytes(readShort(dis)) & 0xFFFF;
                numChannels      = Short.reverseBytes(readShort(dis)) & 0xFFFF;
                sampleRate       = Integer.reverseBytes(readInt(dis));
                readInt(dis);
                readShort(dis);
                bitsPerSample    = Short.reverseBytes(readShort(dis)) & 0xFFFF;

                if (subChunkSize > 16) dis.skipBytes(subChunkSize - 16);
                if (subChunkSize % 2 != 0) dis.skipBytes(1);
            } else if (id.equals("data")) {
                rawData = new byte[chunkSize];
                dis.readFully(rawData);
                if (chunkSize % 2 != 0) dis.skipBytes(1);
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

        if (bitsPerSample == 16) {
            for (int i = 0; i < numSamples; i++) {
                samples[i] = buf.getShort() / 32768f;
            }
        } else if (bitsPerSample == 32) {
            for (int i = 0; i < numSamples; i++) {
                samples[i] = buf.getFloat();
            }
        }

        if (numChannels == 2) {
            float[] mono = new float[numSamples / 2];
            for (int i = 0; i < mono.length; i++) {
                mono[i] = (samples[i * 2] + samples[i * 2 + 1]) / 2f;
            }
            samples = mono;
        }

        if (sampleRate != SnoringInferenceEngine.TARGET_SR) {
            samples = resample(samples, sampleRate, SnoringInferenceEngine.TARGET_SR);
        }

        return samples;
    }

    private float[] resample(float[] input, int fromSr, int toSr) {
        int outLen = (int)((long) input.length * toSr / fromSr);
        float[] out = new float[outLen];
        double ratio = (double) input.length / outLen;
        for (int i = 0; i < outLen; i++) {
            double pos = i * ratio;
            int lo = (int) pos;
            int hi = Math.min(lo + 1, input.length - 1);
            float frac = (float)(pos - lo);
            out[i] = input[lo] * (1 - frac) + input[hi] * frac;
        }
        return out;
    }

    public static void saveAsWav(float[] samples, String path, int sampleRate) throws IOException {
        int dataSize = samples.length * 2;
        FileOutputStream fos = new FileOutputStream(path);
        DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(fos));

        dos.writeBytes("RIFF");
        writeIntLE(dos, 36 + dataSize);
        dos.writeBytes("WAVE");
        dos.writeBytes("fmt ");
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

    private static int   readInt(DataInputStream d)   throws IOException { return d.readInt(); }
    private static short readShort(DataInputStream d) throws IOException { return d.readShort(); }

    private static void writeIntLE(DataOutputStream d, int v) throws IOException {
        d.write(v & 0xFF); d.write((v >> 8) & 0xFF);
        d.write((v >> 16) & 0xFF); d.write((v >> 24) & 0xFF);
    }
    private static void writeShortLE(DataOutputStream d, short v) throws IOException {
        d.write(v & 0xFF); d.write((v >> 8) & 0xFF);
    }
}