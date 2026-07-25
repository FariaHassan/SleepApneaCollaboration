package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/**
 * Processes a WAV file recorded during sleep.
 *
 * How timestamps work:
 * ─────────────────────────────────────────────────────────────
 * The recording file has a known start time (e.g. 23:00:00).
 * We slide a 1-second window (22050 samples) with a 0.5s hop
 * over the entire PCM data. For each window:
 *   1. Run TFLite inference → snoring probability
 *   2. If probability >= threshold → mark that second as "snoring"
 *   3. Merge consecutive snoring windows into episodes
 *   4. Timestamp = recordingStartMs + (window_index × HOP_MS)
 *
 * Episode segmentation:
 * ─────────────────────────────────────────────────────────────
 * A new episode starts when a snoring window follows a gap of
 * >= MIN_GAP_MS of non-snoring. Episodes shorter than
 * MIN_EPISODE_MS are discarded as noise.
 */
public class AudioProcessor {

    private static final String TAG = "AudioProcessor";

    // Segmentation thresholds
    private static final long  MIN_GAP_MS     = 2000;  // 2 s silence = new episode
    private static final long  MIN_EPISODE_MS = 1000;  // discard clips < 1 s
    private static final int   HOP_SAMPLES    = SnoringInferenceEngine.SAMPLES_PER_CLIP / 2; // 0.5s hop
    private static final long  HOP_MS         = 500;

    private final Context              context;
    private final SnoringInferenceEngine engine;

    public AudioProcessor(Context context) {
        this.context = context;
        this.engine  = new SnoringInferenceEngine(context);
    }

    // ── Main entry point ────────────────────────────────────────

    /**
     * Analyse a WAV file recorded from sleep.
     *
     * @param wavFilePath     absolute path to the WAV file
     * @param recordingStartMs  epoch ms when recording started (from System.currentTimeMillis()
     *                          saved when recording began)
     * @param sessionId       unique id for this recording session
     * @param date            "yyyy-MM-dd" date string
     * @return list of detected SnoringEpisode objects (not yet saved to DB)
     */
    public List<SnoringEpisode> processFile(
            String wavFilePath,
            long   recordingStartMs,
            String sessionId,
            String date) throws IOException {

        float[] pcm = readWavAsPcmFloat(wavFilePath);
        Log.d(TAG, "Loaded PCM: " + pcm.length + " samples");

        List<SnoringEpisode> episodes = new ArrayList<>();
        int totalSamples = pcm.length;
        int clipSize     = SnoringInferenceEngine.SAMPLES_PER_CLIP;

        // ── Step 1: slide window, collect snoring intervals ─────
        List<long[]> snoringWindows = new ArrayList<>(); // [startMs, endMs, peakAmp, confidence*1000]
        int snoringCount = 0;
        for (int offset = 0; offset + clipSize <= totalSamples; offset += HOP_SAMPLES) {
            float[] clip = Arrays.copyOfRange(pcm, offset, offset + clipSize);

            // DEBUG: check if audio window has actual sound
            float maxAmp = 0f;
            for (float s : clip) maxAmp = Math.max(maxAmp, Math.abs(s));
            Log.d(TAG, "Window offset=" + offset + " maxAmplitude=" + maxAmp);

            float confidence = engine.predict(clip);

            Log.d(TAG, "Window confidence = " + confidence);

            if (confidence >= SnoringInferenceEngine.SNORING_THRESHOLD) {

                snoringCount++;

                Log.d(TAG, "SNORING DETECTED!");

                long windowStartMs = recordingStartMs + (long)(offset / (float) SnoringInferenceEngine.TARGET_SR * 1000);
                long windowEndMs   = windowStartMs + 1000;

                Log.d(TAG,
                        "Start: " + windowStartMs +
                                " End: " + windowEndMs +
                                " Confidence: " + confidence);

                float peak = peakAmplitude(clip);
                float avg  = avgAmplitude(clip);

                snoringWindows.add(new long[]{
                        windowStartMs,
                        windowEndMs,
                        (long)(peak * 1_000_000),
                        (long)(avg * 1_000_000),
                        (long)(confidence * 1_000_000)
                });
            }


        }
        Log.d(TAG, "TOTAL SNORING WINDOWS: " + snoringCount);
        Log.d(TAG, "==================================");
        Log.d(TAG, "TOTAL SNORING WINDOWS = " + snoringCount);
        Log.d(TAG, "==================================");
        if (snoringWindows.isEmpty()) return episodes;

        // ── Step 2: merge consecutive windows into episodes ─────
        List<long[]> merged = mergeWindows(snoringWindows);

        // ── Step 3: build SnoringEpisode objects ────────────────
        String clipsDir = context.getExternalFilesDir("snoring_clips") + "/" + date;
        new File(clipsDir).mkdirs();

        int episodeNum = 1;
        for (long[] ep : merged) {
            long startMs = ep[0];
            long endMs   = ep[1];
            long durMs   = endMs - startMs;

            if (durMs < MIN_EPISODE_MS) continue;

            float peak       = ep[2] / 1_000_000f;
            float avg        = ep[3] / 1_000_000f;
            float confidence = ep[4] / 1_000_000f;

            // REPLACE WITH THIS — caps saved clip at 7 seconds:
            int startSample = (int)((startMs - recordingStartMs) / 1000f * SnoringInferenceEngine.TARGET_SR);
            int endSample   = Math.min((int)((endMs - recordingStartMs) / 1000f * SnoringInferenceEngine.TARGET_SR), pcm.length);

            // Cap clip at 7 seconds maximum
            int maxClipSamples = (int)(7.0f * SnoringInferenceEngine.TARGET_SR);
            if (endSample - startSample > maxClipSamples) {
                endSample = startSample + maxClipSamples;
            }

            float[] clip    = Arrays.copyOfRange(pcm, startSample, endSample);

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

        engine.close();
        Log.d(TAG, "Detected " + episodes.size() + " episodes");
        return episodes;
    }

    // ── Window merging ──────────────────────────────────────────

    private List<long[]> mergeWindows(List<long[]> windows) {
        List<long[]> merged = new ArrayList<>();
        long[] current = windows.get(0).clone();

        for (int i = 1; i < windows.size(); i++) {
            long[] w = windows.get(i);
            if (w[0] - current[1] <= MIN_GAP_MS) {
                // Extend current episode
                current[1] = w[1];
                current[2] = Math.max(current[2], w[2]); // keep peak
                current[3] = (current[3] + w[3]) / 2;   // avg amplitude
                current[4] = Math.max(current[4], w[4]); // keep highest confidence
            } else {
                merged.add(current);
                current = w.clone();
            }
        }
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

    /**
     * Reads a 16-bit PCM WAV file and returns normalised float[-1, 1] samples.
     * Resamples to TARGET_SR if the file SR differs.
     */
    public float[] readWavAsPcmFloat(String path) throws IOException {
        FileInputStream fis = new FileInputStream(path);
        DataInputStream dis = new DataInputStream(new BufferedInputStream(fis));

        // Read RIFF header
        byte[] riff = new byte[4]; dis.read(riff); // "RIFF"
        readInt(dis);                               // chunk size
        byte[] wave = new byte[4]; dis.read(wave); // "WAVE"

        // Read fmt sub-chunk
        byte[] fmt = new byte[4]; dis.read(fmt);   // "fmt "
        int    subChunkSize = Integer.reverseBytes(readInt(dis));
        int    audioFormat  = Short.reverseBytes(readShort(dis)) & 0xFFFF;
        int    numChannels  = Short.reverseBytes(readShort(dis)) & 0xFFFF;
        int    sampleRate   = Integer.reverseBytes(readInt(dis));
        readInt(dis);  // byte rate
        readShort(dis); // block align
        int bitsPerSample   = Short.reverseBytes(readShort(dis)) & 0xFFFF;
        if (subChunkSize > 16) dis.skipBytes(subChunkSize - 16);

        // Read data sub-chunk
        byte[] dataId = new byte[4]; dis.read(dataId); // "data"
        int dataSize = Integer.reverseBytes(readInt(dis));
        byte[] rawData = new byte[dataSize];
        dis.readFully(rawData);
        dis.close();

        // Convert bytes → float
        int numSamples = dataSize / (bitsPerSample / 8);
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

        // Mix down to mono if stereo
        if (numChannels == 2) {
            float[] mono = new float[numSamples / 2];
            for (int i = 0; i < mono.length; i++) {
                mono[i] = (samples[i * 2] + samples[i * 2 + 1]) / 2f;
            }
            samples = mono;
        }

        // Resample if needed
        if (sampleRate != SnoringInferenceEngine.TARGET_SR) {
            samples = resample(samples, sampleRate, SnoringInferenceEngine.TARGET_SR);
        }

        return samples;
    }

    /** Linear interpolation resampler */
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

    /** Saves float PCM as 16-bit mono WAV */
    public static void saveAsWav(float[] samples, String path, int sampleRate) throws IOException {
        int dataSize = samples.length * 2;
        FileOutputStream fos = new FileOutputStream(path);
        DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(fos));

        // RIFF header
        dos.writeBytes("RIFF");
        writeIntLE(dos, 36 + dataSize);
        dos.writeBytes("WAVE");
        dos.writeBytes("fmt ");
        writeIntLE(dos,  16);          // subchunk size
        writeShortLE(dos, (short) 1); // PCM
        writeShortLE(dos, (short) 1); // mono
        writeIntLE(dos, sampleRate);
        writeIntLE(dos, sampleRate * 2); // byte rate
        writeShortLE(dos, (short) 2);    // block align
        writeShortLE(dos, (short) 16);   // bits per sample
        dos.writeBytes("data");
        writeIntLE(dos, dataSize);

        // Samples
        for (float s : samples) {
            short val = (short) Math.max(-32768, Math.min(32767, (int)(s * 32767)));
            writeShortLE(dos, val);
        }
        dos.close();
    }

    // ── Little-endian helpers ────────────────────────────────────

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
