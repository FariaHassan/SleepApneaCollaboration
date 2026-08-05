package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;

/**
 * Processes a WAV file recorded during sleep (batch pipeline: the whole night is
 * recorded first, then this runs once at the end).
 *
 * Mirrors the notebook's analyze_snoring_audio(): slices the recording into
 * 1-second windows, runs the single-output model on each window's spectrogram,
 * collapses consecutive "snoring" windows into episodes (capped at MAX_EPISODE_SEC),
 * and derives the summary metrics (frequency, episode count, duration, intensity)
 * the app needs.
 */
public class AudioProcessor {

    private static final String TAG = "AudioProcessor";
    private static final float SNORE_THRESHOLD = 0.5f; // matches notebook's threshold=0.5

    /** Hard cap per requirement: no saved clip may exceed 7 seconds. A single
     *  continuous snore longer than this is split into back-to-back sub-episodes. */
    private static final int MAX_EPISODE_WINDOWS = 7; // 7 windows * 1s/window = 7s

    private final Context context;

    public AudioProcessor(Context context) {
        this.context = context;
        // NOTE: no SnoringInferenceEngine is created/held here anymore. Previously this
        // class (and its caller, SnoringRepository) kept ONE engine alive for the whole
        // app lifetime but processFile() closed the interpreter every time it finished.
        // Second call onward -> "Interpreter not loaded". Fix: create a fresh engine for
        // each processFile() call and close it when that call is done (below).
    }

    /**
     * Analyse a WAV file recorded from sleep.
     *
     * @param wavFilePath      absolute path to the WAV file
     * @param recordingStartMs epoch ms when recording started
     * @param sessionId        unique id for this recording session
     * @param date             "yyyy-MM-dd" date string
     * @return structured analysis result, or null if the file/model isn't usable
     */
    public SnoringAnalysisResult processFile(
            String wavFilePath,
            long recordingStartMs,
            String sessionId,
            String date) throws IOException {

        // Fresh engine per call -- see note in the constructor.
        SnoringInferenceEngine engine = new SnoringInferenceEngine(context);
        try {
            if (!engine.isReady()) {
                Log.e(TAG, "Model failed to load; aborting analysis.");
                return null;
            }

            // 1. Read the full WAV file
            float[] pcm = readWavAsPcmFloat(wavFilePath);
            if (pcm.length == 0) {
                Log.e(TAG, "Loaded PCM is empty or file missing.");
                return null;
            }

            // 2. Run the windowed analysis pipeline
            SnoringAnalysisResult result = analyze(pcm, engine);

            if (result == null || result.episodes == null || result.episodes.isEmpty()) {
                return result;
            }

            // 3. Extract clips for each detected (already <=7s) episode
            String clipsDir = context.getExternalFilesDir("snoring_clips") + "/" + date;
            new File(clipsDir).mkdirs();

            int episodeNum = 1;
            for (SnoringAnalysisResult.Episode ep : result.episodes) {
                int startSample = (int) (ep.start_sec * SnoringInferenceEngine.TARGET_SR);
                int endSample = Math.min((int) (ep.end_sec * SnoringInferenceEngine.TARGET_SR), pcm.length);
                float[] clip = Arrays.copyOfRange(pcm, startSample, Math.max(startSample, endSample));

                String clipPath = clipsDir + "/episode_" + episodeNum + "_" + sessionId.substring(0, 8) + ".wav";
                saveAsWav(clip, clipPath, SnoringInferenceEngine.TARGET_SR);
                ep.audio_file_path = clipPath;
                episodeNum++;
            }

            Log.d(TAG, "Detected " + result.episodes.size() + " distinct snoring episodes (each <= "
                    + MAX_EPISODE_WINDOWS + "s).");
            return result;

        } finally {
            engine.close();
        }
    }

    /**
     * Slides a 1-second (non-overlapping) window across the whole recording,
     * runs the model on each window, and collapses consecutive positive
     * windows into episodes -- splitting any run longer than MAX_EPISODE_WINDOWS
     * seconds into multiple back-to-back episodes so no single saved clip
     * exceeds the 7-second cap.
     */
    private SnoringAnalysisResult analyze(float[] pcm, SnoringInferenceEngine engine) {
        final int windowSize = SnoringInferenceEngine.WINDOW_SAMPLES;
        final int nWindows = 1 + Math.max(0, pcm.length - windowSize) / windowSize;

        float[] probabilities = new float[nWindows];
        float[] intensityDb = new float[nWindows];

        for (int i = 0; i < nWindows; i++) {
            float[] window = new float[windowSize];
            int start = i * windowSize;
            int len = Math.min(windowSize, pcm.length - start);
            if (len > 0) System.arraycopy(pcm, start, window, 0, len);
            // remainder of a short final window stays zero-padded, matching sliding_windows()

            float[][][] spectrogram = Stft.computeSpectrogram(window);
            probabilities[i] = engine.predict(spectrogram);

            double sumSq = 0;
            for (float s : window) sumSq += (double) s * s;
            double rms = Math.sqrt(sumSq / window.length);
            intensityDb[i] = (float) (20 * Math.log10(rms + 1e-10)); // matches amplitude_to_db()
        }

        boolean[] isSnoring = new boolean[nWindows];
        for (int i = 0; i < nWindows; i++) isSnoring[i] = probabilities[i] > SNORE_THRESHOLD;

        SnoringAnalysisResult result = new SnoringAnalysisResult();
        result.episodes = new ArrayList<>();

        int i = 0;
        while (i < nWindows) {
            if (isSnoring[i]) {
                int runStart = i;
                while (i < nWindows && isSnoring[i]) i++;
                int runEnd = i; // exclusive

                // Split this continuous snoring run into <= MAX_EPISODE_WINDOWS chunks
                for (int chunkStart = runStart; chunkStart < runEnd; chunkStart += MAX_EPISODE_WINDOWS) {
                    int chunkEnd = Math.min(chunkStart + MAX_EPISODE_WINDOWS, runEnd);

                    float probSum = 0f, dbSum = 0f, peakDb = Float.NEGATIVE_INFINITY;
                    int count = 0;
                    for (int w = chunkStart; w < chunkEnd; w++) {
                        probSum += probabilities[w];
                        dbSum += intensityDb[w];
                        peakDb = Math.max(peakDb, intensityDb[w]);
                        count++;
                    }

                    SnoringAnalysisResult.Episode ep = new SnoringAnalysisResult.Episode();
                    ep.start_sec = chunkStart;      // each window == 1 second
                    ep.end_sec = chunkEnd;
                    ep.duration_sec = chunkEnd - chunkStart;
                    ep.confidence = probSum / count;
                    ep.avg_intensity_db = dbSum / count;
                    ep.peak_intensity_db = peakDb;
                    result.episodes.add(ep);
                }
            } else {
                i++;
            }
        }

        float totalDurationSec = nWindows; // 1 window == 1 second
        float totalSnoringSec = 0f;
        for (SnoringAnalysisResult.Episode ep : result.episodes) totalSnoringSec += ep.duration_sec;
        float totalDurationHr = totalDurationSec / 3600f;

        float avgIntensity = 0f;
        if (!result.episodes.isEmpty()) {
            float sum = 0f;
            for (SnoringAnalysisResult.Episode ep : result.episodes) sum += ep.avg_intensity_db;
            avgIntensity = sum / result.episodes.size();
        }

        result.summary = new SnoringAnalysisResult.Summary();
        result.summary.total_duration_sec = totalDurationSec;
        result.summary.num_episodes = result.episodes.size();
        result.summary.snoring_frequency_per_hour =
                totalDurationHr > 0 ? result.episodes.size() / totalDurationHr : 0f;
        result.summary.avg_intensity_db = avgIntensity;

        return result;
    }

    // ── WAV I/O (unchanged) ─────────────────────────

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
