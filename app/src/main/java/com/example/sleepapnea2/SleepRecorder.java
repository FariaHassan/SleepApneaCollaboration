package com.example.sleepapnea2;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.util.Log;
import java.io.*;

public class SleepRecorder {

    private static final String TAG         = "SleepRecorder";
    private static final int    SAMPLE_RATE = 16000;
    private static final int    CHANNEL     = AudioFormat.CHANNEL_IN_MONO;
    private static final int    ENCODING    = AudioFormat.ENCODING_PCM_16BIT;

    private AudioRecord audioRecord;
    private Thread  recordingThread;
    private boolean isRecording = false;

    private String outputPath;
    private long   recordingStartMs;

    // ── Start recording ──────────────────────────────────────────
    @SuppressLint("MissingPermission")
    public void startRecording(String outputWavPath) {
        outputPath       = outputWavPath;
        recordingStartMs = System.currentTimeMillis();

        int bufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING);

        // Fix: Ensure the buffer size is valid for the device hardware
        if (bufferSize == AudioRecord.ERROR || bufferSize == AudioRecord.ERROR_BAD_VALUE) {
            Log.e(TAG, "AudioRecord buffer size error");
            return;
        }

        audioRecord = new AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                CHANNEL,
                ENCODING,
                bufferSize
        );

        // Fix: Prevent IllegalStateException by verifying successful initialization
        if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord initialization failed");
            if (audioRecord != null) {
                audioRecord.release();
                audioRecord = null;
            }
            return;
        }

        audioRecord.startRecording();
        isRecording = true;

        recordingThread = new Thread(() -> writeAudioToFile(bufferSize));
        recordingThread.start();

        Log.d(TAG, "Recording started: " + outputWavPath);
    }

    // ── Stop recording ───────────────────────────────────────────
    public StopResult stopRecording() {
        isRecording = false;
        try {
            if (recordingThread != null) recordingThread.join();
        } catch (InterruptedException e) {
            Log.e(TAG, "Thread join failed", e);
        }

        if (audioRecord != null) {
            // Fix: Only stop if it was properly initialized
            if (audioRecord.getState() == AudioRecord.STATE_INITIALIZED) {
                audioRecord.stop();
            }
            audioRecord.release();
            audioRecord = null;
        }

        long  durationMs  = System.currentTimeMillis() - recordingStartMs;
        float durationSec = durationMs / 1000f;
        Log.d(TAG, "Recording stopped. Duration: " + durationSec + "s");

        return new StopResult(outputPath, recordingStartMs, durationSec);
    }

    public boolean isRecording() {
        return isRecording;
    }

    // ── Write PCM bytes → WAV file ───────────────────────────────
    private void writeAudioToFile(int bufferSize) {
        byte[] buffer  = new byte[bufferSize];
        File   rawFile = new File(outputPath + ".raw");

        // Make sure parent directory exists
        File parent = rawFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        try (FileOutputStream fos = new FileOutputStream(rawFile)) {
            while (isRecording) {
                int read = audioRecord.read(buffer, 0, bufferSize);
                if (read > 0) fos.write(buffer, 0, read);
            }
        } catch (IOException e) {
            Log.e(TAG, "Write PCM failed", e);
            return;
        }

        // Convert raw PCM → WAV
        rawPcmToWav(rawFile.getAbsolutePath(), outputPath, SAMPLE_RATE);
        rawFile.delete();
    }

    private void rawPcmToWav(String rawPath, String wavPath, int sampleRate) {
        File raw      = new File(rawPath);
        long dataSize = raw.length();

        try (FileInputStream  fis = new FileInputStream(raw);
             DataOutputStream dos = new DataOutputStream(
                     new BufferedOutputStream(new FileOutputStream(wavPath)))) {

            // RIFF header
            dos.writeBytes("RIFF");
            writeIntLE(dos,  (int)(dataSize + 36));
            dos.writeBytes("WAVE");
            dos.writeBytes("fmt ");
            writeIntLE(dos,   16);
            writeShortLE(dos, (short) 1);        // PCM
            writeShortLE(dos, (short) 1);        // Mono
            writeIntLE(dos,   sampleRate);
            writeIntLE(dos,   sampleRate * 2);   // byte rate
            writeShortLE(dos, (short) 2);        // block align
            writeShortLE(dos, (short) 16);       // bits per sample
            dos.writeBytes("data");
            writeIntLE(dos,  (int) dataSize);

            // Audio data
            byte[] buf = new byte[4096];
            int    read;
            while ((read = fis.read(buf)) != -1) dos.write(buf, 0, read);

        } catch (IOException e) {
            Log.e(TAG, "WAV conversion failed", e);
        }
    }

    private void writeIntLE(DataOutputStream d, int v) throws IOException {
        d.write(v & 0xFF);
        d.write((v >> 8)  & 0xFF);
        d.write((v >> 16) & 0xFF);
        d.write((v >> 24) & 0xFF);
    }

    private void writeShortLE(DataOutputStream d, short v) throws IOException {
        d.write(v & 0xFF);
        d.write((v >> 8) & 0xFF);
    }

    // ── Result returned after stopRecording() ────────────────────
    public static class StopResult {
        public final String wavPath;
        public final long   recordingStartMs;
        public final float  durationSec;

        public StopResult(String wavPath, long recordingStartMs, float durationSec) {
            this.wavPath          = wavPath;
            this.recordingStartMs = recordingStartMs;
            this.durationSec      = durationSec;
        }
    }
}